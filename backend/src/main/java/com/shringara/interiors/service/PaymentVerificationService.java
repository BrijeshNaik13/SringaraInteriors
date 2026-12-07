package com.shringara.interiors.service;

import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.OrderResponse;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.exception.PaymentFlowException;
import com.shringara.interiors.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentVerificationService {
    private static final Logger log = LoggerFactory.getLogger(PaymentVerificationService.class);
    private final PaymentRepository payments;
    private final CouponService coupons;
    private final NotificationService notifications;
    private final OrderService orders;

    @Autowired public PaymentVerificationService(PaymentRepository payments,CouponService coupons,NotificationService notifications,OrderService orders) { this.payments = payments;this.coupons=coupons;this.notifications=notifications;this.orders=orders; }
    public PaymentVerificationService(PaymentRepository payments) { this(payments,null,null,null); }

    @Transactional
    public PaymentResultResponse recordCapturedPayment(User user, VerifyPaymentRequest request,
                                                       RazorpayGateway.ProviderPayment providerPayment) {
        Payment payment = payments.findByRazorpayOrderIdForUpdate(request.razorpayOrderId())
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (!payment.getUserId().equals(user.getId())) {
            throw new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found.");
        }
        if (providerPayment.amountPaise() != payment.getAmount().movePointRight(2).longValueExact()) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}", "/api/payments/verify", user.getId(), "AMOUNT_VALIDATION", request.razorpayOrderId(), "AMOUNT_MISMATCH");
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Payment could not be verified. Please do not retry payment; retry verification or contact support.");
        }
        if (payments.existsByRazorpayPaymentId(request.razorpayPaymentId())
                && !request.razorpayPaymentId().equals(payment.getRazorpayPaymentId())) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}", "/api/payments/verify", user.getId(), "PAYMENT_ID_UNIQUENESS", request.razorpayOrderId(), "PAYMENT_ALREADY_USED");
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_USED", "This payment has already been used.");
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS && !request.razorpayPaymentId().equals(payment.getRazorpayPaymentId())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_COMPLETED", "This payment order has already been completed.");
        }
        if (payment.getStatus() != PaymentStatus.SUCCESS && payment.getStatus() != PaymentStatus.CREATED && payment.getStatus() != PaymentStatus.PENDING) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_INACTIVE", "This payment order is no longer active.");
        }
        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            payment.markSuccess(request.razorpayPaymentId());
            payments.save(payment);
            if(coupons!=null) coupons.redeem(payment.getId());
            if(notifications!=null) {
                notifications.customer(user.getId(),"PAYMENT_SUCCESS","Payment successful","Your payment was verified successfully.",payment.getOrderId());
                notifications.admins("PAYMENT_SUCCESS","Payment received","A customer payment was verified.",payment.getOrderId());
            }
        }
        return new PaymentResultResponse("SUCCESS", "Payment verified successfully.", payment.getRazorpayPaymentId());
    }

    public PaymentResultResponse completeOrder(User user, VerifyPaymentRequest request) {
        if (orders == null) throw new IllegalStateException("Order completion is not configured.");
        var address = request.delivery();
        OrderResponse order = orders.create(user, new CreateOrderRequest(request.razorpayOrderId(), address.recipientName(),
                address.phone(), address.addressLine1(), address.addressLine2(), address.city(), address.region(),
                address.postalCode(), address.countryCode()));
        return new PaymentResultResponse("SUCCESS", "Payment verified and order placed successfully.", request.razorpayPaymentId(), order);
    }
}
