#!/bin/sh
set -eu

certificate=/run/health-diary-certs/Russian_Trusted_Root_CA.cer
if [ -f "$certificate" ]; then
    truststore="$(mktemp)"
    cp "$JAVA_HOME/lib/security/cacerts" "$truststore"
    keytool -importcert -noprompt -trustcacerts -alias russian-trusted-root-ca \
        -keystore "$truststore" -storepass changeit -file "$certificate"
    set -- "-Djavax.net.ssl.trustStore=$truststore" "$@"
fi

exec java "$@" -jar /app/health-diary.jar
