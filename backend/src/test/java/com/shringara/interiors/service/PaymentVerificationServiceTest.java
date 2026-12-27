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
import org.springframework.dao.DataAccessResourceFailureException;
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
        service = new PaymentVerificationService(payments, null, orders);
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
    void verifiedLateCaptureOverridesEarlierBrowserFailure() {
        payment.markFailed();

        var result = service.recordCapturedPayment(customer, request, captured);

        assertEquals("SUCCESS", result.status());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
        assertEquals("pay_test123", payment.getRazorpayPaymentId());
        verify(payments).save(payment);
    }

    @Test
    void verifiedLateCaptureOverridesEarlierBrowserCancellation() {
        payment.markCancelled();

        var result = service.recordCapturedPayment(customer, request, captured);

        assertEquals("SUCCESS", result.status());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
    }

    @Test
    void refundedPaymentCannotBeOverwrittenByStaleCapturedResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);

        var result = service.recordCapturedPayment(customer, request, captured);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
        verifyNoInteractions(orders);
    }

    @Test
    void refundedPaymentCannotBeOverwrittenByStaleAuthorizedResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);
        var authorized = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "authorized");

        var result = service.recordAuthorizedPayment(customer, "order_test123", authorized);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void refundedPaymentCannotBeOverwrittenByStaleFailedResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);
        var failed = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "failed", "payment_failed", "BAD_REQUEST_ERROR", 0L);

        var result = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.FAILED, failed);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void refundedPaymentCannotBeOverwrittenByStalePendingOrCancelledResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);

        var pending = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.PENDING, null);
        var cancelled = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.CANCELLED, null);

        assertEquals("REFUNDED", pending.status());
        assertEquals("REFUNDED", cancelled.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void partiallyRefundedPaymentCannotBeOverwrittenByStaleCapture() {
        payment.markRefundStatus("pay_test123", PaymentStatus.PARTIALLY_REFUNDED);

        var result = service.recordCapturedPayment(customer, request, captured);

        assertEquals("PARTIALLY_REFUNDED", result.status());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
        verifyNoInteractions(orders);
    }

    @Test
    void partiallyRefundedPaymentCannotBeOverwrittenByStaleAuthorizedOrFailedResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.PARTIALLY_REFUNDED);
        var authorized = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "authorized");
        var failed = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "failed", "payment_failed", "BAD_REQUEST_ERROR", 0L);

        var authorizedResult = service.recordAuthorizedPayment(customer, "order_test123", authorized);
        var failedResult = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.FAILED, failed);

        assertEquals("PARTIALLY_REFUNDED", authorizedResult.status());
        assertEquals("PARTIALLY_REFUNDED", failedResult.status());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void fullyRefundedPaymentCannotBeDowngradedByStalePartialRefundResponse() {
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);
        var partial = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "captured", null, null, 2500L);

        var result = service.recordRefundStatus(customer, "order_test123", partial);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void partiallyRefundedPaymentCanBeUpgradedToFullyRefunded() {
        payment.markRefundStatus("pay_test123", PaymentStatus.PARTIALLY_REFUNDED);
        var fullyRefunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "refunded", null, null, 10000L);

        var result = service.recordRefundStatus(customer, "order_test123", fullyRefunded);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(payments).save(payment);
    }

    @Test
    void capturedPaymentWithWrongProviderOrderIsRejected() {
        var wrongOrder = new RazorpayGateway.ProviderPayment("pay_test123", "order_other123", 10000L, "INR", "captured");

        PaymentFlowException error = assertThrows(PaymentFlowException.class,
                () -> service.recordCapturedPayment(customer, request, wrongOrder));

        assertEquals("PAYMENT_VERIFICATION_FAILED", error.getCode());
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void capturedPaymentWithWrongCurrencyIsRejected() {
        var wrongCurrency = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "USD", "captured");

        assertThrows(PaymentFlowException.class, () -> service.recordCapturedPayment(customer, request, wrongCurrency));
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(any());
    }

    @Test
    void refundedCaptureDoesNotCreateOrder() {
        var refunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L, "INR", "captured", null, null, 10000L);

        PaymentFlowException error = assertThrows(PaymentFlowException.class,
                () -> service.recordCapturedPayment(customer, request, refunded));

        assertEquals("PAYMENT_REFUNDED", error.getCode());
        verifyNoInteractions(orders);
    }

    @Test
    void partialRefundRequiresManualReviewAndDoesNotCreateOrder() {
        var partiallyRefunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "captured", null, null, 2500L);

        PaymentFlowException error = assertThrows(PaymentFlowException.class,
                () -> service.recordCapturedPayment(customer, request, partiallyRefunded));

        assertEquals("PAYMENT_PARTIALLY_REFUNDED", error.getCode());
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        verify(payments, never()).save(any());
        verifyNoInteractions(orders);
    }

    @Test
    void fullyRefundedProviderStatusIsPersistedAndCannotCreateOrder() {
        var refunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "refunded", null, null, 10000L);

        var result = service.recordRefundStatus(customer, "order_test123", refunded);

        assertEquals("REFUNDED", result.status());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        assertEquals("pay_test123", payment.getRazorpayPaymentId());
        verify(payments).save(payment);
        verifyNoInteractions(orders);
    }

    @Test
    void partiallyRefundedProviderPaymentIsPersistedForManualReview() {
        var refunded = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "captured", null, null, 2500L);

        var result = service.recordRefundStatus(customer, "order_test123", refunded);

        assertEquals("PARTIALLY_REFUNDED", result.status());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, payment.getStatus());
        assertEquals("pay_test123", payment.getRazorpayPaymentId());
        verify(payments).save(payment);
        verifyNoInteractions(orders);
    }

    @Test
    void zeroRefundCaptureIsAccepted() {
        var noRefund = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "captured", null, null, 0L);

        var result = service.recordCapturedPayment(customer, request, noRefund);

        assertEquals("SUCCESS", result.status());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
    }

    @Test
    void confirmedFailureIsStoredAsFailedNotPending() {
        var failed = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "failed", "payment_failed", "BAD_REQUEST_ERROR", 0L);

        var result = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.FAILED, failed);

        assertEquals("FAILED", result.status());
        assertEquals(PaymentStatus.FAILED, payment.getStatus());
    }

    @Test
    void confirmedCancellationIsStoredAsCancelledNotPending() {
        var cancelled = new RazorpayGateway.ProviderPayment("pay_test123", "order_test123", 10000L,
                "INR", "failed", "payment_cancelled", "BAD_REQUEST_ERROR", 0L);

        var result = service.recordUncapturedStatus(customer, "order_test123", PaymentStatus.CANCELLED, cancelled);

        assertEquals("CANCELLED", result.status());
        assertEquals(PaymentStatus.CANCELLED, payment.getStatus());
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

    @Test
    void paymentPersistenceFailureAfterProviderCaptureDoesNotProceedToOrderCreation() {
        when(payments.save(payment)).thenThrow(new DataAccessResourceFailureException("test database unavailable"));

        assertThrows(DataAccessResourceFailureException.class,
                () -> service.recordCapturedPayment(customer, request, captured));

        verify(payments).findByRazorpayOrderIdForUpdate("order_test123");
        verify(payments).save(payment);
        verifyNoInteractions(orders);
    }

    private PaymentDeliveryRequest delivery() {
        return new PaymentDeliveryRequest("Customer", "9876543210", "1 Test Road", null,
                "Mumbai", "Maharashtra", "400001", "IN");
    }
}
