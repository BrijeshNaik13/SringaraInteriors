package com.shringara.interiors.service;

import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.OrderResponse;
import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.exception.PaymentFlowException;
import com.shringara.interiors.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentVerificationService {
    private static final Logger log = LoggerFactory.getLogger(PaymentVerificationService.class);
    private final PaymentRepository payments;
    private final CouponService coupons;
    private final NotificationService notifications;
    private final OrderService orders;

    @Autowired
    public PaymentVerificationService(PaymentRepository payments, CouponService coupons,
                                      NotificationService notifications, OrderService orders) {
        this.payments = payments;
        this.coupons = coupons;
        this.notifications = notifications;
        this.orders = orders;
    }

    public PaymentVerificationService(PaymentRepository payments) { this(payments, null, null, null); }

    @Transactional
    public PaymentResultResponse recordCapturedPayment(User user, VerifyPaymentRequest request,
                                                       RazorpayGateway.ProviderPayment providerPayment) {
        return recordCapturedPayment(user, request.razorpayOrderId(), providerPayment);
    }

    @Transactional
    public PaymentResultResponse recordCapturedPayment(User user, String expectedOrderId,
                                                       RazorpayGateway.ProviderPayment providerPayment) {
        validateProviderPayment(expectedOrderId, providerPayment);
        if (!"captured".equalsIgnoreCase(providerPayment.status())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_NOT_CAPTURED", "Razorpay has not confirmed capture.");
        }
        Payment payment = ownedPaymentForUpdate(user, expectedOrderId);
        validateAmount(payment, providerPayment);
        if (payment.hasRefundStatus()) return refundResult(payment);
        if (providerPayment.refundedAmountPaise() < 0) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUND_STATUS_INVALID", "Razorpay returned an invalid refund amount. Manual payment review is required.");
        }
        if (providerPayment.refundedAmountPaise() >= providerPayment.amountPaise()) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUNDED", "This payment has already been refunded and cannot be used to place an order.");
        }
        if (providerPayment.refundedAmountPaise() > 0) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_PARTIALLY_REFUNDED", "Razorpay reports a partial refund. Do not pay again; manual payment review is required before an order can be finalized.");
        }
        if (payments.existsByRazorpayPaymentId(providerPayment.paymentId())
                && !providerPayment.paymentId().equals(payment.getRazorpayPaymentId())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_USED", "This payment has already been used.");
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            if (!providerPayment.paymentId().equals(payment.getRazorpayPaymentId())) {
                throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_COMPLETED", "This payment order has already been completed.");
            }
            return new PaymentResultResponse("SUCCESS", "Payment was already verified.", payment.getRazorpayPaymentId());
        }

        // Provider capture is authoritative, including when a browser callback previously
        // recorded a failure or cancellation before the capture became visible.
        payment.markSuccess(providerPayment.paymentId());
        payments.save(payment);
        if (coupons != null) coupons.redeem(payment.getId());
        if (notifications != null) {
            notifications.customer(user.getId(), "PAYMENT_SUCCESS", "Payment successful", "Your payment was verified successfully.", payment.getOrderId());
            notifications.admins("PAYMENT_SUCCESS", "Payment received", "A customer payment was verified.", payment.getOrderId());
        }
        return new PaymentResultResponse("SUCCESS", "Payment verified successfully.", providerPayment.paymentId());
    }

    @Transactional
    public PaymentResultResponse recordAuthorizedPayment(User user, String expectedOrderId,
                                                         RazorpayGateway.ProviderPayment providerPayment) {
        validateProviderPayment(expectedOrderId, providerPayment);
        if (!"authorized".equalsIgnoreCase(providerPayment.status())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_STATUS_UNAVAILABLE", "Razorpay has not confirmed an authorized payment.");
        }
        Payment payment = ownedPaymentForUpdate(user, expectedOrderId);
        validateAmount(payment, providerPayment);
        if (payment.hasRefundStatus()) return refundResult(payment);
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return new PaymentResultResponse("SUCCESS", "Payment was already captured and verified.", payment.getRazorpayPaymentId());
        }
        payment.markAuthorized(providerPayment.paymentId());
        payments.save(payment);
        return new PaymentResultResponse("AUTHORIZED", "Payment is authorized but has not been captured. Do not pay again; we are checking its status.", providerPayment.paymentId());
    }

    @Transactional
    public PaymentResultResponse recordRefundStatus(User user, String expectedOrderId,
                                                    RazorpayGateway.ProviderPayment providerPayment) {
        validateProviderPayment(expectedOrderId, providerPayment);
        Payment payment = ownedPaymentForUpdate(user, expectedOrderId);
        validateAmount(payment, providerPayment);
        long refundedAmountPaise = providerPayment.refundedAmountPaise();
        if (refundedAmountPaise < 0 || refundedAmountPaise > providerPayment.amountPaise()) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUND_STATUS_INVALID", "Razorpay returned an invalid refund amount. Manual payment review is required.");
        }
        String providerStatus = providerPayment.status().toLowerCase(java.util.Locale.ROOT);
        boolean providerReportsRefund = "refunded".equals(providerStatus) || "partially_refunded".equals(providerStatus);
        if (refundedAmountPaise == 0 && !providerReportsRefund) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUND_STATUS_INVALID", "Razorpay has not confirmed a refund. Manual payment review is required.");
        }
        if (payments.existsByRazorpayPaymentId(providerPayment.paymentId())
                && !providerPayment.paymentId().equals(payment.getRazorpayPaymentId())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_USED", "This payment has already been used.");
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS
                && !providerPayment.paymentId().equals(payment.getRazorpayPaymentId())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_COMPLETED", "This payment order has already been completed by another payment.");
        }

        PaymentStatus refundStatus = refundedAmountPaise >= providerPayment.amountPaise()
                || "refunded".equals(providerStatus)
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        if (payment.getStatus() == PaymentStatus.REFUNDED
                || (payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED
                    && refundStatus == PaymentStatus.PARTIALLY_REFUNDED)) {
            return refundResult(payment);
        }
        if (refundStatus != payment.getStatus() || !providerPayment.paymentId().equals(payment.getRazorpayPaymentId())) {
            payment.markRefundStatus(providerPayment.paymentId(), refundStatus);
            payments.save(payment);
        }
        return refundResult(payment);
    }

    @Transactional
    public PaymentResultResponse recordUncapturedStatus(User user, String orderId, PaymentStatus status,
                                                        RazorpayGateway.ProviderPayment providerPayment) {
        if (status != PaymentStatus.PENDING && status != PaymentStatus.FAILED && status != PaymentStatus.CANCELLED) {
            throw new IllegalArgumentException("Only an uncaptured provider status can be recorded here.");
        }
        Payment payment = ownedPaymentForUpdate(user, orderId);
        if (payment.hasRefundStatus()) return refundResult(payment);
        String paymentId = providerPayment == null ? null : providerPayment.paymentId();
        if (providerPayment != null) {
            validateProviderPayment(orderId, providerPayment);
            if (providerPayment.amountPaise() != payment.getAmount().movePointRight(2).longValueExact()) {
                throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "The provider payment amount does not match checkout.");
            }
            if ("captured".equalsIgnoreCase(providerPayment.status())) {
                throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_NOT_CAPTURED", "A captured payment must use the capture reconciliation path.");
            }
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return new PaymentResultResponse("SUCCESS", "A captured payment was already verified.", payment.getRazorpayPaymentId());
        }
        if (paymentId != null && !paymentId.isBlank()
                && payments.existsByRazorpayPaymentId(paymentId)
                && !paymentId.equals(payment.getRazorpayPaymentId())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_USED", "This payment has already been used.");
        }
        switch (status) {
            case FAILED -> payment.markFailed();
            case CANCELLED -> payment.markCancelled();
            default -> payment.markPending();
        }
        if (paymentId != null && !paymentId.isBlank()) payment.setProviderPaymentIdForUncaptured(paymentId);
        payments.save(payment);
        return switch (status) {
            case FAILED -> new PaymentResultResponse("FAILED", "Razorpay confirmed that this payment attempt failed. Your cart is safe; you may start a new payment attempt.", paymentId);
            case CANCELLED -> new PaymentResultResponse("CANCELLED", "Razorpay confirmed that this payment attempt was cancelled. Your cart is safe.", paymentId);
            default -> new PaymentResultResponse("PENDING", "Razorpay has not confirmed a final payment result. Do not pay again; retry verification shortly.", paymentId);
        };
    }

    private PaymentResultResponse refundResult(Payment payment) {
        boolean fullyRefunded = payment.getStatus() == PaymentStatus.REFUNDED;
        String message = fullyRefunded
                ? "Razorpay confirms this payment was refunded. Do not pay again; contact support before continuing."
                : "Razorpay reports a partial refund. Do not pay again; manual payment review is required before an order can be finalized.";
        return new PaymentResultResponse(payment.getStatus().name(), message, payment.getRazorpayPaymentId());
    }

    public PaymentResultResponse completeOrder(User user, VerifyPaymentRequest request) {
        return completeOrder(user, request.razorpayOrderId(), request.razorpayPaymentId(), request.delivery());
    }

    public PaymentResultResponse completeOrder(User user, String orderId, String paymentId,
                                               PaymentDeliveryRequest delivery) {
        if (orders == null) throw new IllegalStateException("Order completion is not configured.");
        OrderResponse order = orders.create(user, new CreateOrderRequest(orderId, delivery.recipientName(),
                delivery.phone(), delivery.addressLine1(), delivery.addressLine2(), delivery.city(), delivery.region(),
                delivery.postalCode(), delivery.countryCode()));
        return new PaymentResultResponse("SUCCESS", "Payment verified and order placed successfully.", paymentId, order);
    }

    private void validateProviderPayment(String expectedOrderId, RazorpayGateway.ProviderPayment providerPayment) {
        if (providerPayment == null || providerPayment.paymentId() == null
                || !providerPayment.paymentId().matches("pay_[A-Za-z0-9]+")
                || !expectedOrderId.equals(providerPayment.orderId())
                || providerPayment.status() == null || providerPayment.status().isBlank()
                || !"INR".equals(providerPayment.currency())) {
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Razorpay payment details do not match this payment order.");
        }
    }

    private void validateAmount(Payment payment, RazorpayGateway.ProviderPayment providerPayment) {
        if (providerPayment.amountPaise() != payment.getAmount().movePointRight(2).longValueExact()) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}",
                    "/api/payments/verify", payment.getUserId(), "AMOUNT_VALIDATION", payment.getRazorpayOrderId(), "AMOUNT_MISMATCH");
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "The verified payment amount does not match the checkout total.");
        }
        if (!"INR".equals(payment.getCurrency())) {
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "The verified payment currency does not match checkout.");
        }
    }

    private Payment ownedPaymentForUpdate(User user, String orderId) {
        Payment payment = payments.findByRazorpayOrderIdForUpdate(orderId)
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (user == null || !payment.getUserId().equals(user.getId())) {
            throw new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found.");
        }
        return payment;
    }
}
