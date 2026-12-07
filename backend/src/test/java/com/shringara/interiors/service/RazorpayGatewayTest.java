package com.shringara.interiors.service;

import com.shringara.interiors.config.RazorpayProperties;
import org.junit.jupiter.api.Test;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import static org.junit.jupiter.api.Assertions.*;

class RazorpayGatewayTest {
    @Test
    void usesRazorpaySdkForPaymentSignatureVerification() throws Exception {
        String secret = java.util.UUID.randomUUID().toString();
        RazorpayProperties properties = new RazorpayProperties();
        properties.setKeyId("rzp_test_example");
        properties.setKeySecret(secret);
        RazorpayGateway gateway = new RazorpayGateway(properties);
        String orderId = "order_test123";
        String paymentId = "pay_test456";
        String signature = HexFormat.of().formatHex(hmac(secret, orderId + "|" + paymentId));

        assertTrue(gateway.verifyPaymentSignature(orderId, paymentId, signature));
        assertFalse(gateway.verifyPaymentSignature(orderId, paymentId, "0".repeat(64)));
    }

    private byte[] hmac(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
    }
}
