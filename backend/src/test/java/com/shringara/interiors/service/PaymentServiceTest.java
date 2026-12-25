package com.shringara.interiors.service;

import com.shringara.interiors.config.RazorpayProperties;
import com.shringara.interiors.dto.CartLineRequest;
import com.shringara.interiors.dto.CreatePaymentOrderRequest;
import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.PaymentRecoveryRequest;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.UserRepository;
import com.razorpay.RazorpayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {
    private RazorpayProperties properties;
    private RazorpayGateway gateway;
    private ProductRepository products;
    private PaymentRepository payments;
    private UserRepository users;
    private PaymentVerificationService paymentVerification;
    private JwtService jwtService;
    private PaymentService service;
    private User user;

    @BeforeEach
    void setUp() {
        properties = new RazorpayProperties();
        properties.setKeyId("rzp_test_public");
        properties.setKeySecret(java.util.UUID.randomUUID().toString());
        gateway = mock(RazorpayGateway.class);
        products = mock(ProductRepository.class);
        payments = mock(PaymentRepository.class);
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        users = mock(UserRepository.class);
        paymentVerification = mock(PaymentVerificationService.class);
        jwtService = mock(JwtService.class);
        user = mock(User.class);
        when(user.getId()).thenReturn(42L);
        when(user.getAccountStatus()).thenReturn(com.shringara.interiors.entity.AccountStatus.ACTIVE);
        when(users.findById(42L)).thenReturn(Optional.of(user));
        when(jwtService.issuePaymentAttempt(eq(42L), anyString(), anyLong()))
                .thenReturn(new JwtService.IssuedToken("attempt-42", java.time.Instant.now().plusSeconds(86400)));
        when(jwtService.paymentAttemptSubjectId(anyString(), anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            if ("attempt-42".equals(token)) return 42L;
            if ("attempt-9".equals(token)) return 9L;
            throw new IllegalArgumentException("invalid token");
        });
        when(paymentVerification.recordCapturedPayment(any(), any(String.class), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "ok", "pay_test123"));
        when(paymentVerification.completeOrder(any(User.class), anyString(), anyString(),
                any(com.shringara.interiors.dto.PaymentDeliveryRequest.class)))
                .thenReturn(new PaymentResultResponse("SUCCESS", "ok", "pay_test123"));
        service = new PaymentService(properties, gateway, products, payments, paymentVerification, new ObjectMapper(), null, null, jwtService, users);
    }

    @Test
    void createsTestOrderFromDatabasePriceAndServerDeliveryRule() throws Exception {
        Product product = product(new BigDecimal("4650.00"), 4);
        when(products.findByIdAndStatusAndCategoryActiveTrue(7L, ProductStatus.ACTIVE)).thenReturn(Optional.of(product));
        when(gateway.createTestOrder(eq(500000L), eq("INR"), anyString())).thenReturn("order_test123");

        var response = service.createOrder(user, new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 1))));

        assertEquals("rzp_test_public", response.keyId());
        assertEquals("order_test123", response.razorpayOrderId());
        assertEquals(500000L, response.amount());
        assertEquals(465000L, response.subtotal());
        assertEquals(35000L, response.delivery());
        assertEquals("attempt-42", response.verificationToken());
        verify(payments).saveAndFlush(argThat(payment -> payment.getUserId().equals(42L)
                && payment.getAmount().equals(new BigDecimal("5000.00"))));
        verify(payments, times(2)).save(argThat(payment -> payment.getUserId().equals(42L)
                && payment.getAmount().equals(new BigDecimal("5000.00"))
                && payment.getStatus() == PaymentStatus.PENDING));
        verify(gateway).createTestOrder(eq(500000L), eq("INR"), anyString());
    }

    @Test
    void repeatedCreateOrderWithSameIdempotencyKeyReusesProviderOrder() throws Exception {
        Product product = product(new BigDecimal("100.00"), 4);
        when(products.findByIdAndStatusAndCategoryActiveTrue(7L, ProductStatus.ACTIVE)).thenReturn(Optional.of(product));
        java.util.concurrent.atomic.AtomicReference<Payment> stored = new java.util.concurrent.atomic.AtomicReference<>();
        when(payments.findByIdempotencyKey("checkout-key-123"))
                .thenAnswer(invocation -> Optional.ofNullable(stored.get()));
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0); stored.set(created); return created;
        });
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment saved = invocation.getArgument(0); stored.set(saved); return saved;
        });
        when(gateway.createTestOrder(eq(45000L), eq("INR"), anyString())).thenReturn("order_test123");
        when(gateway.fetchOrder("order_test123")).thenAnswer(invocation -> new RazorpayGateway.ProviderOrder(
                "order_test123", stored.get().getProviderReference(), "created", "INR", 45000L, 0, 0L, 45000L));
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(List.of());

        var request = new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 1)), null, "checkout-key-123");
        var first = service.createOrder(user, request);
        var second = service.createOrder(user, request);

        assertEquals("order_test123", first.razorpayOrderId());
        assertEquals(first.razorpayOrderId(), second.razorpayOrderId());
        verify(gateway, times(1)).createTestOrder(eq(45000L), eq("INR"), anyString());
        verify(payments, times(1)).saveAndFlush(any(Payment.class));
    }

    @Test
    void concurrentSameKeyRequestsCreateAtMostOneProviderOrder() throws Exception {
        Product product = product(new BigDecimal("100.00"), 4);
        when(product.getId()).thenReturn(7L);
        when(product.getName()).thenReturn("Lamp");
        when(product.getSku()).thenReturn("LAMP-7");
        when(products.findByIdAndStatusAndCategoryActiveTrue(7L, ProductStatus.ACTIVE)).thenReturn(Optional.of(product));
        java.util.concurrent.atomic.AtomicReference<Payment> stored = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger lookupCount = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.CyclicBarrier firstLookups = new java.util.concurrent.CyclicBarrier(2);
        when(payments.findByIdempotencyKey("concurrent-key-123")).thenAnswer(invocation -> {
            if (lookupCount.incrementAndGet() <= 2) firstLookups.await(5, java.util.concurrent.TimeUnit.SECONDS);
            return Optional.ofNullable(stored.get());
        });
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment candidate = invocation.getArgument(0);
            if (!stored.compareAndSet(null, candidate)) throw new org.springframework.dao.DataIntegrityViolationException("simulated unique idempotency constraint");
            return candidate;
        });
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gateway.createTestOrder(eq(45000L), eq("INR"), anyString())).thenAnswer(invocation -> {
            Thread.sleep(150);
            return "order_concurrent123";
        });
        when(gateway.findOrderByReceipt(anyString())).thenReturn(null);
        var request = new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 1)), null, "concurrent-key-123");
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> service.createOrder(user, request));
            var second = executor.submit(() -> service.createOrder(user, request));
            for (var future : List.of(first, second)) {
                try { future.get(5, java.util.concurrent.TimeUnit.SECONDS); }
                catch (java.util.concurrent.ExecutionException ignored) { /* The losing request may safely remain pending. */ }
            }
        } finally { executor.shutdownNow(); }
        verify(gateway, times(1)).createTestOrder(eq(45000L), eq("INR"), anyString());
        assertNotNull(stored.get());
    }

    @Test
    void rejectsEmptyCartWithoutCallingRazorpay() {
        assertThrows(ResponseStatusException.class,
                () -> service.createOrder(user, new CreatePaymentOrderRequest(List.of())));
        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsInsufficientStockWithoutCallingRazorpay() {
        Product product = product(new BigDecimal("900.00"), 1);
        when(products.findByIdAndStatusAndCategoryActiveTrue(7L, ProductStatus.ACTIVE)).thenReturn(Optional.of(product));
        assertThrows(ResponseStatusException.class,
                () -> service.createOrder(user, new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 2)))));
        verifyNoInteractions(gateway);
    }

    @Test
    void doesNotStartWhenTestCredentialsAreUnavailable() {
        properties.setKeyId("");
        assertThrows(ResponseStatusException.class,
                () -> service.createOrder(user, new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 1)))));
        verifyNoInteractions(gateway, products);
    }

    @Test
    void invalidSignatureNeverMarksPaymentSuccessful() {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(false);

        assertThrows(ResponseStatusException.class, () -> service.verify(user,
                request("attempt-42")));
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(payment);
    }

    @Test
    void validSignatureIsIdempotentForRepeatedVerification() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        when(payments.existsByRazorpayPaymentId("pay_test123")).thenReturn(false);
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured"));

        var request = request("attempt-42");
        assertEquals("SUCCESS", service.verify(user, request).status());
        when(payments.existsByRazorpayPaymentId("pay_test123")).thenReturn(true);
        assertEquals("SUCCESS", service.verify(user, request).status());
        verify(paymentVerification, times(2)).recordCapturedPayment(eq(user), eq(request.razorpayOrderId()),
                any(RazorpayGateway.ProviderPayment.class));
        verify(paymentVerification, times(2)).completeOrder(eq(user), eq(request.razorpayOrderId()),
                eq(request.razorpayPaymentId()), eq(request.delivery()));
    }

    @Test
    void paymentAttemptAuthorizationCompletesVerificationWithoutLoginJwt() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured"));

        var request = request("attempt-42");
        var result = service.verify(null, request);

        assertEquals("SUCCESS", result.status());
        verify(paymentVerification).recordCapturedPayment(eq(user), any(String.class), any());
        verify(paymentVerification).completeOrder(eq(user), eq(request.razorpayOrderId()),
                eq(request.razorpayPaymentId()), eq(request.delivery()));
    }

    @Test
    void invalidAttemptAuthorizationIsRejectedBeforeProviderCalls() {
        assertThrows(ResponseStatusException.class, () -> service.verify(null, request("invalid")));
        verifyNoInteractions(gateway);
    }

    @Test
    void anotherUsersPaymentOrderIsNotAccessible() throws Exception {
        User otherUser = mock(User.class);
        when(otherUser.getId()).thenReturn(9L);
        when(users.findById(9L)).thenReturn(Optional.of(otherUser));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> service.verify(otherUser,
                request("attempt-42")));
        verify(gateway, never()).verifyPaymentSignature(anyString(), anyString(), anyString());
        verify(gateway, never()).fetchPayment(anyString());
    }

    @Test
    void returnsAuthorizedStateWithoutMarkingPaymentSuccessful() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123"))
                .thenReturn(Optional.of(new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "authorized"));
        when(paymentVerification.recordAuthorizedPayment(eq(user), eq("order_test123"), any()))
                .thenReturn(new PaymentResultResponse("AUTHORIZED", "Not captured", "pay_test123"));

        PaymentResultResponse result = service.verify(user, request("attempt-42"));

        assertEquals("AUTHORIZED", result.status());
        verify(payments, never()).save(any());
    }

    @Test
    void failedProviderPaymentIsNotReportedAsPending() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123"))
                .thenReturn(Optional.of(new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment(
                "pay_test123", "order_test123", 10000L, "INR", "failed", "payment_failed", "BAD_REQUEST_ERROR", 0));
        when(paymentVerification.recordUncapturedStatus(eq(user), eq("order_test123"), eq(PaymentStatus.FAILED), any()))
                .thenReturn(new PaymentResultResponse("FAILED", "Provider confirmed failure", "pay_test123"));

        PaymentResultResponse result = service.verify(user, request("attempt-42"));

        assertEquals("FAILED", result.status());
        verify(paymentVerification).recordUncapturedStatus(eq(user), eq("order_test123"), eq(PaymentStatus.FAILED), any());
    }

    @Test
    void paymentCancelledReasonReturnsCancelledState() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123"))
                .thenReturn(Optional.of(new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment(
                "pay_test123", "order_test123", 10000L, "INR", "failed", "payment_cancelled", "BAD_REQUEST_ERROR", 0));
        when(paymentVerification.recordUncapturedStatus(eq(user), eq("order_test123"), eq(PaymentStatus.CANCELLED), any()))
                .thenReturn(new PaymentResultResponse("CANCELLED", "Provider confirmed cancellation", "pay_test123"));

        PaymentResultResponse result = service.verify(user, request("attempt-42"));

        assertEquals("CANCELLED", result.status());
    }

    @Test
    void providerLookupFailureRemainsUnresolved() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123"))
                .thenReturn(Optional.of(new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenThrow(new com.razorpay.RazorpayException("provider unavailable"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.verify(user, request("attempt-42")));

        assertEquals("PAYMENT_STATUS_UNAVAILABLE", ((com.shringara.interiors.exception.PaymentFlowException) error).getCode());
    }

    @Test
    void capturedPaymentCanBeRecoveredAndOrderFinalizationRetried() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", null, "paid", "INR", 10000L, 1, 10000L, 0L));
        var capture = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured");
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(List.of(capture));
        when(paymentVerification.recordCapturedPayment(user, "order_test123", capture))
                .thenReturn(new PaymentResultResponse("SUCCESS", "captured", "pay_test123"));
        when(paymentVerification.completeOrder(eq(user), eq("order_test123"), eq("pay_test123"), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "order placed", "pay_test123", null));

        var result = service.recover(user, new PaymentRecoveryRequest("order_test123", request("attempt-42").delivery()));

        assertEquals("SUCCESS", result.status());
        verify(paymentVerification).recordCapturedPayment(user, "order_test123", capture);
        verify(paymentVerification).completeOrder(eq(user), eq("order_test123"), eq("pay_test123"), any());
    }

    @Test
    void stockConflictAfterCaptureRequiresRecoveryAndNeverStartsAnotherPayment() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(
                new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", null, "paid", "INR", 10000L, 1, 10000L, 0L));
        var capture = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured");
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(List.of(capture));
        when(paymentVerification.recordCapturedPayment(user, "order_test123", capture))
                .thenReturn(new PaymentResultResponse("SUCCESS", "captured", "pay_test123"));
        when(paymentVerification.completeOrder(eq(user), eq("order_test123"), eq("pay_test123"), any()))
                .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Insufficient stock for Lamp."));

        var result = service.recover(user, new PaymentRecoveryRequest("order_test123", request("attempt-42").delivery()));

        assertEquals("RECOVERY_REQUIRED", result.status());
        assertTrue(result.message().contains("Do not pay again"));
        verify(gateway, never()).createTestOrder(anyLong(), anyString(), anyString());
    }

    @Test
    void recoveryDoesNotExposeAnotherCustomersPayment() {
        assertThrows(ResponseStatusException.class, () -> service.recover(null,
                new PaymentRecoveryRequest("order_test123", request("attempt-42").delivery())));
        verifyNoInteractions(gateway);
    }

    @Test
    void recoveryAttemptLookupIsScopedToTheAuthenticatedCustomer() {
        when(payments.findByIdAndUserId(81L, 42L)).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> service.recover(user,
                new PaymentRecoveryRequest(null, 81L, request("attempt-42").delivery())));

        verify(payments).findByIdAndUserId(81L, 42L);
        verifyNoInteractions(gateway);
    }

    @Test
    void recoverableAttemptListingIsScopedToTheAuthenticatedCustomer() {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findRecoverableAttempts(eq(42L), anyCollection(), any())).thenReturn(List.of(payment));

        var result = service.recoverableAttempts(user);

        assertEquals(1, result.size());
        assertEquals("order_test123", result.getFirst().razorpayOrderId());
        assertEquals("CREATED", result.getFirst().status());
        verify(payments).findRecoverableAttempts(eq(42L), argThat((java.util.Collection<PaymentStatus> statuses) ->
                statuses.contains(PaymentStatus.FAILED) && statuses.contains(PaymentStatus.CANCELLED)), any());
        verifyNoInteractions(gateway);
    }

    @Test
    void fullyRefundedPaymentIsNotReportedAsPendingOrCompleted() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(
                new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment(
                "pay_test123", "order_test123", 10000L, "INR", "refunded", null, null, 10000L));
        when(paymentVerification.recordRefundStatus(eq(user), eq("order_test123"), any()))
                .thenReturn(new PaymentResultResponse("REFUNDED", "Manual review required.", "pay_test123"));

        var result = service.verify(user, request("attempt-42"));

        assertEquals("REFUNDED", result.status());
        verify(paymentVerification).recordRefundStatus(eq(user), eq("order_test123"), any());
        verify(paymentVerification, never()).recordCapturedPayment(any(), any(String.class), any());
        verify(paymentVerification, never()).completeOrder(any(User.class), anyString(), anyString(), any());
    }

    @Test
    void partialRefundRequiresManualReviewInsteadOfOrderCompletion() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(
                new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment(
                "pay_test123", "order_test123", 10000L, "INR", "captured", null, null, 2500L));
        when(paymentVerification.recordRefundStatus(eq(user), eq("order_test123"), any()))
                .thenReturn(new PaymentResultResponse("PARTIALLY_REFUNDED", "Manual review required.", "pay_test123"));

        var result = service.verify(user, request("attempt-42"));

        assertEquals("PARTIALLY_REFUNDED", result.status());
        verify(paymentVerification).recordRefundStatus(eq(user), eq("order_test123"), any());
        verify(paymentVerification, never()).recordCapturedPayment(any(), any(String.class), any());
        verify(paymentVerification, never()).completeOrder(any(User.class), anyString(), anyString(), any());
    }

    @Test
    void refundedPaymentDiscoveredDuringRecoveryIsNotReportedAsPending() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(
                new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", null, "paid", "INR", 10000L, 1, 10000L, 0L));
        var refunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "refunded", null, null, 10000L);
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(List.of(refunded));
        when(paymentVerification.recordRefundStatus(eq(user), eq("order_test123"), eq(refunded)))
                .thenReturn(new PaymentResultResponse("REFUNDED", "Manual review required.", "pay_test123"));

        var result = service.recover(user, new PaymentRecoveryRequest("order_test123", request("attempt-42").delivery()));

        assertEquals("REFUNDED", result.status());
        verify(paymentVerification).recordRefundStatus(eq(user), eq("order_test123"), eq(refunded));
        verify(paymentVerification, never()).completeOrder(any(User.class), anyString(), anyString(), any());
    }

    @Test
    void failedAttemptCanBeRediscoveredAndRecoveredAfterLateCapture() throws Exception {
        assertSessionlessLateCaptureRecovery(PaymentStatus.FAILED);
    }

    @Test
    void cancelledAttemptCanBeRediscoveredAndRecoveredAfterLateCapture() throws Exception {
        assertSessionlessLateCaptureRecovery(PaymentStatus.CANCELLED);
    }

    private void assertSessionlessLateCaptureRecovery(PaymentStatus priorStatus) throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        if (priorStatus == PaymentStatus.FAILED) payment.markFailed();
        else payment.markCancelled();
        when(payments.findByIdAndUserId(91L, 42L)).thenReturn(Optional.of(payment));
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", null, "paid", "INR", 10000L, 2, 10000L, 0L));
        var captured = new RazorpayGateway.ProviderPayment("pay_late123", "order_test123", 10000L, "INR", "captured");
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(List.of(captured));
        when(paymentVerification.recordCapturedPayment(eq(user), eq("order_test123"), eq(captured)))
                .thenReturn(new PaymentResultResponse("SUCCESS", "captured", "pay_late123"));
        when(paymentVerification.completeOrder(eq(user), eq("order_test123"), eq("pay_late123"), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "Order placed.", "pay_late123", null));

        var result = service.recover(user, new PaymentRecoveryRequest(null, 91L, request("attempt-42").delivery()));

        assertEquals("SUCCESS", result.status());
        verify(payments).findByIdAndUserId(91L, 42L);
        verify(paymentVerification).recordCapturedPayment(eq(user), eq("order_test123"), eq(captured));
        verify(paymentVerification).completeOrder(eq(user), eq("order_test123"), eq("pay_late123"), any());
        verify(gateway, never()).createTestOrder(anyLong(), anyString(), anyString());
    }

    @Test
    void interruptedProviderCreationRemainsPendingWhenReceiptLookupIsEmpty() throws Exception {
        String receipt = receiptForTest("sessionless-key-123");
        Payment attempt = new Payment(42L, new BigDecimal("100.00"), "INR", "[]", BigDecimal.ZERO,
                null, "sessionless-key-123", receipt);
        when(payments.findByIdAndUserId(81L, 42L)).thenReturn(Optional.of(attempt));
        when(gateway.findOrderByReceipt(receipt)).thenReturn(null);

        var result = service.recover(user, new PaymentRecoveryRequest(null, 81L, request("attempt-42").delivery()));

        assertEquals("PENDING", result.status());
        verify(gateway, never()).createTestOrder(anyLong(), anyString(), anyString());
    }

    @Test
    void interruptedProviderCreationAttachesFoundOrderWithoutCreatingAnother() throws Exception {
        String receipt = receiptForTest("sessionless-key-123");
        Payment attempt = new Payment(42L, new BigDecimal("100.00"), "INR", "[]", BigDecimal.ZERO,
                null, "sessionless-key-123", receipt);
        when(payments.findByIdAndUserId(81L, 42L)).thenReturn(Optional.of(attempt));
        when(gateway.findOrderByReceipt(receipt)).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_recovered123", receipt, "created", "INR", 10000L, 0, 0L, 10000L));
        when(payments.findByRazorpayOrderId("order_recovered123")).thenReturn(Optional.of(attempt));
        when(gateway.fetchOrder("order_recovered123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_recovered123", receipt, "created", "INR", 10000L, 0, 0L, 10000L));
        when(gateway.fetchPaymentsForOrder("order_recovered123")).thenReturn(List.of());
        when(paymentVerification.recordUncapturedStatus(eq(user), eq("order_recovered123"), eq(PaymentStatus.PENDING), isNull()))
                .thenReturn(new PaymentResultResponse("PENDING", "still checking", null));

        var result = service.recover(user, new PaymentRecoveryRequest(null, 81L, request("attempt-42").delivery()));

        assertEquals("PENDING", result.status());
        assertEquals("order_recovered123", attempt.getRazorpayOrderId());
        verify(payments).save(attempt);
        verify(gateway, never()).createTestOrder(anyLong(), anyString(), anyString());
    }

    @Test
    void recoveryKeepsMixedFailedAndUnresolvedAttemptsPending() throws RazorpayException {
        assertRecoveryStatuses(List.of("failed", "created"), "PENDING");
        assertRecoveryStatuses(List.of("cancelled", "pending"), "PENDING");
        assertRecoveryStatuses(List.of("failed", "unknown"), "PENDING");
    }

    @Test
    void recoveryAggregatesOnlyFullyTerminalAttempts() throws RazorpayException {
        assertRecoveryStatuses(List.of("failed", "failed"), "FAILED");
        assertRecoveryStatuses(List.of("cancelled", "failed"), "FAILED");
        assertRecoveryStatuses(List.of("failed", "captured"), "SUCCESS");
    }

    @Test
    void existingAttemptRetryKeepsMixedFailedAndUnresolvedAttemptsPending() throws RazorpayException {
        assertRetryStatuses(List.of("failed", "created"), "PAYMENT_ORDER_PENDING");
        assertRetryStatuses(List.of("cancelled", "pending"), "PAYMENT_ORDER_PENDING");
        assertRetryStatuses(List.of("failed", "unknown"), "PAYMENT_ORDER_PENDING");
    }

    @Test
    void existingAttemptRetryAggregatesTerminalAndCapturedAttempts() throws RazorpayException {
        assertRetryStatuses(List.of("failed", "failed"), "PAYMENT_ATTEMPT_FINALIZED");
        assertRetryStatuses(List.of("cancelled", "failed"), "PAYMENT_ATTEMPT_FINALIZED");
        assertRetryStatuses(List.of("failed", "captured"), "PAYMENT_ALREADY_CAPTURED");
    }

    private void assertRecoveryStatuses(List<String> statuses, String expected) throws RazorpayException {
        org.mockito.Mockito.reset(payments, gateway, paymentVerification);
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", null, "created", "INR", 10000L, statuses.size(), 0L, 10000L));
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(providerAttempts(statuses));
        when(paymentVerification.recordCapturedPayment(eq(user), eq("order_test123"), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "captured", "pay_test123"));
        when(paymentVerification.completeOrder(eq(user), eq("order_test123"), eq("pay_test1"), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "placed", "pay_test123"));
        when(paymentVerification.recordUncapturedStatus(eq(user), eq("order_test123"), any(PaymentStatus.class), any()))
                .thenAnswer(invocation -> new PaymentResultResponse(invocation.getArgument(2).toString(), "terminal", null));

        var result = service.recover(user, new PaymentRecoveryRequest("order_test123", request("attempt-42").delivery()));

        assertEquals(expected, result.status(), statuses.toString());
        if (statuses.contains("captured")) verify(paymentVerification).recordCapturedPayment(eq(user), eq("order_test123"), any());
        if (expected.equals("PENDING")) verify(paymentVerification).recordUncapturedStatus(eq(user), eq("order_test123"), eq(PaymentStatus.PENDING), isNull());
    }

    private void assertRetryStatuses(List<String> statuses, String expectedCode) throws RazorpayException {
        org.mockito.Mockito.reset(payments, gateway, paymentVerification, products);
        String key = "mixed-status-key-123";
        String receipt = receiptForTest(key);
        Product product = product(new BigDecimal("100.00"), 4);
        when(product.getId()).thenReturn(7L);
        when(product.getName()).thenReturn("Lamp");
        when(product.getSku()).thenReturn("LAMP-7");
        when(products.findByIdAndStatusAndCategoryActiveTrue(7L, ProductStatus.ACTIVE)).thenReturn(Optional.of(product));
        String snapshot;
        try {
            snapshot = new ObjectMapper().writeValueAsString(List.of(new com.shringara.interiors.dto.PurchasedItemSnapshot(
                    7L, "Lamp", "LAMP-7", new BigDecimal("100.00"), 1)));
        } catch (tools.jackson.core.JacksonException ex) { throw new AssertionError(ex); }
        Payment existing = new Payment(42L, new BigDecimal("450.00"), "INR", "order_test123", snapshot,
                BigDecimal.ZERO, null);
        when(payments.findByIdempotencyKey(key)).thenReturn(Optional.of(existing));
        when(gateway.fetchOrder("order_test123")).thenReturn(new RazorpayGateway.ProviderOrder(
                "order_test123", receipt, "created", "INR", 45000L, statuses.size(), 0L, 45000L));
        when(gateway.fetchPaymentsForOrder("order_test123")).thenReturn(providerAttempts(statuses));
        when(paymentVerification.recordCapturedPayment(eq(user), eq("order_test123"), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "captured", "pay_test123"));
        when(paymentVerification.recordUncapturedStatus(eq(user), eq("order_test123"), any(PaymentStatus.class), any()))
                .thenAnswer(invocation -> new PaymentResultResponse(invocation.getArgument(2).toString(), "terminal", null));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.createOrder(user,
                new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 1)), null, key)), statuses.toString());

        assertEquals(expectedCode, ((com.shringara.interiors.exception.PaymentFlowException) error).getCode());
        if (statuses.contains("captured")) verify(paymentVerification).recordCapturedPayment(eq(user), eq("order_test123"), any());
    }

    private List<RazorpayGateway.ProviderPayment> providerAttempts(List<String> statuses) {
        return java.util.stream.IntStream.range(0, statuses.size()).mapToObj(index -> {
            String status = statuses.get(index);
            String reason = "cancelled".equals(status) ? "payment_cancelled" : null;
            return new RazorpayGateway.ProviderPayment("pay_test" + index, "order_test123", 10000L,
                    "INR", status, reason, null, 0L);
        }).toList();
    }

    private String receiptForTest(String key) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "si_" + java.util.HexFormat.of().formatHex(digest).substring(0, 32);
        } catch (java.security.NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }

    @Test
    void rejectsProviderAmountMismatch() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 9900L, "INR", "captured"));
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        when(paymentVerification.recordCapturedPayment(eq(user), any(String.class), any())).thenThrow(
                new com.shringara.interiors.exception.PaymentFlowException(org.springframework.http.HttpStatus.BAD_REQUEST,
                        "PAYMENT_VERIFICATION_FAILED", "amount mismatch"));

        assertThrows(ResponseStatusException.class, () -> service.verify(user,
                request("attempt-42")));

        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(any());
        verify(paymentVerification, never()).completeOrder(any(), any());
    }

    @Test
    void rejectsInvalidQuantityWithoutCallingRazorpay() {
        assertThrows(ResponseStatusException.class, () -> service.createOrder(user,
                new CreatePaymentOrderRequest(List.of(new CartLineRequest(7L, 0)))));
        verifyNoInteractions(products, gateway);
    }

    private Product product(BigDecimal price, int stock) {
        Product product = mock(Product.class);
        when(product.getPrice()).thenReturn(price);
        when(product.getStock()).thenReturn(stock);
        return product;
    }

    private VerifyPaymentRequest request(String token) {
        return new VerifyPaymentRequest("order_test123", "pay_test123", "a".repeat(64), token,
                new PaymentDeliveryRequest("Test Customer", "9876543210", "1 Test Street", null,
                        "Mumbai", "Maharashtra", "400001", "IN"));
    }
}
