# Minimal MIT Kerberos KDC for local SPNEGO testing. Realm: EXAMPLE.COM
FROM debian:bookworm-slim

RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends krb5-kdc krb5-admin-server \
    && rm -rf /var/lib/apt/lists/*

COPY krb5.conf /etc/krb5.conf
COPY kdc.conf /etc/krb5kdc/kdc.conf
COPY init-kdc.sh /usr/local/bin/init-kdc.sh
RUN chmod +x /usr/local/bin/init-kdc.sh

EXPOSE 88/udp 88/tcp
CMD ["/usr/local/bin/init-kdc.sh"]
