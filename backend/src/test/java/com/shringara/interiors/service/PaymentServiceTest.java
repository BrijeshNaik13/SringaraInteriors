package com.shringara.interiors.service;

import com.shringara.interiors.config.RazorpayProperties;
import com.shringara.interiors.dto.CartLineRequest;
import com.shringara.interiors.dto.CreatePaymentOrderRequest;
import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.UserRepository;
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
        when(paymentVerification.recordCapturedPayment(any(), any(), any()))
                .thenReturn(new PaymentResultResponse("SUCCESS", "ok", "pay_test123"));
        when(paymentVerification.completeOrder(any(), any()))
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
        verify(payments).save(argThat(payment -> payment.getUserId().equals(42L)
                && payment.getAmount().equals(new BigDecimal("5000.00"))
                && payment.getStatus() == PaymentStatus.CREATED));
        verify(gateway).createTestOrder(eq(500000L), eq("INR"), anyString());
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
        verify(paymentVerification, times(2)).recordCapturedPayment(eq(user), eq(request), any());
        verify(paymentVerification, times(2)).completeOrder(eq(user), eq(request));
    }

    @Test
    void paymentAttemptAuthorizationCompletesVerificationWithoutLoginJwt() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured"));

        var result = service.verify(null, request("attempt-42"));

        assertEquals("SUCCESS", result.status());
        verify(paymentVerification).recordCapturedPayment(eq(user), any(), any());
        verify(paymentVerification).completeOrder(eq(user), any());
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
    void doesNotMarkAuthorizedButUncapturedPaymentSuccessful() throws Exception {
        when(payments.findByRazorpayOrderId("order_test123"))
                .thenReturn(Optional.of(new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]")));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "authorized"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.verify(user,
                request("attempt-42")));

        assertEquals("PAYMENT_NOT_CAPTURED", ((com.shringara.interiors.exception.PaymentFlowException) error).getCode());
        verify(payments, never()).save(any());
    }

    @Test
    void rejectsProviderAmountMismatch() throws Exception {
        Payment payment = new Payment(42L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        when(payments.findByRazorpayOrderId("order_test123")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature("order_test123", "pay_test123", "a".repeat(64))).thenReturn(true);
        when(gateway.fetchPayment("pay_test123")).thenReturn(new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 9900L, "INR", "captured"));
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        when(paymentVerification.recordCapturedPayment(eq(user), any(), any())).thenThrow(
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
