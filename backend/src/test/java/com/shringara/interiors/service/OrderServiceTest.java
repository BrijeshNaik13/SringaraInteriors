package com.shringara.interiors.service;

import tools.jackson.databind.ObjectMapper;
import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.entity.Order;
import com.shringara.interiors.entity.OrderStatus;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.OrderRepository;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.ProductImageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock PaymentRepository payments;
    @Mock OrderRepository orders;
    @Mock ProductRepository products;
    @Mock ProductImageRepository productImages;
    @Mock CouponService coupons;
    @Mock User user;
    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(payments, orders, products, productImages, new ObjectMapper(), coupons, null);
        lenient().when(productImages.findByProductIdInOrderByPrimaryDescIdAsc(anyCollection())).thenReturn(List.of());
    }

    @Test
    void createsOrderUsingPriceCapturedWhenPaymentOrderWasCreated() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123",
                "[{\"productId\":5,\"productName\":\"Linen Lamp\",\"sku\":\"LAMP-5\",\"unitPrice\":\"2000.00\",\"quantity\":1}]");
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = mock(Product.class);
        when(product.getId()).thenReturn(5L);
        Category category = mock(Category.class);
        when(category.getName()).thenReturn("Lighting");
        when(product.getCategory()).thenReturn(category);
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));
        when(product.getStock()).thenReturn(4);
        when(orders.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(user, shippingRequest());

        assertEquals(new BigDecimal("2000.00"), result.subtotal());
        assertEquals(new BigDecimal("350.00"), result.deliveryAmount());
        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        verify(orders).saveAndFlush(order.capture());
        assertEquals("PLACED", order.getValue().getStatus().name());
        assertEquals("Test Customer", order.getValue().getRecipientName());
        assertEquals("1 Main Street", order.getValue().getAddressLine1());
        assertEquals("560001", order.getValue().getPostalCode());
        assertEquals(new BigDecimal("2000.00"), order.getValue().getItems().getFirst().getPricePerUnit());
        assertEquals(1, order.getValue().getItems().getFirst().getQuantity());
        verify(payments).save(payment);
        verify(product).changeStock(3);
    }

    @Test
    void orderDeductsTheFullPurchasedQuantityFromStock() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("4350.00"), "INR", "order_test123",
                "[{\"productId\":5,\"productName\":\"Linen Lamp\",\"sku\":\"LAMP-5\",\"unitPrice\":\"2000.00\",\"quantity\":2}]");
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = mock(Product.class);
        when(product.getId()).thenReturn(5L);
        when(product.getStock()).thenReturn(10);
        Category category = mock(Category.class);
        when(category.getName()).thenReturn("Lighting");
        when(product.getCategory()).thenReturn(category);
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(user, shippingRequest());

        verify(product).changeStock(8);
    }

    @Test
    void insufficientStockDoesNotCreateOrderOrReduceInventory() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123",
                "[{\"productId\":5,\"productName\":\"Linen Lamp\",\"sku\":\"LAMP-5\",\"unitPrice\":\"2000.00\",\"quantity\":1}]");
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product=mock(Product.class);
        when(product.getStock()).thenReturn(0);
        when(product.getName()).thenReturn("Linen Lamp");
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));

        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.create(user,shippingRequest()));
        assertTrue(error.getReason().contains("Insufficient stock"));
        verify(orders,never()).saveAndFlush(any());
        verify(product,never()).changeStock(anyInt());
    }

    @Test
    void rejectsAnOrderQuantityLargerThanAvailableStock() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("6000.00"), "INR", "order_test123",
                "[{\"productId\":5,\"productName\":\"Linen Lamp\",\"sku\":\"LAMP-5\",\"unitPrice\":\"2000.00\",\"quantity\":3}]");
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = mock(Product.class);
        when(product.getStock()).thenReturn(2);
        when(product.getName()).thenReturn("Linen Lamp");
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.create(user, shippingRequest()));

        assertTrue(error.getReason().contains("Insufficient stock"));
        verify(product, never()).changeStock(anyInt());
        verifyNoInteractions(coupons);
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void orderCreationRunsInsideATransaction() throws Exception {
        assertNotNull(OrderService.class.getMethod("create", com.shringara.interiors.entity.User.class,
                CreateOrderRequest.class).getAnnotation(Transactional.class));
    }

    @Test
    void rejectsPaymentThatWasNotVerified() {
        when(user.getId()).thenReturn(7L);
        when(payments.findByRazorpayOrderIdForUpdate("order_test123"))
                .thenReturn(Optional.of(new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123", "[]")));

        assertThrows(ResponseStatusException.class, () -> service.create(user, shippingRequest()));
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void rejectsOrderFinalizationForFullyRefundedPayment() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123", "[]");
        payment.markRefundStatus("pay_test123", PaymentStatus.REFUNDED);
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(user, shippingRequest()));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(orders, never()).saveAndFlush(any());
        verifyNoInteractions(products);
    }

    @Test
    void rejectsOrderFinalizationForPartiallyRefundedPayment() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123", "[]");
        payment.markRefundStatus("pay_test123", PaymentStatus.PARTIALLY_REFUNDED);
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(user, shippingRequest()));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, payment.getStatus());
        verify(orders, never()).saveAndFlush(any());
        verifyNoInteractions(products);
    }

    @Test
    void doesNotAllowUsingAnotherUsersPayment() {
        when(user.getId()).thenReturn(8L);
        when(payments.findByRazorpayOrderIdForUpdate("order_test123"))
                .thenReturn(Optional.of(new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123", "[]")));

        assertThrows(ResponseStatusException.class, () -> service.create(user, shippingRequest()));
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void retryForAlreadyLinkedPaymentReturnsTheExistingOrder() {
        when(user.getId()).thenReturn(7L);
        Payment payment = new Payment(7L, new BigDecimal("2350.00"), "INR", "order_test123", "[]");
        payment.markSuccess("pay_test123");
        payment.linkOrder(99L);
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Order existing = mock(Order.class);
        when(existing.getId()).thenReturn(99L);
        when(existing.getStatus()).thenReturn(OrderStatus.PLACED);
        when(existing.getItems()).thenReturn(List.of());
        when(existing.getTotalAmount()).thenReturn(new BigDecimal("2350.00"));
        when(existing.getDeliveryAmount()).thenReturn(new BigDecimal("350.00"));
        when(existing.getCurrency()).thenReturn("INR");
        when(existing.getCreatedAt()).thenReturn(Instant.parse("2026-11-28T00:00:00Z"));
        when(orders.findByIdAndUserId(99L, 7L)).thenReturn(Optional.of(existing));

        var result = service.create(user, shippingRequest());

        assertEquals(99L, result.orderId());
        assertEquals("SUCCESS", result.paymentStatus());
        verify(orders, never()).saveAndFlush(any());
        verify(payments, never()).save(any());
        verifyNoInteractions(coupons);
        verifyNoInteractions(products);
    }

    @Test
    void couponIsRedeemedAndAttachedOnlyAsPartOfSuccessfulOrderFinalization() {
        when(user.getId()).thenReturn(7L);
        Payment payment = couponPayment();
        ReflectionTestUtils.setField(payment, "id", 101L);
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = orderProductForSuccess(4);
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 501L);
            return saved;
        });

        service.create(user, shippingRequest());

        InOrder finalization = inOrder(orders, payments, coupons);
        finalization.verify(orders).saveAndFlush(any(Order.class));
        finalization.verify(payments).save(payment);
        finalization.verify(coupons).attachOrder(101L, 501L);
    }

    @Test
    void failedFinalizationLeavesCouponReservationAvailableForRecovery() {
        when(user.getId()).thenReturn(7L);
        Payment payment = couponPayment();
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = orderProduct(0);
        when(product.getName()).thenReturn("Linen Lamp");
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));

        assertThrows(ResponseStatusException.class, () -> service.create(user, shippingRequest()));

        verifyNoInteractions(coupons);
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void retryAfterStockFailureFinalizesCouponExactlyOnce() {
        when(user.getId()).thenReturn(7L);
        Payment payment = couponPayment();
        ReflectionTestUtils.setField(payment, "id", 101L);
        payment.markSuccess("pay_test123");
        when(payments.findByRazorpayOrderIdForUpdate("order_test123")).thenReturn(Optional.of(payment));
        Product product = mock(Product.class);
        when(product.getStock()).thenReturn(0, 4);
        when(product.getName()).thenReturn("Linen Lamp");
        when(product.getId()).thenReturn(5L);
        Category category = mock(Category.class);
        when(category.getName()).thenReturn("Lighting");
        when(product.getCategory()).thenReturn(category);
        when(products.findByIdForUpdate(5L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 501L);
            return saved;
        });

        assertThrows(ResponseStatusException.class, () -> service.create(user, shippingRequest()));
        verifyNoInteractions(coupons);

        service.create(user, shippingRequest());

        verify(coupons, times(1)).attachOrder(101L, 501L);
        verify(orders, times(1)).saveAndFlush(any(Order.class));
    }

    private Payment couponPayment() {
        return new Payment(7L, new BigDecimal("1850.00"), "INR", "order_test123",
                "[{\"productId\":5,\"productName\":\"Linen Lamp\",\"sku\":\"LAMP-5\",\"unitPrice\":\"2000.00\",\"quantity\":1}]",
                new BigDecimal("500.00"), "SAVE500");
    }

    private Product orderProduct(int stock) {
        Product product = mock(Product.class);
        when(product.getStock()).thenReturn(stock);
        return product;
    }

    private Product orderProductForSuccess(int stock) {
        Product product = orderProduct(stock);
        when(product.getId()).thenReturn(5L);
        Category category = mock(Category.class);
        when(category.getName()).thenReturn("Lighting");
        when(product.getCategory()).thenReturn(category);
        return product;
    }

    @Test
    void hidesOrdersOwnedByAnotherCustomer() {
        when(user.getId()).thenReturn(8L);
        when(orders.findByIdAndUserId(99L, 8L)).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> service.getMyOrder(user, 99L));
        verify(orders).findByIdAndUserId(99L, 8L);
    }

    private CreateOrderRequest shippingRequest() {
        return new CreateOrderRequest("order_test123", "Test Customer", "9876543210", "1 Main Street",
                null, "Bengaluru", null, "560001", "IN");
    }
}
