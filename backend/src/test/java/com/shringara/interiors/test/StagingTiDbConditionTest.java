package com.shringara.interiors.test;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StagingTiDbConditionTest {
    private static final String SYNTHETIC_FINGERPRINT =
            "fdef0347e0be9a634313c625ac0e3060290a8bdd2d5ff48d988780386a5a48ba";
    private static final String SYNTHETIC_HOST = "staging.example.invalid";

    @Test
    void acceptsOnlyTheSyntheticIdentityMatchingThePinnedFingerprint() {
        assertDoesNotThrow(() -> StagingTiDbCondition.validateConfiguration(
                validStagingEnvironment(), SYNTHETIC_FINGERPRINT));
    }

    @Test
    void productionValidationDoesNotDeriveItsExpectedFingerprintFromConnectionValues() {
        assertThrows(IllegalStateException.class,
                () -> StagingTiDbCondition.validateConfiguration(validStagingEnvironment()));
    }

    @Test
    void rejectsUsernameWithoutConfiguredPrefix() {
        Map<String, String> environment = validStagingEnvironment();
        environment.put("STAGING_TIDB_USERNAME", "different-prefix.root");
        assertThrows(IllegalStateException.class,
                () -> StagingTiDbCondition.validateConfiguration(environment, SYNTHETIC_FINGERPRINT));
    }

    @Test
    void rejectsGenericDatabaseVariablesEvenWhenStagingVariablesArePresent() {
        for (String genericName : new String[] {"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            Map<String, String> environment = validStagingEnvironment();
            environment.put(genericName, "must-not-be-used");
            assertThrows(IllegalStateException.class,
                    () -> StagingTiDbCondition.validateConfiguration(environment, SYNTHETIC_FINGERPRINT));
        }
    }

    @Test
    void rejectsChangesToAnyPinnedIdentityField() {
        assertIdentityChangeRejected("STAGING_TIDB_INSTANCE", "other-fixture");
        assertIdentityChangeRejected("STAGING_TIDB_INSTANCE_ID", "other-fixture-id");
        assertIdentityChangeRejected("STAGING_TIDB_HOST", "other.example.invalid");
        assertIdentityChangeRejected("STAGING_TIDB_URL",
                "jdbc:mysql://" + SYNTHETIC_HOST + ":4001/fixture_database?sslMode=VERIFY_IDENTITY");
        assertIdentityChangeRejected("STAGING_TIDB_URL",
                "jdbc:mysql://" + SYNTHETIC_HOST + ":4000/other_database?sslMode=VERIFY_IDENTITY");

        Map<String, String> changedPrefix = validStagingEnvironment();
        changedPrefix.put("STAGING_TIDB_USERNAME_PREFIX", "other-prefix");
        changedPrefix.put("STAGING_TIDB_USERNAME", "other-prefix.root");
        assertThrows(IllegalStateException.class,
                () -> StagingTiDbCondition.validateConfiguration(changedPrefix, SYNTHETIC_FINGERPRINT));
    }

    @Test
    void rejectsUrlHostThatDoesNotMatchConfiguredHost() {
        Map<String, String> environment = validStagingEnvironment();
        environment.put("STAGING_TIDB_URL",
                "jdbc:mysql://other.example.invalid:4000/fixture_database?sslMode=VERIFY_IDENTITY");
        assertThrows(IllegalStateException.class,
                () -> StagingTiDbCondition.validateConfiguration(environment, SYNTHETIC_FINGERPRINT));
    }

    @Test
    void requiresEveryStagingIdentitySetting() {
        for (String requiredName : new String[] {
                "STAGING_TIDB_INSTANCE", "STAGING_TIDB_INSTANCE_ID", "STAGING_TIDB_URL",
                "STAGING_TIDB_HOST", "STAGING_TIDB_USERNAME_PREFIX", "STAGING_TIDB_USERNAME",
                "STAGING_TIDB_PASSWORD"
        }) {
            Map<String, String> environment = validStagingEnvironment();
            environment.remove(requiredName);
            assertThrows(IllegalStateException.class,
                    () -> StagingTiDbCondition.validateConfiguration(environment, SYNTHETIC_FINGERPRINT),
                    requiredName + " must be required");
        }
    }

    private static void assertIdentityChangeRejected(String name, String value) {
        Map<String, String> environment = validStagingEnvironment();
        environment.put(name, value);
        assertThrows(IllegalStateException.class,
                () -> StagingTiDbCondition.validateConfiguration(environment, SYNTHETIC_FINGERPRINT), name);
    }

    private static Map<String, String> validStagingEnvironment() {
        Map<String, String> environment = new HashMap<>();
        environment.put("STAGING_TIDB_INSTANCE", "fixture-staging");
        environment.put("STAGING_TIDB_INSTANCE_ID", "fixture-instance-123");
        environment.put("STAGING_TIDB_URL", "jdbc:mysql://" + SYNTHETIC_HOST
                + ":4000/fixture_database?sslMode=VERIFY_IDENTITY");
        environment.put("STAGING_TIDB_HOST", SYNTHETIC_HOST);
        environment.put("STAGING_TIDB_USERNAME_PREFIX", "fixture-prefix");
        environment.put("STAGING_TIDB_USERNAME", "fixture-prefix.root");
        environment.put("STAGING_TIDB_PASSWORD", "fixture-only-not-a-real-secret");
        return environment;
    }
}
