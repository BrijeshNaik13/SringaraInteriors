package com.shringara.interiors.service;

import com.razorpay.RazorpayException;
import com.shringara.interiors.config.RazorpayProperties;
import com.shringara.interiors.dto.CartLineRequest;
import com.shringara.interiors.dto.CreatePaymentOrderRequest;
import com.shringara.interiors.dto.CreatePaymentOrderResponse;
import com.shringara.interiors.dto.PaymentOrderActionRequest;
import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.PurchasedItemSnapshot;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.exception.PaymentFlowException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import com.shringara.interiors.dto.PaymentRecoveryRequest;
import com.shringara.interiors.dto.RecoverablePaymentAttemptResponse;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("5000.00");
    private static final BigDecimal DELIVERY_CHARGE = new BigDecimal("350.00");
    private final RazorpayProperties properties;
    private final RazorpayGateway gateway;
    private final ProductRepository products;
    private final PaymentRepository payments;
    private final PaymentVerificationService paymentVerification;
    private final ObjectMapper objectMapper;
    private final CouponService coupons;
    private final NotificationService notifications;
    private final JwtService jwtService;
    private final UserRepository users;
    private final com.shringara.interiors.repository.StoreSettingsRepository storeSettings;
    private static final long PAYMENT_ATTEMPT_TOKEN_LIFETIME_SECONDS = 24 * 60 * 60;

    public PaymentService(RazorpayProperties properties, RazorpayGateway gateway,
                          ProductRepository products, PaymentRepository payments,
                          PaymentVerificationService paymentVerification, ObjectMapper objectMapper, CouponService coupons, NotificationService notifications,
                          JwtService jwtService, UserRepository users) {
        this(properties,gateway,products,payments,paymentVerification,objectMapper,coupons,notifications,jwtService,users,null);
    }
    @Autowired
    public PaymentService(RazorpayProperties properties, RazorpayGateway gateway,
                          ProductRepository products, PaymentRepository payments,
                          PaymentVerificationService paymentVerification, ObjectMapper objectMapper, CouponService coupons, NotificationService notifications,
                          JwtService jwtService, UserRepository users, com.shringara.interiors.repository.StoreSettingsRepository storeSettings) {
        this.properties = properties;
        this.gateway = gateway;
        this.products = products;
        this.payments = payments;
        this.paymentVerification = paymentVerification;
        this.objectMapper = objectMapper;
        this.coupons = coupons;
        this.notifications=notifications;
        this.jwtService=jwtService;
        this.users=users;
        this.storeSettings=storeSettings;
    }

    public PaymentService(RazorpayProperties properties, RazorpayGateway gateway,
                          ProductRepository products, PaymentRepository payments,
                          PaymentVerificationService paymentVerification, ObjectMapper objectMapper) {
        this(properties,gateway,products,payments,paymentVerification,objectMapper,null,null,null,null);
    }

    public CreatePaymentOrderResponse createOrder(User user, CreatePaymentOrderRequest request) {
        requireTestCredentials();
        String idempotencyKey = request.idempotencyKey() == null || request.idempotencyKey().isBlank()
                ? UUID.randomUUID().toString() : request.idempotencyKey();
        Payment existingAttempt = payments.findByIdempotencyKey(idempotencyKey).orElse(null);
        var settings=storeSettings==null?null:storeSettings.findById(1).orElse(null);
        if(settings!=null&&!settings.isOpen() && existingAttempt == null) throw new PaymentFlowException(HttpStatus.CONFLICT,"STORE_CLOSED","The store is not accepting orders right now.");
        if (request.items() == null || request.items().isEmpty()) {
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        Set<Long> seenIds = new HashSet<>();
        List<PurchasedItemSnapshot> purchaseSnapshot = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartLineRequest line : request.items()) {
            if (line == null || line.productId() == null || line.quantity() < 1 || line.quantity() > 1000) {
                log.warn("PAYMENT_CREATE_REJECTED endpoint={} userId={} stage={} reason={}", "/api/payments/create-order", user.getId(), "CART_VALIDATION", "INVALID_QUANTITY_OR_PRODUCT");
                throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_INVALID", "Your cart has changed. Please review your cart and try again.");
            }
            if (!seenIds.add(line.productId())) {
                log.warn("PAYMENT_CREATE_REJECTED endpoint={} userId={} stage={} productId={} reason={}", "/api/payments/create-order", user.getId(), "CART_VALIDATION", line.productId(), "DUPLICATE_PRODUCT");
                throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_INVALID", "Your cart has changed. Please review your cart and try again.");
            }
            Product product = products.findByIdAndStatusAndCategoryActiveTrue(line.productId(), ProductStatus.ACTIVE)
                    .orElseThrow(() -> {
                        log.warn("PAYMENT_CREATE_REJECTED endpoint={} userId={} stage={} productId={} reason={}", "/api/payments/create-order", user.getId(), "CART_VALIDATION", line.productId(), "PRODUCT_UNAVAILABLE");
                        return new PaymentFlowException(HttpStatus.CONFLICT, "CART_CHANGED", "Your cart has changed. Please review your cart and try again.");
                    });
            if (product.getStock() < line.quantity()) {
                log.warn("PAYMENT_CREATE_REJECTED endpoint={} userId={} stage={} productId={} requestedQuantity={} availableQuantity={} reason={}", "/api/payments/create-order", user.getId(), "STOCK_VALIDATION", product.getId(), line.quantity(), product.getStock(), "INSUFFICIENT_STOCK");
                throw new PaymentFlowException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "One or more products are no longer available. Please update your cart.");
            }
            subtotal = subtotal.add(product.getPrice().multiply(BigDecimal.valueOf(line.quantity())));
            purchaseSnapshot.add(new PurchasedItemSnapshot(product.getId(), product.getName(), product.getSku(),
                    product.getPrice(), line.quantity()));
        }
        BigDecimal threshold=settings==null?FREE_DELIVERY_THRESHOLD:settings.getFreeShippingThreshold();
        BigDecimal charge=settings==null?DELIVERY_CHARGE:settings.getShippingCharge();
        BigDecimal delivery = subtotal.compareTo(threshold) >= 0 ? BigDecimal.ZERO : charge;
        String couponCode=request.couponCode()==null||request.couponCode().isBlank()?null:request.couponCode().trim().toUpperCase(java.util.Locale.ROOT);
        BigDecimal discount = existingAttempt != null ? existingAttempt.getDiscountAmount()
                : couponCode==null?BigDecimal.ZERO:coupons==null?BigDecimal.ZERO:coupons.preview(couponCode,user.getId(),subtotal);
        BigDecimal total = subtotal.add(delivery).subtract(discount).setScale(2);
        final String serializedSnapshot;
        try { serializedSnapshot = objectMapper.writeValueAsString(purchaseSnapshot); }
        catch (JacksonException ex) { throw new IllegalStateException("Unable to prepare the purchase details."); }
        long amountPaise;
        try { amountPaise = total.movePointRight(2).longValueExact(); }
        catch (ArithmeticException ex) { throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_TOTAL_INVALID", "The cart total is outside the supported range."); }
        if (amountPaise <= 0 || total.precision() > 12) throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_TOTAL_INVALID", "The cart total is outside the supported range.");

        String receipt = receiptFor(idempotencyKey);
        Payment payment = existingAttempt;
        boolean newAttempt = false;
        if (payment == null) {
            Payment candidate = new Payment(user.getId(), total, "INR", serializedSnapshot, discount, couponCode,
                    idempotencyKey, receipt);
            try {
                payment = payments.saveAndFlush(candidate);
                newAttempt = true;
            } catch (DataIntegrityViolationException duplicateKey) {
                payment = payments.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> duplicateKey);
            } catch (DataAccessException ex) {
                log.error("PAYMENT_CREATE_FAILED endpoint={} userId={} stage={} databaseError={}",
                        "/api/payments/create-order", user.getId(), "PAYMENT_INTENT_PERSISTENCE", ex.getClass().getSimpleName());
                throw new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_RECORD_UNAVAILABLE", "We could not save the payment request. Please try again.");
            }
            validateSameAttempt(user, payment, total, serializedSnapshot, couponCode);
            if (newAttempt) {
                if (couponCode != null) {
                    if (coupons == null) {
                        payment.markCancelled();
                        payments.save(payment);
                        throw new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE, "COUPON_CONFIGURATION_MISSING", "Coupon redemption is unavailable. Please try again.");
                    }
                    try {
                        coupons.reserve(user.getId(), couponCode, payment.getId(), subtotal);
                    } catch (RuntimeException exception) {
                        payment.markCancelled();
                        payments.save(payment);
                        throw exception;
                    }
                }
                payment.markPending();
                payment = payments.save(payment);
            } else {
                validateExistingAttemptState(payment);
            }
        } else {
            validateSameAttempt(user, payment, total, serializedSnapshot, couponCode);
            validateExistingAttemptState(payment);
        }

        if (payment.getRazorpayOrderId() == null) {
            try {
                if (newAttempt) {
                    String createdId = gateway.createTestOrder(amountPaise, "INR", receipt);
                    if (createdId == null || !createdId.matches("order_[A-Za-z0-9]+")) throw paymentOrderPending();
                    payment.attachRazorpayOrder(createdId);
                    payment = payments.save(payment);
                } else {
                    RazorpayGateway.ProviderOrder recovered = gateway.findOrderByReceipt(receipt);
                    if (recovered == null) throw paymentOrderPending();
                    validateProviderOrder(recovered, receipt, amountPaise);
                    payment.attachRazorpayOrder(recovered.orderId());
                    payment = payments.save(payment);
                }
            } catch (RazorpayException ex) {
                logRazorpayFailure("/api/payments/create-order", user.getId(), "RAZORPAY_ORDER_RECONCILIATION", receipt, ex);
                throw paymentOrderPending();
            } catch (DataAccessException ex) {
                log.error("PAYMENT_CREATE_FAILED endpoint={} userId={} stage={} databaseError={}",
                        "/api/payments/create-order", user.getId(), "PAYMENT_ORDER_LINK_PERSISTENCE", ex.getClass().getSimpleName());
                throw paymentOrderPending();
            }
        } else if (!newAttempt) {
            inspectExistingAttempt(user, payment, receipt, amountPaise);
        }
        return createOrderResponse(user, payment, amountPaise, subtotal, delivery, discount, couponCode);
    }

    private CreatePaymentOrderResponse createOrderResponse(User user, Payment payment, long amountPaise,
                                                            BigDecimal subtotal, BigDecimal delivery,
                                                            BigDecimal discount, String couponCode) {
        String verificationToken = jwtService.issuePaymentAttempt(user.getId(), payment.getRazorpayOrderId(), PAYMENT_ATTEMPT_TOKEN_LIFETIME_SECONDS).value();
        return new CreatePaymentOrderResponse(properties.getKeyId(), payment.getRazorpayOrderId(), amountPaise,
                "INR", toPaise(subtotal), toPaise(delivery), toPaise(discount), couponCode, verificationToken);
    }

    private void validateSameAttempt(User user, Payment payment, BigDecimal total,
                                     String snapshot, String couponCode) {
        if (!payment.getUserId().equals(user.getId()) || payment.getAmount().compareTo(total) != 0
                || !snapshot.equals(payment.getPurchaseSnapshot())
                || !java.util.Objects.equals(couponCode, payment.getCouponCode())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_IDEMPOTENCY_CONFLICT", "This checkout attempt key is already in use for different order details.");
        }
    }

    private void validateExistingAttemptState(Payment payment) {
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_CAPTURED", "This checkout attempt was already paid. Open My Orders to view its receipt.");
        }
        if (payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.CANCELLED) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ATTEMPT_FINALIZED", "This payment attempt is finished. Start a new checkout attempt to pay again.");
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUND_REVIEW", "Razorpay reports a refund for this payment. Do not pay again; support must review this attempt.");
        }
    }

    private void validateProviderOrder(RazorpayGateway.ProviderOrder providerOrder, String receipt, long amountPaise) {
        if (providerOrder.orderId() == null || !providerOrder.orderId().matches("order_[A-Za-z0-9]+")
                || !receipt.equals(providerOrder.receipt()) || providerOrder.amountPaise() != amountPaise
                || !"INR".equals(providerOrder.currency())) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_PENDING", "We could not yet confirm the existing payment order. Do not start another payment; retry this checkout attempt shortly.");
        }
    }

    private PaymentFlowException paymentOrderPending() {
        return new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_ORDER_PENDING",
                "The payment order is still being checked. Do not pay again; retry this checkout attempt shortly.");
    }

    private void inspectExistingAttempt(User user, Payment payment, String receipt, long amountPaise) {
        try {
            RazorpayGateway.ProviderOrder providerOrder = gateway.fetchOrder(payment.getRazorpayOrderId());
            validateProviderOrder(providerOrder, receipt, amountPaise);
            List<RazorpayGateway.ProviderPayment> attempts = gateway.fetchPaymentsForOrder(providerOrder.orderId());
            RazorpayGateway.ProviderPayment captured = attempts.stream()
                    .filter(attempt -> "captured".equalsIgnoreCase(attempt.status())
                            && !isRefundedProviderPayment(attempt))
                    .findFirst().orElse(null);
            if (captured != null) {
                paymentVerification.recordCapturedPayment(user, providerOrder.orderId(), captured);
                throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_CAPTURED", "This checkout attempt has a captured payment. Do not pay again; recover the order or view My Orders.");
            }
            RazorpayGateway.ProviderPayment refunded = attempts.stream()
                    .filter(this::isRefundedProviderPayment).findFirst().orElse(null);
            if (refunded != null) {
                PaymentResultResponse refundResult = paymentVerification.recordRefundStatus(user, providerOrder.orderId(), refunded);
                throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_REFUND_REVIEW", refundResult.message());
            }
            if (providerOrder.attempts() > attempts.size() || attempts.stream().anyMatch(this::isUnresolvedProviderAttempt)) {
                throw paymentOrderPending();
            }
            if (!attempts.isEmpty()) {
                PaymentStatus status = terminalAttemptStatus(attempts);
                RazorpayGateway.ProviderPayment latest = terminalProviderPayment(attempts);
                PaymentResultResponse response = paymentVerification.recordUncapturedStatus(user,
                        providerOrder.orderId(), status, latest);
                throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ATTEMPT_FINALIZED", response.message());
            }
            if (providerOrder.attempts() > 0 || !"created".equalsIgnoreCase(providerOrder.status())) {
                throw paymentOrderPending();
            }
        } catch (RazorpayException ex) {
            logRazorpayFailure("/api/payments/create-order", user.getId(), "EXISTING_ORDER_RECONCILIATION", payment.getRazorpayOrderId(), ex);
            throw paymentOrderPending();
        }
    }

    public PaymentResultResponse verify(User user, VerifyPaymentRequest request) {
        requireTestCredentials();
        final Long tokenUserId;
        try {
            tokenUserId = jwtService.paymentAttemptSubjectId(request.verificationToken(), request.razorpayOrderId());
        } catch (RuntimeException invalidToken) {
            throw new PaymentFlowException(HttpStatus.UNAUTHORIZED, "PAYMENT_ATTEMPT_EXPIRED", "This payment verification authorization is invalid or expired. Sign in to your account and contact support before attempting another payment.");
        }
        if (user != null && !user.getId().equals(tokenUserId)) {
            throw new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found.");
        }
        User paymentOwner = users.findById(tokenUserId)
                .filter(account -> account.getAccountStatus().name().equals("ACTIVE"))
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (!gateway.verifyPaymentSignature(request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature())) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}", "/api/payments/verify", tokenUserId, "SIGNATURE_VERIFICATION", request.razorpayOrderId(), "INVALID_SIGNATURE");
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Payment could not be verified. Please do not retry payment; retry verification or contact support.");
        }
        ownedPayment(paymentOwner, request.razorpayOrderId());
        final RazorpayGateway.ProviderPayment providerPayment;
        try {
            providerPayment = gateway.fetchPayment(request.razorpayPaymentId());
        } catch (RazorpayException ex) {
            logRazorpayFailure("/api/payments/verify", tokenUserId, "RAZORPAY_PAYMENT_LOOKUP", request.razorpayOrderId(), ex);
            throw new PaymentFlowException(HttpStatus.BAD_GATEWAY, "PAYMENT_STATUS_UNAVAILABLE", "Payment could not be verified. Please do not retry payment; retry verification in a moment.");
        }
        if (!request.razorpayPaymentId().equals(providerPayment.paymentId())
                || !request.razorpayOrderId().equals(providerPayment.orderId())) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}", "/api/payments/verify", tokenUserId, "PROVIDER_RESPONSE_VALIDATION", request.razorpayOrderId(), "PAYMENT_ORDER_OR_CURRENCY_MISMATCH");
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Payment could not be verified. Please do not retry payment; retry verification or contact support.");
        }
        return reconcilePayment(paymentOwner, request.razorpayOrderId(), providerPayment, request.delivery());
    }

    public PaymentResultResponse cancel(User user, PaymentOrderActionRequest request) {
        requireTestCredentials();
        return reconcilePaymentState(user, request.razorpayOrderId());
    }

    public PaymentResultResponse fail(User user, PaymentOrderActionRequest request) {
        requireTestCredentials();
        return reconcilePaymentState(user, request.razorpayOrderId());
    }

    public PaymentResultResponse recover(User user, PaymentRecoveryRequest request) {
        requireTestCredentials();
        if (user == null || (request.razorpayOrderId() == null) == (request.paymentAttemptId() == null)) {
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_RECOVERY_REFERENCE_INVALID", "Choose one payment attempt to recover.");
        }
        String orderId = request.razorpayOrderId();
        if (orderId == null) {
            Payment attempt = payments.findByIdAndUserId(request.paymentAttemptId(), user.getId())
                    .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment attempt not found."));
            orderId = attempt.getRazorpayOrderId();
            if (orderId == null) {
                String receipt = attempt.getProviderReference();
                if (receipt == null || !receipt.matches("si_[a-f0-9]{32}")) {
                    return new PaymentResultResponse("PENDING", "This payment attempt is still being reconciled. Do not pay again; support may need to review it.", attempt.getRazorpayPaymentId());
                }
                try {
                    RazorpayGateway.ProviderOrder providerOrder = gateway.findOrderByReceipt(receipt);
                    if (providerOrder == null) {
                        return new PaymentResultResponse("PENDING", "Razorpay has not yet confirmed whether an order was created. Do not pay again; retry recovery shortly.", attempt.getRazorpayPaymentId());
                    }
                    validateProviderOrder(providerOrder, receipt, attempt.getAmount().movePointRight(2).longValueExact());
                    attempt.attachRazorpayOrder(providerOrder.orderId());
                    payments.save(attempt);
                    orderId = providerOrder.orderId();
                } catch (RazorpayException ex) {
                    logRazorpayFailure("/api/payments/recover", user.getId(), "RAZORPAY_RECEIPT_RECONCILIATION", receipt, ex);
                    return new PaymentResultResponse("PENDING", "Razorpay has not yet confirmed whether an order was created. Do not pay again; retry recovery shortly.", attempt.getRazorpayPaymentId());
                }
            }
        }
        return reconcileProviderOrder(user, orderId, request.delivery());
    }

    public List<RecoverablePaymentAttemptResponse> recoverableAttempts(User user) {
        if (user == null) throw new PaymentFlowException(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Sign in to review payment attempts.");
        List<PaymentStatus> statuses = List.of(PaymentStatus.CREATED, PaymentStatus.PENDING, PaymentStatus.AUTHORIZED,
                PaymentStatus.SUCCESS, PaymentStatus.FAILED, PaymentStatus.CANCELLED,
                PaymentStatus.REFUNDED, PaymentStatus.PARTIALLY_REFUNDED);
        return payments.findRecoverableAttempts(user.getId(), statuses, org.springframework.data.domain.PageRequest.of(0, 10))
                .stream().map(payment -> new RecoverablePaymentAttemptResponse(payment.getId(), payment.getRazorpayOrderId(),
                        payment.getStatus().name(), payment.getAmount(), payment.getCurrency(), payment.getCreatedAt()))
                .toList();
    }

    private PaymentResultResponse reconcileProviderOrder(User user, String orderId,
                                                         com.shringara.interiors.dto.PaymentDeliveryRequest delivery) {
        requireTestCredentials();
        Payment payment = ownedPayment(user, orderId);
        final RazorpayGateway.ProviderOrder providerOrder;
        final List<RazorpayGateway.ProviderPayment> providerPayments;
        try {
            providerOrder = gateway.fetchOrder(orderId);
            providerPayments = gateway.fetchPaymentsForOrder(orderId);
        } catch (RazorpayException ex) {
            logRazorpayFailure("/api/payments/recover", user.getId(), "RAZORPAY_ORDER_RECONCILIATION", orderId, ex);
            return new PaymentResultResponse("PENDING", "We are still checking Razorpay. Do not pay again; retry verification shortly.", payment.getRazorpayPaymentId());
        }
        if (providerOrder == null || !orderId.equals(providerOrder.orderId())
                || providerOrder.amountPaise() != payment.getAmount().movePointRight(2).longValueExact()
                || !payment.getCurrency().equals(providerOrder.currency())
                || (payment.getProviderReference() != null && payment.getProviderReference().startsWith("si_")
                    && !payment.getProviderReference().equals(providerOrder.receipt()))) {
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Razorpay order details do not match this checkout.");
        }
        RazorpayGateway.ProviderPayment captured = providerPayments.stream()
                .filter(providerPayment -> "captured".equalsIgnoreCase(providerPayment.status())
                        && !isRefundedProviderPayment(providerPayment))
                .findFirst().orElse(null);
        if (captured != null) return reconcilePayment(user, orderId, captured, delivery);
        RazorpayGateway.ProviderPayment refunded = providerPayments.stream()
                .filter(this::isRefundedProviderPayment).findFirst().orElse(null);
        if (refunded != null) return reconcilePayment(user, orderId, refunded, delivery);
        if (providerOrder.attempts() > providerPayments.size()
                || providerPayments.stream().anyMatch(this::isUnresolvedProviderAttempt)
                || providerPayments.isEmpty()) {
            return paymentVerification.recordUncapturedStatus(user, orderId, PaymentStatus.PENDING, null);
        }
        return paymentVerification.recordUncapturedStatus(user, orderId, terminalAttemptStatus(providerPayments),
                terminalProviderPayment(providerPayments));
    }

    private boolean isUnresolvedProviderAttempt(RazorpayGateway.ProviderPayment attempt) {
        String status = attempt.status() == null ? "" : attempt.status().toLowerCase(java.util.Locale.ROOT);
        return !"captured".equals(status) && !isTerminalFailure(attempt);
    }

    private boolean isRefundedProviderPayment(RazorpayGateway.ProviderPayment attempt) {
        String status = attempt.status() == null ? "" : attempt.status().toLowerCase(java.util.Locale.ROOT);
        return "refunded".equals(status) || "partially_refunded".equals(status)
                || attempt.refundedAmountPaise() > 0;
    }

    private boolean isCancelledProviderAttempt(RazorpayGateway.ProviderPayment attempt) {
        return "cancelled".equalsIgnoreCase(attempt.status())
                || "payment_cancelled".equalsIgnoreCase(attempt.errorReason());
    }

    private boolean isTerminalFailure(RazorpayGateway.ProviderPayment attempt) {
        return "failed".equalsIgnoreCase(attempt.status()) || isCancelledProviderAttempt(attempt);
    }

    private PaymentStatus terminalAttemptStatus(List<RazorpayGateway.ProviderPayment> attempts) {
        return attempts.stream().anyMatch(attempt -> !isCancelledProviderAttempt(attempt))
                ? PaymentStatus.FAILED : PaymentStatus.CANCELLED;
    }

    private RazorpayGateway.ProviderPayment terminalProviderPayment(List<RazorpayGateway.ProviderPayment> attempts) {
        if (terminalAttemptStatus(attempts) == PaymentStatus.FAILED) {
            return attempts.stream().filter(attempt -> !isCancelledProviderAttempt(attempt)).findFirst().orElseThrow();
        }
        return attempts.getLast();
    }

    private PaymentResultResponse reconcilePaymentState(User user, String orderId) {
        PaymentResultResponse result = reconcileProviderOrder(user, orderId, null);
        if ("SUCCESS".equals(result.status())) {
            return new PaymentResultResponse("SUCCESS", "Razorpay confirms that this payment was captured. Continue payment recovery to finish the order.", result.razorpayPaymentId());
        }
        return result;
    }

    private PaymentResultResponse reconcilePayment(User user, String orderId,
                                                   RazorpayGateway.ProviderPayment providerPayment,
                                                   com.shringara.interiors.dto.PaymentDeliveryRequest delivery) {
        String status = providerPayment.status() == null ? "" : providerPayment.status().toLowerCase(java.util.Locale.ROOT);
        if ("refunded".equals(status) || "partially_refunded".equals(status)
                || providerPayment.refundedAmountPaise() > 0) {
            return paymentVerification.recordRefundStatus(user, orderId, providerPayment);
        }
        if ("captured".equals(status)) {
            paymentVerification.recordCapturedPayment(user, orderId, providerPayment);
            if (delivery == null) return new PaymentResultResponse("SUCCESS", "Payment was captured. Add delivery details to finish placing the order.", providerPayment.paymentId());
            try {
                return paymentVerification.completeOrder(user, orderId, providerPayment.paymentId(), delivery);
            } catch (ResponseStatusException orderFailure) {
                boolean stockConflict = orderFailure.getStatusCode().value() == HttpStatus.CONFLICT.value()
                        && orderFailure.getReason() != null
                        && (orderFailure.getReason().startsWith("Insufficient stock")
                            || orderFailure.getReason().contains("no longer available"));
                String message = stockConflict
                        ? "Your payment was captured, but stock changed before the order could be placed. Do not pay again; contact support to recover this order."
                        : "Your payment was captured, but the order could not be finalized yet. Do not pay again; retry order recovery or contact support.";
                log.warn("PAYMENT_ORDER_RECOVERY_REQUIRED endpoint={} userId={} reference={} reason={}",
                        "/api/payments/recover", user.getId(), orderId, stockConflict ? "STOCK_CONFLICT" : "ORDER_FINALIZATION_FAILED");
                return new PaymentResultResponse("RECOVERY_REQUIRED", message, providerPayment.paymentId());
            }
        }
        if ("authorized".equals(status)) return paymentVerification.recordAuthorizedPayment(user, orderId, providerPayment);
        PaymentStatus mapped = "cancelled".equals(status) || "payment_cancelled".equalsIgnoreCase(providerPayment.errorReason())
                ? PaymentStatus.CANCELLED : "failed".equals(status) ? PaymentStatus.FAILED : PaymentStatus.PENDING;
        return paymentVerification.recordUncapturedStatus(user, orderId, mapped, providerPayment);
    }

    private Payment ownedPayment(User user, String orderId) {
        Payment payment = payments.findByRazorpayOrderId(orderId)
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (user == null || !payment.getUserId().equals(user.getId())) {
            throw new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found.");
        }
        return payment;
    }

    private void requireTestCredentials() {
        if (!properties.isTestModeConfigured()) {
            throw new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_CONFIGURATION_MISSING",
                    "Razorpay TEST credentials are not configured for this backend.");
        }
    }

    private void logRazorpayFailure(String endpoint, Long userId, String stage, String reference, RazorpayException ex) {
        log.warn("PAYMENT_PROVIDER_FAILED endpoint={} userId={} stage={} reference={} razorpayStatus={} razorpayCode={} description={}",
                endpoint, userId, stage, reference, ex.getStatusCode(), safe(ex.getCode()), safe(ex.getDescription()));
    }

    private String safe(String value) {
        if (value == null || value.isBlank()) return "unavailable";
        return value.replaceAll("[\\r\\n\\t]", " ").substring(0, Math.min(value.length(), 240));
    }

    private long toPaise(BigDecimal rupees) { return rupees.movePointRight(2).longValueExact(); }

    private String receiptFor(String idempotencyKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(idempotencyKey.getBytes(StandardCharsets.UTF_8));
            return "si_" + HexFormat.of().formatHex(digest).substring(0, 32);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }
}
