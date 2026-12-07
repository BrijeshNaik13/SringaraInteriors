package com.shringara.interiors.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.security.SecureRandom;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class JwtServicePaymentAttemptTest {
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "encodedSecret", Base64.getEncoder().encodeToString(secret));
    }

    @Test
    void attemptTokenIsBoundToCustomerAndRazorpayOrderAndIsNotAnAccessToken() {
        String token = jwtService.issuePaymentAttempt(12L, "order_test123", 3600).value();

        assertEquals(12L, jwtService.paymentAttemptSubjectId(token, "order_test123"));
        assertThrows(RuntimeException.class, () -> jwtService.paymentAttemptSubjectId(token, "order_other"));
        assertThrows(RuntimeException.class, () -> jwtService.subjectId(token));
    }

    @Test
    void expiredAttemptTokenCannotAuthorizeRecovery() {
        String token = jwtService.issuePaymentAttempt(12L, "order_test123", -1).value();

        assertThrows(RuntimeException.class, () -> jwtService.paymentAttemptSubjectId(token, "order_test123"));
    }
}
