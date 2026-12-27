package com.shringara.interiors.test;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

/**
 * Enables TiDB-only tests only when their datasource matches the pinned staging
 * identity. Generic DB_URL settings are never used.
 */
public final class StagingTiDbCondition implements ExecutionCondition {
    // SHA-256 of the canonical verified staging identity tuple. The tuple order is
    // instance name, instance ID, hostname, port, database name, username prefix.
    // Passwords and connection credentials are deliberately excluded.
    private static final String VERIFIED_STAGING_IDENTITY_SHA256 =
            "b29b8c1b83a82f3e8e08b10412f34c16e2a08535d10b9d0f4843fc76b36d5ce2";
    private static final String JDBC_PREFIX = "jdbc:mysql:";

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        try {
            validateConfiguration();
            return ConditionEvaluationResult.enabled("Explicit staging TiDB endpoint configuration is valid.");
        } catch (IllegalStateException invalid) {
            return ConditionEvaluationResult.disabled(invalid.getMessage());
        }
    }

    public static void addDataSourceProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", StagingTiDbCondition::validatedUrl);
        properties.add("spring.datasource.username", () -> required("STAGING_TIDB_USERNAME"));
        properties.add("spring.datasource.password", () -> required("STAGING_TIDB_PASSWORD"));
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        properties.add("spring.datasource.hikari.data-source-properties.sslMode", () -> "VERIFY_IDENTITY");
        properties.add("spring.datasource.hikari.data-source-properties.fallbackToSystemTrustStore", () -> "true");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        properties.add("spring.jpa.show-sql", () -> "false");
    }

    private static String validatedUrl() {
        validateConfiguration();
        return required("STAGING_TIDB_URL");
    }

    private static void validateConfiguration() {
        validateConfiguration(System.getenv(), VERIFIED_STAGING_IDENTITY_SHA256);
    }

    static void validateConfiguration(Map<String, String> environment) {
        validateConfiguration(environment, VERIFIED_STAGING_IDENTITY_SHA256);
    }

    static void validateConfiguration(Map<String, String> environment, String expectedFingerprint) {
        if (present(environment, "DB_URL") || present(environment, "DB_USERNAME") || present(environment, "DB_PASSWORD")) {
            throw new IllegalStateException("Staging test disabled: remove generic DB_URL, DB_USERNAME, and DB_PASSWORD settings; only explicit staging settings are accepted.");
        }

        String instance = required(environment, "STAGING_TIDB_INSTANCE");
        String instanceId = required(environment, "STAGING_TIDB_INSTANCE_ID");
        String configuredHost = required(environment, "STAGING_TIDB_HOST").toLowerCase(Locale.ROOT);
        String usernamePrefix = required(environment, "STAGING_TIDB_USERNAME_PREFIX");
        String username = required(environment, "STAGING_TIDB_USERNAME");
        String jdbcUrl = required(environment, "STAGING_TIDB_URL");
        required(environment, "STAGING_TIDB_PASSWORD");

        if (!username.startsWith(usernamePrefix + ".")) {
            throw new IllegalStateException("Staging test disabled: STAGING_TIDB_USERNAME does not use the configured staging username prefix.");
        }

        if (!jdbcUrl.regionMatches(true, 0, JDBC_PREFIX, 0, JDBC_PREFIX.length())) {
            throw new IllegalStateException("Staging test disabled: STAGING_TIDB_URL must use the MySQL JDBC scheme.");
        }
        final URI uri;
        try {
            uri = URI.create(jdbcUrl.substring("jdbc:".length()));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Staging test disabled: STAGING_TIDB_URL is malformed.");
        }

        String actualHost = uri.getHost();
        String path = uri.getPath();
        if (actualHost == null || uri.getUserInfo() != null || !configuredHost.equalsIgnoreCase(actualHost)
                || uri.getPort() < 1 || path == null || path.length() < 2 || path.indexOf('/', 1) >= 0) {
            throw new IllegalStateException("Staging test disabled: the JDBC URL must match the configured host, use an explicit port, and contain no embedded credentials.");
        }

        String database = path.substring(1);
        String actualFingerprint = identityFingerprint(instance, instanceId, actualHost, uri.getPort(), database, usernamePrefix);
        if (!isSha256(expectedFingerprint)
                || !MessageDigest.isEqual(actualFingerprint.getBytes(StandardCharsets.US_ASCII),
                        expectedFingerprint.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII))) {
            throw new IllegalStateException("Staging test disabled: supplied TiDB identity does not match the pinned staging identity.");
        }
    }

    static String identityFingerprint(String instance, String instanceId, String host, int port,
                                      String database, String usernamePrefix) {
        String[] fields = {
                instance.trim(),
                instanceId.trim(),
                host.trim().toLowerCase(Locale.ROOT),
                Integer.toString(port),
                database.trim().toLowerCase(Locale.ROOT),
                usernamePrefix.trim()
        };
        StringBuilder canonical = new StringBuilder();
        for (String field : fields) {
            canonical.append(field.length()).append(':').append(field);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("Staging test disabled: SHA-256 is unavailable.");
        }
    }

    private static boolean isSha256(String value) {
        return value != null && value.matches("(?i)[a-f0-9]{64}");
    }

    private static String required(String name) {
        return required(System.getenv(), name);
    }

    private static String required(Map<String, String> environment, String name) {
        String value = environment.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Staging test disabled: required setting " + name + " is missing.");
        }
        return value.trim();
    }

    private static boolean present(Map<String, String> environment, String name) {
        String value = environment.get(name);
        return value != null && !value.isBlank();
    }
}
