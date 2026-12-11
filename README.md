# Payments Gateway Lab

[![build](https://github.com/SnigdhaSrivastva/payments-gateway-lab/actions/workflows/build.yml/badge.svg)](https://github.com/SnigdhaSrivastva/payments-gateway-lab/actions/workflows/build.yml)

A small payments service in **Java 21** and **Spring Boot 3**, built to practise the integration stack common in banking systems: **IBM DB2**, **REST and contract-first SOAP**, **RabbitMQ**, **Confluent Kafka with Avro and Schema Registry**, **Kerberos/SPNEGO** single sign-on, **SiteMinder-style** header pre-authentication, and an **AngularJS** dashboard. Built with **Gradle**.

On top of the payment API it has three pieces of banking plumbing:

- a **transactional outbox**, so a payment and its Kafka/RabbitMQ messages can never disagree;
- a **fraud-risk score** on every new payment, with reason codes and automatic rejection of high-risk ones;
- a **nightly Spring Batch reconciliation** of the clearing house's settlement file against the DB2 ledger.

```mermaid
flowchart LR
    UI[AngularJS dashboard] -->|REST + JSON| API
    Partner[Partner / legacy system] -->|SOAP| WS
    subgraph app [Spring Boot app]
        API[PaymentController] --> SVC[PaymentService]
        WS[PaymentStatusEndpoint] --> SVC
        SVC --> FR[FraudRiskScorer]
        SVC -->|JPA / Hibernate, same transaction| DB[(IBM DB2: PAYMENT + OUTBOX_EVENT)]
        DB --> RELAY[OutboxRelay, every 2s]
        RELAY --> KP[KafkaPaymentEventPublisher]
        RELAY --> RP[RabbitNotificationPublisher]
        FILE[/settlement-YYYY-MM-DD.csv/] --> BATCH[Spring Batch reconciliation, 01:00 UTC]
        BATCH --> DB
    end
    KP -->|Avro| K[(Kafka topic payments.events.v1)]
    K --- SR[Schema Registry]
    K --> L[Ledger consumer]
    RP -->|JSON| X{{payments.notifications}} --> Q[email queue] --> N[Notification consumer]
    Q -. after 3 failed attempts .-> DLQ[dead-letter queue]
```

## What it does

Operators create payments; approvers authorize, settle or reject them.

| Status | Can move to |
| --- | --- |
| PENDING | AUTHORIZED, REJECTED |
| AUTHORIZED | SETTLED, REJECTED |
| SETTLED, REJECTED | (final) |

Business rules enforced in `PaymentService`:

- **Idempotency:** every create call needs an `Idempotency-Key` header. Retrying with the same key returns the original payment; reusing a key with different details returns 409.
- **Maker-checker:** the user who created a payment cannot authorize it (403).
- **Optimistic locking:** a `@Version` column stops two approvers overwriting each other (409).
- **Validation:** positive amount up to 1,000,000 with at most 2 decimals, supported currency, debtor differs from creditor.
- **Fraud check:** every new payment is scored; HIGH risk is rejected immediately, MEDIUM is flagged for the approver.

## Tech stack and where to find it

| Area | Technology | Code |
| --- | --- | --- |
| Build | Gradle (Kotlin DSL), Gradle wrapper | `build.gradle.kts` |
| Persistence | Spring Data JPA, Hibernate, IBM DB2 (`com.ibm.db2:jcc`) | `domain/`, `repository/` |
| REST | Spring MVC, Bean Validation, RFC 7807 problem responses | `api/` |
| SOAP | Spring Web Services, contract-first XSD, JAXB, WSDL at `/ws/payments.wsdl` | `soap/`, `resources/xsd/payments.xsd` |
| Events | Confluent Kafka, Avro (`GenericRecord`), Schema Registry, keyed by payment reference | `messaging/Kafka*`, `resources/avro/` |
| Reliable messaging | Transactional outbox table + scheduled relay, retries, per-payment ordering | `outbox/` |
| Fraud | Explainable logistic risk score from the debtor's history in DB2 | `fraud/` |
| Batch | Spring Batch chunk + tasklet steps, skip policy, job metadata in DB2 | `recon/` |
| Notifications | RabbitMQ topic exchange, retries, dead-letter exchange and queue | `config/RabbitConfig`, `messaging/*Notification*` |
| Security | Spring Security: Kerberos/SPNEGO, SiteMinder-style `SM_USER` pre-auth, HTTP Basic for local dev, method-level roles | `security/` |
| UI | AngularJS 1.8 | `resources/static/` |
| CI | GitHub Actions: compile + unit tests | `.github/workflows/build.yml` |

## Run it locally

Requirements: JDK 21 and Docker.

```bash
docker compose up -d          # DB2, RabbitMQ, Kafka (KRaft), Schema Registry
./gradlew bootRun             # starts on http://localhost:8080 in basic-auth mode
```

DB2 needs a few minutes the first time while it creates the `PAYDB` database (`docker logs -f pgl-db2` shows "Setup has completed"). Open http://localhost:8080 for the dashboard. In basic mode the users are `alice` (operator) and `bob` (operator and approver), password `changeit` (set `DEMO_PASSWORD` to change it).

### REST

```bash
# alice creates a payment
curl -u alice:changeit -X POST http://localhost:8080/api/payments \
  -H "Content-Type: application/json" -H "Idempotency-Key: 7f9c2b1e" \
  -d '{"debtorAccount":"ACC1001","creditorAccount":"ACC2002","amount":250.00,"currency":"USD"}'

# bob authorizes and settles it (alice would get 403: maker-checker)
curl -u bob:changeit -X POST http://localhost:8080/api/payments/<reference>/authorize
curl -u bob:changeit -X POST http://localhost:8080/api/payments/<reference>/settle

curl -u bob:changeit "http://localhost:8080/api/payments?status=SETTLED"
```

### SOAP

```bash
curl http://localhost:8080/ws/payments.wsdl      # generated from payments.xsd

curl -u bob:changeit -X POST http://localhost:8080/ws -H "Content-Type: text/xml" -d '
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:p="http://snigdha.com/payments/soap">
  <soapenv:Body>
    <p:GetPaymentStatusRequest><p:reference>REFERENCE-HERE</p:reference></p:GetPaymentStatusRequest>
  </soapenv:Body>
</soapenv:Envelope>'
```

An unknown reference comes back as a SOAP `Client` fault.

### Watch the messages

- **RabbitMQ:** http://localhost:15672 (guest/guest) shows the `payments.notifications` exchange, the email queue and its `.dlq`.
- **Kafka:** the app log shows `Ledger received payment ...` for every event. To read the topic directly:
  ```bash
  docker exec -it pgl-schema-registry kafka-avro-console-consumer \
    --bootstrap-server kafka:29092 --topic payments.events.v1 --from-beginning \
    --property schema.registry.url=http://localhost:8081
  ```
- **Schema Registry:** `curl http://localhost:8081/subjects` lists `payments.events.v1-value`.

## Transactional outbox

Writing a payment to DB2 and sending a Kafka message are two different systems, and no transaction covers both. If the app commits the payment and then crashes before sending, the event is lost. If it sends first and the commit fails, consumers hear about a payment that does not exist.

The outbox fixes this:

1. `PaymentService` raises a `PaymentStatusChanged` event. `OutboxWriter` (a synchronous listener) inserts it into `OUTBOX_EVENT` **in the same DB2 transaction** as the payment, one row per destination (Kafka, RabbitMQ).
2. `OutboxRelay` polls every 2 seconds, publishes pending rows oldest first, waits for the broker's acknowledgement and marks each row published.
3. A failed row is retried on the next poll (up to `app.outbox.max-attempts`) with the error recorded. Later messages for the **same payment and destination** wait, so a consumer never sees SETTLED before AUTHORIZED.

Delivery is **at-least-once**: a crash between sending and marking can resend a row, so consumers de-duplicate on (reference, status). With several app instances the relay would claim rows with DB2's `SELECT ... FOR UPDATE SKIP LOCKED DATA`.

```sql
-- what is still waiting, and why
SELECT ID, AGGREGATE_ID, DESTINATION, ATTEMPTS, LAST_ERROR FROM OUTBOX_EVENT WHERE PUBLISHED_AT IS NULL;
```

## Fraud-risk scoring

`FraudRiskScorer` scores each new payment before it is saved, using the debtor's own history:

| Feature | Meaning | Weight |
| --- | --- | --- |
| AMOUNT_SPIKE | Standard deviations above the debtor's recent average (needs 3+ past payments, capped at 5) | 0.9 each |
| NEW_BENEFICIARY | Debtor has never paid this creditor | 1.6 |
| HIGH_VELOCITY | Payments in the last hour beyond 3 | 0.8 each |
| ROUND_AMOUNT | Round amount of 1,000 or more | 0.7 |
| LARGE_AMOUNT | 50,000 or more | 1.5 |

Score = logistic(-4.0 + sum of weight x feature) x 100. Below 40 is LOW, 40-74 MEDIUM (shown to the approver), 75+ HIGH (auto-rejected). Each payment stores its score and the top reason codes, so the dashboard and the API show **why** it was flagged.

The weights are hand-set starting values; a real deployment would fit them with logistic regression on labelled fraud cases and recalibrate as patterns change. Logistic regression is chosen because each weight is readable, which matters when a rejection has to be explained to a customer or an auditor.

Example: a customer who usually pays about 200 sends 9,000 to a new account. Spike 4.5 + new beneficiary 1.6 + round amount 0.7 gives a logit of 2.8, a score of 94, and the payment is rejected with `AMOUNT_SPIKE,NEW_BENEFICIARY,ROUND_AMOUNT`.

## Nightly settlement reconciliation (Spring Batch)

Every night at 01:00 UTC the `settlementReconciliation` job checks the clearing house's file for the previous day against the DB2 ledger:

1. **clearPreviousResults**: removes earlier results for the date, so a re-run replaces rather than duplicates.
2. **matchSettlementFile** (chunks of 100): reads `settlement-files/settlement-YYYY-MM-DD.csv`, looks up each reference and records MATCHED, AMOUNT_MISMATCH, CURRENCY_MISMATCH, STATUS_MISMATCH or MISSING_IN_LEDGER. Up to 10 malformed lines are skipped and logged instead of failing the run.
3. **findMissingInFile**: flags payments we settled that day that the bank's file does not contain, then logs a summary.

Results go to `RECON_RESULT`; job history goes to Spring Batch's own tables in DB2. Run it on demand and read the breaks:

```bash
curl -u bob:changeit -X POST "http://localhost:8080/api/recon/runs?date=2026-12-11"
curl -u bob:changeit "http://localhost:8080/api/recon/results?date=2026-12-11"
```

See `settlement-files/README.md` for the file format and a sample.

## Security modes

Set `SECURITY_MODE` (or `app.security.mode`):

| Mode | How the user is identified | Use |
| --- | --- | --- |
| `basic` (default) | HTTP Basic, in-memory users | Local development |
| `siteminder` | `SM_USER` header set by an SSO agent / reverse proxy | Apps behind SiteMinder-style SSO |
| `kerberos` | SPNEGO `Authorization: Negotiate` token, validated with a keytab | Windows / Active Directory single sign-on |

In the `siteminder` and `kerberos` modes every user is `PAYMENTS_OPERATOR`; users listed in `app.security.approvers` are also `PAYMENTS_APPROVER`.

### SiteMinder-style pre-authentication

CA/Broadcom SiteMinder is a commercial product, so this lab **simulates** it. A SiteMinder Web Agent authenticates the user and forwards the identity in the `SM_USER` header; the app trusts that header **only from the addresses in `app.security.siteminder.trusted-proxies`**, otherwise anyone could send `SM_USER: admin`.

```bash
SECURITY_MODE=siteminder ./gradlew bootRun
curl -H "SM_USER: bob" http://localhost:8080/api/payments      # trusted: request comes from 127.0.0.1
```

### Kerberos / SPNEGO

```bash
docker compose --profile kerberos up -d kdc    # realm EXAMPLE.COM, writes infra/kerberos/keytabs/http.keytab

SECURITY_MODE=kerberos \
JAVA_TOOL_OPTIONS="-Djava.security.krb5.conf=infra/kerberos/krb5.conf" \
./gradlew bootRun

# From a machine with the MIT Kerberos client:
KRB5_CONFIG=infra/kerberos/krb5.conf kinit bob@EXAMPLE.COM        # password: bob-lab
KRB5_CONFIG=infra/kerberos/krb5.conf curl --negotiate -u : http://localhost:8080/api/payments
```

Flow: the first request gets `401 WWW-Authenticate: Negotiate`; the client asks the KDC for a ticket for `HTTP/localhost@EXAMPLE.COM` and retries with `Authorization: Negotiate <token>`; `SunJaasKerberosTicketValidator` decrypts it with the keytab. The app never sees a password.

## Design decisions

- **Transactional outbox instead of publishing after commit.** An earlier version published from `@TransactionalEventListener(AFTER_COMMIT)`; a crash between commit and publish lost the event. The outbox stores messages in the same transaction and accepts at-least-once delivery in exchange for never losing one.
- **One outbox row per destination.** If Kafka succeeds and RabbitMQ fails, only RabbitMQ is retried, so Kafka never gets a duplicate from that failure.
- **Explainable fraud model.** Logistic regression with reason codes rather than a black box, because rejected payments must be explained.
- **Reconciliation as a batch job.** Restartable steps, skip limits and run history come from Spring Batch rather than a hand-written loop.
- **Kafka for events, RabbitMQ for notifications.** Kafka keeps an ordered, replayable history per payment (key = reference) that several consumers can read independently. RabbitMQ suits task-style messages that are routed, retried and dead-lettered.
- **Avro with Schema Registry.** Producers and consumers agree on a versioned schema; new optional fields can be added without breaking old consumers. Money is an Avro `decimal(19,4)`, never a float.
- **Contract-first SOAP.** The XSD is the contract partners code against; the WSDL is generated from it, and the SOAP and REST APIs share one service layer.
- **Authentication vs authorization.** Kerberos and SiteMinder prove who the user is; `RoleMappingUserDetailsService` and `@PreAuthorize` decide what they may do.

## Tests

```bash
./gradlew test
```

Unit tests cover the payment lifecycle, idempotency, maker-checker, validation, the Avro mapping, the SiteMinder trusted-proxy check, the outbox (row per destination, retries, ordering), the fraud scorer's features and thresholds, and every reconciliation rule. They need no database or broker.

## Not production-ready

Lab shortcuts: Hibernate `ddl-auto=update` instead of migrations, demo passwords in config, CSRF disabled for the stateless APIs, a single outbox relay (no SKIP LOCKED claiming), published outbox rows are never purged, hand-set fraud weights, single-node Kafka.
