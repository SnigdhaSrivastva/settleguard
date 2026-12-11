#!/bin/sh
# Creates the EXAMPLE.COM realm on first start, adds the demo principals and exports the
# service keytab the Spring app uses to validate SPNEGO tickets. Lab passwords only.
set -e

if [ ! -f /var/lib/krb5kdc/principal ]; then
    kdb5_util create -s -r EXAMPLE.COM -P "kdc-master-lab"

    # Service principal for the web app: HTTP/<host>@REALM
    kadmin.local -q "addprinc -randkey HTTP/localhost@EXAMPLE.COM"
    # Demo users: alice (operator), bob (operator + approver, see app.security.approvers)
    kadmin.local -q "addprinc -pw alice-lab alice@EXAMPLE.COM"
    kadmin.local -q "addprinc -pw bob-lab bob@EXAMPLE.COM"

    mkdir -p /keytabs
    kadmin.local -q "ktadd -k /keytabs/http.keytab HTTP/localhost@EXAMPLE.COM"
    chmod 644 /keytabs/http.keytab
    echo "Realm EXAMPLE.COM ready; keytab written to /keytabs/http.keytab"
fi

exec krb5kdc -n
