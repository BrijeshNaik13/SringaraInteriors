#!/bin/sh
set -eu

if [ "${SPRING_PROFILES_ACTIVE:-}" != "prod" ]; then
  echo "SPRING_PROFILES_ACTIVE must be set to prod for the Render container." >&2
  exit 1
fi

: "${DB_URL:?DB_URL is required in the prod profile}"
EXPECTED_DB_URL='jdbc:mysql://gateway01.ap-northeast-1.prod.aws.tidbcloud.com:4000/shringara_interiors_db?sslMode=VERIFY_IDENTITY&serverTimezone=UTC'
if [ "$DB_URL" != "$EXPECTED_DB_URL" ]; then
  echo "DB_URL must target the configured TiDB database and require sslMode=VERIFY_IDENTITY." >&2
  exit 1
fi
: "${DB_USERNAME:?DB_USERNAME is required in the prod profile}"
: "${DB_PASSWORD:?DB_PASSWORD is required in the prod profile}"
EXPECTED_DB_USERNAME='42iKTV1scgVVQ6x.root'
if [ "$DB_USERNAME" != "$EXPECTED_DB_USERNAME" ]; then
  echo "DB_USERNAME does not match the configured TiDB branch account." >&2
  exit 1
fi

: "${TIDB_TRUSTSTORE_PASSWORD:?TIDB_TRUSTSTORE_PASSWORD is required in the prod profile}"
TIDB_CA_CERT_FILE="${TIDB_CA_CERT_FILE:-/etc/secrets/tidb-ca.pem}"
if [ ! -r "$TIDB_CA_CERT_FILE" ]; then
  echo "TiDB CA certificate file is missing or unreadable." >&2
  exit 1
fi

TIDB_TRUSTSTORE_FILE=/tmp/tidb-truststore.p12
KEYTOOL_LOG=$(mktemp /tmp/tidb-keytool.XXXXXX)
if keytool -importcert -noprompt -trustcacerts \
  -alias tidb-cloud-ca -file "$TIDB_CA_CERT_FILE" \
  -keystore "$TIDB_TRUSTSTORE_FILE" -storetype PKCS12 \
  -storepass:env TIDB_TRUSTSTORE_PASSWORD >"$KEYTOOL_LOG" 2>&1; then
  rm -f "$KEYTOOL_LOG"
else
  echo "Could not create the TiDB TLS truststore from the supplied CA certificate." >&2
  awk '
    /^keytool error:/ {
      message = tolower($0)
      if (message ~ /password/) {
        print "keytool reports a keystore password problem; password value withheld."
      } else if (message ~ /file not found|access denied|permission denied/) {
        print "keytool cannot access the CA certificate or truststore file."
      } else if (message ~ /already exists/) {
        print "keytool reports that the truststore alias already exists."
      } else if (message ~ /certificate|x\.509|pem|der|parse|invalid input/) {
        print "keytool rejected the certificate format or contents."
      } else {
        print "keytool rejected the certificate/truststore input; details withheld."
      }
      found = 1
    }
    /keytool: not found/ {
      print "keytool executable is unavailable in the runtime image."
      found = 1
    }
    END {
      if (!found) print "keytool failed; detailed output omitted for safety."
    }
  ' "$KEYTOOL_LOG" >&2
  rm -f "$KEYTOOL_LOG"
  exit 1
fi

if [ ! -s "$TIDB_TRUSTSTORE_FILE" ] || [ ! -r "$TIDB_TRUSTSTORE_FILE" ]; then
  echo "keytool completed without creating a readable TiDB truststore." >&2
  exit 1
fi

export TIDB_TRUSTSTORE_URL="file:$TIDB_TRUSTSTORE_FILE"
export TIDB_TRUSTSTORE_TYPE=PKCS12

exec java -XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -jar /app/app.jar \
  --server.port="${PORT:-8080}" --server.address=0.0.0.0
