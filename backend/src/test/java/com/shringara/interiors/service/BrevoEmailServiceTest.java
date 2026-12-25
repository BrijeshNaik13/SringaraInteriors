package com.shringara.interiors.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BrevoEmailServiceTest {
    private final BrevoHttpTransport transport = mock(BrevoHttpTransport.class);

    @Test
    void sendsTransactionalEmailThroughBrevoHttpsApi() throws Exception {
        when(transport.send(any(HttpRequest.class))).thenReturn(201);
        BrevoEmailService service = new BrevoEmailService(transport, new ObjectMapper(), "test-api-key", "sender@example.test", "Shringara Interiors");

        service.sendTextEmail("buyer@example.test", "Verify account", "Your verification code is 123456.");

        var request = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(transport).send(request.capture());
        assertEquals("https://api.brevo.com/v3/smtp/email", request.getValue().uri().toString());
        assertEquals("POST", request.getValue().method());
        assertEquals("test-api-key", request.getValue().headers().firstValue("api-key").orElseThrow());
        assertEquals("application/json", request.getValue().headers().firstValue("Content-Type").orElseThrow());
        assertEquals(java.time.Duration.ofSeconds(10), request.getValue().timeout().orElseThrow());
    }

    @Test
    void reportsProviderRejectionWithoutExposingRequestSecrets() throws Exception {
        when(transport.send(any(HttpRequest.class))).thenReturn(401);
        BrevoEmailService service = new BrevoEmailService(transport, new ObjectMapper(), "test-api-key", "sender@example.test", "Shringara Interiors");

        EmailDeliveryException error = assertThrows(EmailDeliveryException.class,
                () -> service.sendTextEmail("buyer@example.test", "Verify account", "OTP 123456"));

        assertEquals("Brevo rejected the email request (HTTP 401).", error.getMessage());
        assertFalse(error.getMessage().contains("test-api-key"));
    }

    @Test
    void failsClearlyWhenApiKeyIsMissingWithoutMakingRequest() {
        BrevoEmailService service = new BrevoEmailService(transport, new ObjectMapper(), " ", "sender@example.test", "Shringara Interiors");

        EmailDeliveryException error = assertThrows(EmailDeliveryException.class,
                () -> service.sendTextEmail("buyer@example.test", "Verify account", "OTP 123456"));

        assertEquals("Brevo email delivery is not configured.", error.getMessage());
        verifyNoInteractions(transport);
    }

    @Test
    void failsClearlyWhenSenderEmailIsMissingWithoutMakingRequest() {
        BrevoEmailService service = new BrevoEmailService(transport, new ObjectMapper(), "test-api-key", " ", "Shringara Interiors");

        EmailDeliveryException error = assertThrows(EmailDeliveryException.class,
                () -> service.sendTextEmail("buyer@example.test", "Verify account", "OTP 123456"));

        assertEquals("Brevo email delivery is not configured.", error.getMessage());
        verifyNoInteractions(transport);
    }
}
