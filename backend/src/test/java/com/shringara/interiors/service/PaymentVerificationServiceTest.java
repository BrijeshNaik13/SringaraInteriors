package com.shringara.interiors.service;

import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.exception.PaymentFlowException;
import com.shringara.interiors.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentVerificationServiceTest {
    private PaymentRepository payments;
    private OrderService orders;
    private PaymentVerificationService service;
    private User customer;
    private Payment payment;
    private VerifyPaymentRequest request;
    private RazorpayGateway.ProviderPayment captured;

    @BeforeEach
    void setUp() {
        payments = mock(PaymentRepository.class);
        orders = mock(OrderService.class);
        customer = mock(User.class);
        when(customer.getId()).thenReturn(12L);
        payment = new Payment(12L, new BigDecimal("100.00"), "INR", "order_test123", "[]");
        request = new VerifyPaymentRequest("order_test123", "pay_test123", "a".repeat(64), "attempt", delivery());
        captured = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        when(payments.existsByRazorpayPaymentId("pay_test123")).thenReturn(false);
        service = new PaymentVerificationService(payments, null, null, orders);
    }

    @Test
    void capturedPaymentIsPersistedAndOrderCreated() {
        var result = service.recordCapturedPayment(customer, request, captured);
        var completion = service.completeOrder(customer, request);

        assertEquals("SUCCESS", result.status());
        assertEquals("SUCCESS", completion.status());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
        assertEquals("pay_test123", payment.getRazorpayPaymentId());
        verify(payments).save(payment);
        verify(orders).create(eq(customer), argThat(body -> body.razorpayOrderId().equals("order_test123")
                && body.recipientName().equals("Customer")));
    }

    @Test
    void duplicateVerificationDoesNotRepeatPaymentMutationAndReturnsOrderAgain() {
        payment.markSuccess("pay_test123");
        when(payments.existsByRazorpayPaymentId("pay_test123")).thenReturn(true);

        var first = service.recordCapturedPayment(customer, request, captured);
        var firstCompletion = service.completeOrder(customer, request);
        var second = service.recordCapturedPayment(customer, request, captured);
        var secondCompletion = service.completeOrder(customer, request);

        assertEquals("SUCCESS", first.status());
        assertEquals("SUCCESS", second.status());
        assertEquals("SUCCESS", firstCompletion.status());
        assertEquals("SUCCESS", secondCompletion.status());
        verify(payments, never()).save(any());
        verify(orders, times(2)).create(eq(customer), any());
    }

    @Test
    void amountMismatchNeverMarksPaymentOrCreatesOrder() {
        var wrongAmount = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 9900L, "INR", "captured");

        PaymentFlowException error = assertThrows(PaymentFlowException.class,
                () -> service.recordCapturedPayment(customer, request, wrongAmount));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(any());
        verifyNoInteractions(orders);
    }

    @Test
    void paymentOwnedByAnotherCustomerIsNotCompleted() {
        User other = mock(User.class);
        when(other.getId()).thenReturn(13L);

        assertThrows(PaymentFlowException.class, () -> service.recordCapturedPayment(other, request, captured));
        verify(payments, never()).save(any());
        verifyNoInteractions(orders);
    }

    @Test
    void orderCreationFailureKeepsVerifiedPaymentAvailableForRetry() {
        when(orders.create(eq(customer), any())).thenThrow(new IllegalStateException("temporary persistence failure"));

        service.recordCapturedPayment(customer, request, captured);
        assertThrows(IllegalStateException.class, () -> service.completeOrder(customer, request));
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        when(orders.create(eq(customer), any())).thenReturn(null);
        assertDoesNotThrow(() -> service.completeOrder(customer, request));
        verify(orders, times(2)).create(eq(customer), any());
    }

    private PaymentDeliveryRequest delivery() {
        return new PaymentDeliveryRequest("Customer", "9876543210", "1 Test Road", null,
                "Mumbai", "Maharashtra", "400001", "IN");
    }
}
