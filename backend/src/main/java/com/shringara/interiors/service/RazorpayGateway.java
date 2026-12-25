package com.shringara.interiors.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import com.shringara.interiors.config.RazorpayProperties;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;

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

    public ProviderOrder findOrderByReceipt(String receipt) throws RazorpayException {
        List<Order> matches = new RazorpayClient(properties.getKeyId(), properties.getKeySecret())
                .orders.fetchAll(new JSONObject().put("receipt", receipt))
                .stream()
                .filter(order -> receipt.equals(text(order, "receipt")))
                .toList();
        if (matches.size() > 1) throw new IllegalStateException("Razorpay returned multiple orders for one receipt.");
        if (matches.isEmpty()) return null;
        return order(matches.getFirst());
    }

    public ProviderOrder fetchOrder(String orderId) throws RazorpayException {
        return order(new RazorpayClient(properties.getKeyId(), properties.getKeySecret()).orders.fetch(orderId));
    }

    public List<ProviderPayment> fetchPaymentsForOrder(String orderId) throws RazorpayException {
        List<ProviderPayment> result = new ArrayList<>();
        for (com.razorpay.Payment payment : new RazorpayClient(properties.getKeyId(), properties.getKeySecret())
                .orders.fetchPayments(orderId)) result.add(providerPayment(payment));
        return List.copyOf(result);
    }

    public ProviderPayment fetchPayment(String paymentId) throws RazorpayException {
        com.razorpay.Payment payment = new RazorpayClient(properties.getKeyId(), properties.getKeySecret())
                .payments.fetch(paymentId);
        return providerPayment(payment);
    }

    private ProviderPayment providerPayment(com.razorpay.Payment payment) {
        Object amount = payment.get("amount");
        if (!(amount instanceof Number amountValue)) {
            throw new IllegalStateException("Razorpay returned a payment without an integer amount.");
        }
        Object refunded = payment.get("amount_refunded");
        return new ProviderPayment(
                text(payment, "id"),
                text(payment, "order_id"),
                amountValue.longValue(),
                text(payment, "currency"),
                text(payment, "status"),
                text(payment, "error_reason"),
                text(payment, "error_code"),
                refunded instanceof Number number ? number.longValue() : 0L);
    }

    private ProviderOrder order(Order order) {
        Object amount = order.get("amount");
        Object attempts = order.get("attempts");
        Object amountPaid = order.get("amount_paid");
        Object amountDue = order.get("amount_due");
        return new ProviderOrder(text(order, "id"), text(order, "receipt"), text(order, "status"),
                text(order, "currency"), amount instanceof Number number ? number.longValue() : -1L,
                attempts instanceof Number number ? number.intValue() : 0,
                amountPaid instanceof Number number ? number.longValue() : 0L,
                amountDue instanceof Number number ? number.longValue() : -1L);
    }

    private String text(com.razorpay.Entity entity, String field) {
        Object value = entity.get(field);
        return value == null ? null : String.valueOf(value);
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

    public record ProviderPayment(String paymentId, String orderId, long amountPaise, String currency, String status,
                                  String errorReason, String errorCode, long refundedAmountPaise) {
        public ProviderPayment(String paymentId, String orderId, long amountPaise, String currency, String status) {
            this(paymentId, orderId, amountPaise, currency, status, null, null, 0L);
        }
    }
    public record ProviderOrder(String orderId, String receipt, String status, String currency, long amountPaise,
                                int attempts, long amountPaidPaise, long amountDuePaise) {}
}
