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

echo "TiDB TLS is configured with VERIFY_IDENTITY and the JVM system truststore."

exec java -XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -jar /app/app.jar \
  --server.port="${PORT:-8080}" --server.address=0.0.0.0
