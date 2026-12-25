package com.shringara.interiors.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BrevoEmailService {
    private static final URI EMAIL_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final BrevoHttpTransport transport;
    private final ObjectMapper json;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;

    public BrevoEmailService(
            BrevoHttpTransport transport,
            ObjectMapper json,
            @Value("${app.mail.brevo.api-key:}") String apiKey,
            @Value("${app.mail.from:}") String senderEmail,
            @Value("${app.mail.from-name:}") String senderName) {
        this.transport = transport;
        this.json = json;
        this.apiKey = apiKey;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
    }

    public void sendTextEmail(String recipient, String subject, String text) {
        if (isBlank(apiKey) || isBlank(senderEmail)) {
            throw new EmailDeliveryException("Brevo email delivery is not configured.");
        }
        if (isBlank(recipient) || isBlank(subject) || text == null) {
            throw new EmailDeliveryException("Email recipient, subject, and content are required.");
        }

        try {
            Map<String, Object> sender = new LinkedHashMap<>();
            sender.put("email", senderEmail);
            if (!isBlank(senderName)) sender.put("name", senderName);

            String payload = json.writeValueAsString(Map.of(
                    "sender", sender,
                    "to", List.of(Map.of("email", recipient)),
                    "subject", subject,
                    "textContent", text));
            HttpRequest request = HttpRequest.newBuilder(EMAIL_ENDPOINT)
                    .timeout(REQUEST_TIMEOUT)
                    .header("api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            int status = transport.send(request);
            if (status < 200 || status >= 300) {
                throw new EmailDeliveryException("Brevo rejected the email request (HTTP " + status + ").");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EmailDeliveryException("Brevo email delivery was interrupted.");
        } catch (IOException | JacksonException ex) {
            throw new EmailDeliveryException("Brevo email delivery failed.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
