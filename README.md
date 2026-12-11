# Payments Gateway Lab

[![build](https://github.com/SnigdhaSrivastva/payments-gateway-lab/actions/workflows/build.yml/badge.svg)](https://github.com/SnigdhaSrivastva/payments-gateway-lab/actions/workflows/build.yml)

A small payments service in **Java 21** and **Spring Boot 3**, built to practise the integration stack common in banking systems: **IBM DB2**, **REST and contract-first SOAP**, **RabbitMQ**, **Confluent Kafka with Avro and Schema Registry**, **Kerberos/SPNEGO** single sign-on, **SiteMinder-style** header pre-authentication, and an **AngularJS** dashboard. Built with **Gradle**.

```mermaid
flowchart LR
    UI[AngularJS dashboard] -->|REST + JSON| API
    Partner[Partner / legacy system] -->|SOAP| WS
    subgraph app [Spring Boot app]
        API[PaymentController] --> SVC[PaymentService]
        WS[PaymentStatusEndpoint] --> SVC
        SVC -->|JPA / Hibernate| DB[(IBM DB2)]
        SVC -. after commit .-> KP[KafkaPaymentEventPublisher]
        SVC -. after commit .-> RP[RabbitNotificationPublisher]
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

## Tech stack and where to find it

| Area | Technology | Code |
| --- | --- | --- |
| Build | Gradle (Kotlin DSL), Gradle wrapper | `build.gradle.kts` |
| Persistence | Spring Data JPA, Hibernate, IBM DB2 (`com.ibm.db2:jcc`) | `domain/`, `repository/` |
| REST | Spring MVC, Bean Validation, RFC 7807 problem responses | `api/` |
| SOAP | Spring Web Services, contract-first XSD, JAXB, WSDL at `/ws/payments.wsdl` | `soap/`, `resources/xsd/payments.xsd` |
| Events | Confluent Kafka, Avro (`GenericRecord`), Schema Registry, keyed by payment reference | `messaging/Kafka*`, `resources/avro/` |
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

- **Events after commit.** The service raises a Spring event inside the DB2 transaction; the Kafka and RabbitMQ publishers use `@TransactionalEventListener(AFTER_COMMIT)`, so nothing is published for a rolled-back payment. The trade-off: if the app crashes between commit and publish, the event is lost. A transactional outbox table would close that gap.
- **Kafka for events, RabbitMQ for notifications.** Kafka keeps an ordered, replayable history per payment (key = reference) that several consumers can read independently. RabbitMQ suits task-style messages that are routed, retried and dead-lettered.
- **Avro with Schema Registry.** Producers and consumers agree on a versioned schema; new optional fields can be added without breaking old consumers. Money is an Avro `decimal(19,4)`, never a float.
- **Contract-first SOAP.** The XSD is the contract partners code against; the WSDL is generated from it, and the SOAP and REST APIs share one service layer.
- **Authentication vs authorization.** Kerberos and SiteMinder prove who the user is; `RoleMappingUserDetailsService` and `@PreAuthorize` decide what they may do.

## Tests

```bash
./gradlew test
```

Unit tests cover the payment lifecycle, idempotency, maker-checker, validation, the Avro mapping and the SiteMinder trusted-proxy check. They need no database or broker.

## Not production-ready

Lab shortcuts: Hibernate `ddl-auto=update` instead of migrations, demo passwords in config, CSRF disabled for the stateless APIs, no outbox table, single-node Kafka.
