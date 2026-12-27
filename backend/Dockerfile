FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY maven-settings.xml ./
RUN mvn -B -ntp \
    -s /build/maven-settings.xml \
    -Daether.connector.http.retryHandler.count=5 \
    -Daether.connector.http.retryHandler.interval=10000 \
    -Daether.connector.http.retryHandler.intervalMax=60000 \
    -Daether.connector.http.retryHandler.serviceUnavailable=429,503 \
    dependency:go-offline
COPY src ./src
RUN mvn -B -ntp \
    -s /build/maven-settings.xml \
    -Daether.connector.http.retryHandler.count=5 \
    -Daether.connector.http.retryHandler.interval=10000 \
    -Daether.connector.http.retryHandler.intervalMax=60000 \
    -Daether.connector.http.retryHandler.serviceUnavailable=429,503 \
    -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
# TiDB Cloud Starter uses Let's Encrypt certificates. Fail the image build if
# this exact runtime JRE does not trust ISRG Root X1 (SHA-256 fingerprint).
RUN keytool -list -cacerts -storepass changeit -v \
    | grep -Fq '96:BC:EC:06:26:49:76:F3:74:60:77:9A:CF:28:C5:A7:CF:E8:A3:C0:AA:E1:1A:8F:FC:EE:05:C0:BD:DF:08:C6'
COPY --from=build --chown=10001:10001 /build/target/interiors-*.jar /app/app.jar
COPY --chown=10001:10001 docker-entrypoint.sh /app/docker-entrypoint.sh
RUN chmod 0755 /app/docker-entrypoint.sh
ENV PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
USER 10001:10001
ENTRYPOINT ["/app/docker-entrypoint.sh"]
