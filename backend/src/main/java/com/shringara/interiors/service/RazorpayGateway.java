package com.shringara.interiors.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import com.shringara.interiors.config.RazorpayProperties;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

@Component
public class RazorpayGateway {
    private final RazorpayProperties properties;

    public RazorpayGateway(RazorpayProperties properties) { this.properties = properties; }

    public String createTestOrder(long amountPaise, String currency, String receipt) throws RazorpayException {
        RazorpayClient client = new RazorpayClient(properties.getKeyId(), properties.getKeySecret());
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", amountPaise);
        orderRequest.put("currency", currency);
        orderRequest.put("receipt", receipt);
        Order order = client.orders.create(orderRequest);
        return order.get("id").toString();
    }

    public ProviderPayment fetchPayment(String paymentId) throws RazorpayException {
        com.razorpay.Payment payment = new RazorpayClient(properties.getKeyId(), properties.getKeySecret())
                .payments.fetch(paymentId);
        Object amount = payment.get("amount");
        if (!(amount instanceof Number amountValue)) {
            throw new IllegalStateException("Razorpay returned a payment without an integer amount.");
        }
        return new ProviderPayment(
                String.valueOf((Object) payment.get("id")),
                String.valueOf((Object) payment.get("order_id")),
                amountValue.longValue(),
                String.valueOf((Object) payment.get("currency")),
                String.valueOf((Object) payment.get("status")));
    }

    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        try {
            JSONObject attributes = new JSONObject();
            attributes.put("razorpay_order_id", orderId);
            attributes.put("razorpay_payment_id", paymentId);
            attributes.put("razorpay_signature", signature);
            return Utils.verifyPaymentSignature(attributes, properties.getKeySecret());
        } catch (RazorpayException | RuntimeException ignored) {
            return false;
        }
    }

    public record ProviderPayment(String paymentId, String orderId, long amountPaise, String currency, String status) {}
}
