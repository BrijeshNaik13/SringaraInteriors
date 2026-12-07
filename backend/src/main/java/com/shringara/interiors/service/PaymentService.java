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
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
        var settings=storeSettings==null?null:storeSettings.findById(1).orElse(null);
        if(settings!=null&&!settings.isOpen()) throw new PaymentFlowException(HttpStatus.CONFLICT,"STORE_CLOSED","The store is not accepting orders right now.");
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
        BigDecimal discount = couponCode==null?BigDecimal.ZERO:coupons==null?BigDecimal.ZERO:coupons.preview(couponCode,user.getId(),subtotal);
        BigDecimal total = subtotal.add(delivery).subtract(discount).setScale(2);
        final String serializedSnapshot;
        try { serializedSnapshot = objectMapper.writeValueAsString(purchaseSnapshot); }
        catch (JacksonException ex) { throw new IllegalStateException("Unable to prepare the purchase details."); }
        long amountPaise;
        try { amountPaise = total.movePointRight(2).longValueExact(); }
        catch (ArithmeticException ex) { throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_TOTAL_INVALID", "The cart total is outside the supported range."); }
        if (amountPaise <= 0 || total.precision() > 12) throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "CART_TOTAL_INVALID", "The cart total is outside the supported range.");

        String receipt = "si_" + UUID.randomUUID().toString().replace("-", "");
        final String razorpayOrderId;
        try {
            razorpayOrderId = gateway.createTestOrder(amountPaise, "INR", receipt);
        } catch (RazorpayException ex) {
            logRazorpayFailure("/api/payments/create-order", user.getId(), "RAZORPAY_ORDER_CREATION", null, ex);
            throw new PaymentFlowException(HttpStatus.BAD_GATEWAY, "PAYMENT_ORDER_CREATION_FAILED", "We could not create the payment order. Please try again.");
        }
        if (razorpayOrderId == null || !razorpayOrderId.matches("order_[A-Za-z0-9]+")) {
            log.warn("PAYMENT_CREATE_FAILED endpoint={} userId={} stage={} reason={}", "/api/payments/create-order", user.getId(), "RAZORPAY_ORDER_RESPONSE", "INVALID_ORDER_ID");
            throw new PaymentFlowException(HttpStatus.BAD_GATEWAY, "PAYMENT_ORDER_CREATION_FAILED", "We could not create the payment order. Please try again.");
        }
        try {
            Payment payment=payments.save(new Payment(user.getId(), total, "INR", razorpayOrderId, serializedSnapshot, discount, couponCode));
            if(couponCode!=null) {
                if(coupons==null) throw new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE,"COUPON_CONFIGURATION_MISSING","Coupon redemption is unavailable. Please try again.");
                try { coupons.reserve(user.getId(),couponCode,payment.getId(),subtotal); }
                catch(RuntimeException exception) { payment.markCancelled();payments.save(payment);throw exception; }
            }
        } catch (DataAccessException ex) {
            log.error("PAYMENT_CREATE_FAILED endpoint={} userId={} stage={} razorpayOrderId={} databaseError={}",
                    "/api/payments/create-order", user.getId(), "PAYMENT_RECORD_PERSISTENCE", razorpayOrderId, ex.getClass().getSimpleName());
            throw new PaymentFlowException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_RECORD_UNAVAILABLE", "We could not save the payment request. Please try again before opening checkout.");
        }
        String verificationToken = jwtService.issuePaymentAttempt(user.getId(), razorpayOrderId, PAYMENT_ATTEMPT_TOKEN_LIFETIME_SECONDS).value();
        return new CreatePaymentOrderResponse(properties.getKeyId(), razorpayOrderId, amountPaise,
                "INR", toPaise(subtotal), toPaise(delivery), toPaise(discount), couponCode, verificationToken);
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
                || !request.razorpayOrderId().equals(providerPayment.orderId())
                || !"INR".equals(providerPayment.currency())) {
            log.warn("PAYMENT_VERIFY_FAILED endpoint={} userId={} stage={} reference={} reason={}", "/api/payments/verify", tokenUserId, "PROVIDER_RESPONSE_VALIDATION", request.razorpayOrderId(), "PAYMENT_ORDER_OR_CURRENCY_MISMATCH");
            throw new PaymentFlowException(HttpStatus.BAD_REQUEST, "PAYMENT_VERIFICATION_FAILED", "Payment could not be verified. Please do not retry payment; retry verification or contact support.");
        }
        if (!"captured".equalsIgnoreCase(providerPayment.status())) {
            log.info("PAYMENT_VERIFY_PENDING endpoint={} userId={} stage={} reference={} providerStatus={}", "/api/payments/verify", tokenUserId, "CAPTURE_CONFIRMATION", request.razorpayOrderId(), safe(providerPayment.status()));
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_NOT_CAPTURED", "Payment is still processing. Do not pay again; retry verification in a moment.");
        }
        paymentVerification.recordCapturedPayment(paymentOwner, request, providerPayment);
        return paymentVerification.completeOrder(paymentOwner, request);
    }

    @Transactional
    public PaymentResultResponse cancel(User user, PaymentOrderActionRequest request) {
        requireTestCredentials();
        Payment payment = ownedPaymentForUpdate(user, request.razorpayOrderId());
        if (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING) {
            payment.markCancelled();
            payments.save(payment);
            if(coupons!=null) coupons.release(payment.getId());
            if(notifications!=null) notifications.customer(user.getId(),"PAYMENT_CANCELLED","Payment cancelled","Your payment checkout was cancelled.",payment.getOrderId());
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_COMPLETED", "This payment order has already been completed.");
        }
        return new PaymentResultResponse(payment.getStatus().name(), "Payment checkout was closed.", null);
    }

    @Transactional
    public PaymentResultResponse fail(User user, PaymentOrderActionRequest request) {
        requireTestCredentials();
        Payment payment = ownedPaymentForUpdate(user, request.razorpayOrderId());
        if (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING) {
            payment.markFailed();
            payments.save(payment);
            if(coupons!=null) coupons.release(payment.getId());
            if(notifications!=null) {
                notifications.customer(user.getId(),"PAYMENT_FAILED","Payment not completed","Your payment did not complete. Your cart is still available.",payment.getOrderId());
                notifications.admins("PAYMENT_FAILED","Payment failed","A customer payment attempt failed.",payment.getOrderId());
            }
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            throw new PaymentFlowException(HttpStatus.CONFLICT, "PAYMENT_ORDER_COMPLETED", "This payment order has already been completed.");
        }
        return new PaymentResultResponse(payment.getStatus().name(), "The payment was not completed.", null);
    }

    private Payment ownedPaymentForUpdate(User user, String orderId) {
        Payment payment = payments.findByRazorpayOrderIdForUpdate(orderId)
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (!payment.getUserId().equals(user.getId())) {
            throw new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found.");
        }
        return payment;
    }

    private Payment ownedPayment(User user, String orderId) {
        Payment payment = payments.findByRazorpayOrderId(orderId)
                .orElseThrow(() -> new PaymentFlowException(HttpStatus.NOT_FOUND, "PAYMENT_ORDER_NOT_FOUND", "Payment order not found."));
        if (!payment.getUserId().equals(user.getId())) {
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
}
