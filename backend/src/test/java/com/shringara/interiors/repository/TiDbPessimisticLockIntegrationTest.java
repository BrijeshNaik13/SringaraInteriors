package com.shringara.interiors.repository;

import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Coupon;
import com.shringara.interiors.entity.CouponRedemption;
import com.shringara.interiors.entity.CouponRedemptionStatus;
import com.shringara.interiors.entity.DiscountType;
import com.shringara.interiors.entity.Order;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.OrderService;
import com.shringara.interiors.service.PaymentVerificationService;
import com.shringara.interiors.service.RazorpayGateway;
import com.shringara.interiors.test.StagingTiDbCondition;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import com.shringara.interiors.service.CouponService;
import com.shringara.interiors.repository.CouponRedemptionRepository;
import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.repository.StoreSettingsRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in integration checks for an explicitly configured, isolated staging TiDB database.
 * This test never falls back to DB_URL or credentials from backend/.env.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.show-sql=false",
        "app.jwt.secret=integration-test-only-signing-secret-at-least-32-bytes",
        "app.razorpay.key-id=rzp_test_integration_only",
        "app.razorpay.key-secret=integration-test-only-provider-secret"
})
@ActiveProfiles("mysql")
@ExtendWith(StagingTiDbCondition.class)
@Import(TiDbPessimisticLockIntegrationTest.FaultInjectionConfig.class)
class TiDbPessimisticLockIntegrationTest {
    @org.springframework.beans.factory.annotation.Autowired PaymentRepository payments;
    @org.springframework.beans.factory.annotation.Autowired ProductRepository products;
    @org.springframework.beans.factory.annotation.Autowired OrderRepository orders;
    @org.springframework.beans.factory.annotation.Autowired CouponRepository coupons;
    @org.springframework.beans.factory.annotation.Autowired UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired CategoryRepository categories;
    @org.springframework.beans.factory.annotation.Autowired ProductImageRepository productImages;
    @org.springframework.beans.factory.annotation.Autowired PlatformTransactionManager transactionManager;
    @org.springframework.beans.factory.annotation.Autowired OrderService orderService;
    @org.springframework.beans.factory.annotation.Autowired PaymentVerificationService verification;
    @org.springframework.beans.factory.annotation.Autowired CouponRedemptionRepository redemptions;
    @org.springframework.beans.factory.annotation.Autowired StoreSettingsRepository storeSettings;
    @org.springframework.beans.factory.annotation.Autowired FaultInjectingCouponService faultCoupons;
    @PersistenceContext EntityManager entityManager;

    @DynamicPropertySource
    static void stagingDataSource(DynamicPropertyRegistry properties) {
        StagingTiDbCondition.addDataSourceProperties(properties);
    }

    @Test
    @Transactional
    void allFiveNativeLockQueriesExecuteAndRepeatedFinalizationCreatesOneOrder() {
        Fixture fixture = fixture();
        Order lockTarget = orders.saveAndFlush(new Order(fixture.user().getId(), new BigDecimal("1.00"), "INR",
                BigDecimal.ZERO, "Lock test", "9876543210", "1 Test Street", null,
                "Tokyo", null, "10000", "JP"));

        assertEquals(fixture.payment().getId(), payments.findByRazorpayOrderIdForUpdate(fixture.providerOrderId()).orElseThrow().getId());
        assertEquals(fixture.product().getId(), products.findByIdForUpdate(fixture.product().getId()).orElseThrow().getId());
        assertEquals(lockTarget.getId(), orders.findByIdForUpdate(lockTarget.getId()).orElseThrow().getId());
        assertEquals(lockTarget.getId(), orders.findByIdAndUserIdForUpdate(lockTarget.getId(), fixture.user().getId()).orElseThrow().getId());
        assertEquals(fixture.coupon().getId(), coupons.findByCodeForUpdate(fixture.coupon().getCode()).orElseThrow().getId());

        RazorpayGateway.ProviderPayment providerCapture = new RazorpayGateway.ProviderPayment(
                fixture.providerPaymentId(), fixture.providerOrderId(), fixture.payment().getAmount().movePointRight(2).longValueExact(), "INR", "captured");
        verification.recordCapturedPayment(fixture.user(), fixture.providerOrderId(), providerCapture);

        PaymentDeliveryRequest delivery = new PaymentDeliveryRequest("Lock Test", "9876543210", "1 Test Street",
                null, "Tokyo", null, "10000", "JP");
        var first = verification.completeOrder(fixture.user(), fixture.providerOrderId(), fixture.providerPaymentId(), delivery);
        var repeated = verification.completeOrder(fixture.user(), fixture.providerOrderId(), fixture.providerPaymentId(), delivery);

        assertNotNull(first.order());
        assertEquals(first.order().orderId(), repeated.order().orderId());
        assertEquals(2, orders.countByUserId(fixture.user().getId()), "the explicit lock target and one finalized order should exist");
        assertEquals(first.order().orderId(), payments.findByRazorpayOrderIdForUpdate(fixture.providerOrderId()).orElseThrow().getOrderId());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentFinalizationOfSameCapturedPaymentCreatesExactlyOneOrder() throws Exception {
        Fixture fixture = fixture();
        Payment captured = fixture.payment();
        captured.markSuccess(fixture.providerPaymentId());
        payments.saveAndFlush(captured);
        CreateOrderRequest request = deliveryRequest(fixture.providerOrderId());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);

        try {
            Future<Long> first = workers.submit(() -> finalizeAfter(start, fixture.user(), request));
            Future<Long> second = workers.submit(() -> finalizeAfter(start, fixture.user(), request));
            start.countDown();
            Long firstOrderId = first.get(20, TimeUnit.SECONDS);
            Long secondOrderId = second.get(20, TimeUnit.SECONDS);

            assertEquals(firstOrderId, secondOrderId, "both requests should return the payment's single order");
            assertEquals(1, orders.countByUserId(fixture.user().getId()));
            assertEquals(firstOrderId, payments.findById(fixture.payment().getId()).orElseThrow().getOrderId());
        } finally {
            workers.shutdownNow();
            cleanup(fixture);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void couponAttachmentFailureRollsBackOrderAndPaymentLinkage() {
        CouponFixture fixture = couponFixture();
        try {
            faultCoupons.failNext(FailurePoint.BEFORE_ATTACHMENT);
            assertThrows(IllegalStateException.class,
                    () -> orderService.create(fixture.base().user(), deliveryRequest(fixture.base().providerOrderId())));
            assertFinalizationRolledBack(fixture);
        } finally {
            cleanup(fixture.base());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void couponRedemptionFailureRollsBackOrderPaymentStockAndRedemption() {
        CouponFixture fixture = couponFixture();
        try {
            faultCoupons.failNext(FailurePoint.AFTER_REDEMPTION_FLUSH);
            assertThrows(IllegalStateException.class,
                    () -> orderService.create(fixture.base().user(), deliveryRequest(fixture.base().providerOrderId())));
            assertFinalizationRolledBack(fixture);
        } finally {
            cleanup(fixture.base());
        }
    }

    private Long finalizeAfter(CountDownLatch start, User user, CreateOrderRequest request) {
        await(start);
        return orderService.create(user, request).orderId();
    }

    private void assertFinalizationRolledBack(CouponFixture fixture) {
        assertEquals(0, orders.countByUserId(fixture.base().user().getId()));
        Payment payment = payments.findById(fixture.base().payment().getId()).orElseThrow();
        assertNull(payment.getOrderId());
        assertEquals(5, products.findById(fixture.base().product().getId()).orElseThrow().getStock());
        CouponRedemption redemption = redemptions.findByPaymentId(payment.getId()).orElseThrow();
        assertEquals(CouponRedemptionStatus.RESERVED, redemption.getStatus());
        assertNull(redemption.getOrderId());
    }

    private CouponFixture couponFixture() {
        TransactionTemplate setup = new TransactionTemplate(transactionManager);
        return setup.execute(status -> {
            Fixture base = createFixtureRecords();
            payments.deleteById(base.payment().getId());
            payments.flush();
            BigDecimal discount = new BigDecimal("1.00");
            Payment couponPayment = new Payment(base.user().getId(), orderTotal(new BigDecimal("100.00"), discount), "INR",
                    base.providerOrderId(), base.payment().getPurchaseSnapshot(), discount, base.coupon().getCode());
            couponPayment.markSuccess(base.providerPaymentId());
            Payment savedPayment = payments.saveAndFlush(couponPayment);
            redemptions.saveAndFlush(new CouponRedemption(base.coupon(), base.user().getId(), savedPayment.getId(),
                    discount, java.time.Instant.now().plusSeconds(1200)));
            return new CouponFixture(new Fixture(base.user(), base.categoryId(), base.product(), savedPayment, base.coupon(),
                    base.providerOrderId(), base.providerPaymentId()));
        });
    }

    private CreateOrderRequest deliveryRequest(String providerOrderId) {
        return new CreateOrderRequest(providerOrderId, "Lock Test", "9876543210", "1 Test Street",
                null, "Tokyo", null, "10000", "JP");
    }

    private BigDecimal orderTotal(BigDecimal subtotal, BigDecimal discount) {
        var settings = storeSettings.findById(1).orElse(null);
        BigDecimal threshold = settings == null ? new BigDecimal("5000.00") : settings.getFreeShippingThreshold();
        BigDecimal charge = settings == null ? new BigDecimal("350.00") : settings.getShippingCharge();
        BigDecimal delivery = subtotal.compareTo(threshold) >= 0 ? BigDecimal.ZERO : charge;
        return subtotal.add(delivery).subtract(discount).setScale(2);
    }

    private void cleanup(Fixture fixture) {
        TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
        cleanup.executeWithoutResult(status -> {
            Payment payment = payments.findById(fixture.payment().getId()).orElse(null);
            Long orderId = payment == null ? null : payment.getOrderId();
            if (orderId != null) {
                entityManager.createQuery("delete from StoreNotification n where n.orderId = :orderId")
                        .setParameter("orderId", orderId).executeUpdate();
            }
            redemptions.findByPaymentId(fixture.payment().getId()).ifPresent(redemptions::delete);
            payments.findById(fixture.payment().getId()).ifPresent(payments::delete);
            entityManager.flush();
            if (orderId != null) orders.findById(orderId).ifPresent(orders::delete);
            coupons.findById(fixture.coupon().getId()).ifPresent(coupons::delete);
            products.findById(fixture.product().getId()).ifPresent(products::delete);
            categories.findById(fixture.categoryId()).ifPresent(categories::delete);
            users.findById(fixture.user().getId()).ifPresent(users::delete);
        });
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void secondTransactionWaitsForPaymentRowLock() throws Exception {
        Fixture fixture = fixture();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        CountDownLatch firstTransactionLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);
        CountDownLatch secondTransactionStarted = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);

        try {
            Future<?> first = workers.submit(() -> transaction.executeWithoutResult(status -> {
                payments.findByRazorpayOrderIdForUpdate(fixture.providerOrderId()).orElseThrow();
                firstTransactionLocked.countDown();
                await(releaseFirstTransaction);
            }));
            assertTrue(firstTransactionLocked.await(10, TimeUnit.SECONDS), "first transaction should acquire the payment row lock");

            Future<?> second = workers.submit(() -> transaction.executeWithoutResult(status -> {
                secondTransactionStarted.countDown();
                payments.findByRazorpayOrderIdForUpdate(fixture.providerOrderId()).orElseThrow();
            }));
            assertTrue(secondTransactionStarted.await(10, TimeUnit.SECONDS), "second transaction should reach the locked query");
            assertSecondTransactionWaits(second);

            releaseFirstTransaction.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            releaseFirstTransaction.countDown();
            workers.shutdownNow();
            cleanup(fixture);
        }
    }

    private void assertSecondTransactionWaits(Future<?> second) throws Exception {
        try {
            second.get(500, TimeUnit.MILLISECONDS);
            throw new AssertionError("second transaction completed while the first transaction still held the row lock");
        } catch (TimeoutException expected) {
            // The query is blocked on the first transaction's FOR UPDATE lock.
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting to release the test row lock.");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while holding the test row lock.", interrupted);
        }
    }

    private Fixture fixture() {
        TransactionTemplate setup = new TransactionTemplate(transactionManager);
        return setup.execute(status -> createFixtureRecords());
    }

    private Fixture createFixtureRecords() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User user = users.saveAndFlush(new User("lock-" + suffix.substring(0, 16),
                "lock-" + suffix + "@example.test", "unused-integration-test-hash"));
        Category category = categories.saveAndFlush(new Category("Lock test " + suffix, null,
                "https://example.test/lock-test.jpg"));
        Product product = products.saveAndFlush(new Product(category, "SKU-" + suffix, "Lock test product",
                "Integration fixture", new BigDecimal("100.00"), new BigDecimal("0.0"), 5,
                "Test", "1x1", "Test only", false, false));
        String providerOrderId = "order_" + suffix;
        String providerPaymentId = "pay_" + suffix;
        String snapshot = "[{\"productId\":" + product.getId()
                + ",\"productName\":\"Lock test product\",\"sku\":\"SKU-" + suffix
                + "\",\"unitPrice\":\"100.00\",\"quantity\":1}]";
        Payment payment = payments.saveAndFlush(new Payment(user.getId(), orderTotal(new BigDecimal("100.00"), BigDecimal.ZERO), "INR",
                providerOrderId, snapshot));
        Coupon coupon = coupons.saveAndFlush(new Coupon("LOCK-" + suffix.substring(0, 16), "Integration fixture",
                DiscountType.FIXED, new BigDecimal("1.00"), BigDecimal.ZERO, null,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), null, 1, true));
        return new Fixture(user, category.getId(), product, payment, coupon, providerOrderId, providerPaymentId);
    }

    private record Fixture(User user, Long categoryId, Product product, Payment payment, Coupon coupon,
                           String providerOrderId, String providerPaymentId) {}

    private record CouponFixture(Fixture base) {}

    private enum FailurePoint { NONE, BEFORE_ATTACHMENT, AFTER_REDEMPTION_FLUSH }

    static class FaultInjectingCouponService extends CouponService {
        private final CouponRedemptionRepository redemptionRepository;
        private final java.util.concurrent.atomic.AtomicReference<FailurePoint> nextFailure =
                new java.util.concurrent.atomic.AtomicReference<>(FailurePoint.NONE);

        FaultInjectingCouponService(CouponRepository coupons, CouponRedemptionRepository redemptions,
                                    ProductRepository products) {
            super(coupons, redemptions, products);
            this.redemptionRepository = redemptions;
        }

        void failNext(FailurePoint point) { nextFailure.set(point); }

        @Override
        @org.springframework.transaction.annotation.Transactional
        public void attachOrder(Long paymentId, Long orderId) {
            FailurePoint point = nextFailure.getAndSet(FailurePoint.NONE);
            if (point == FailurePoint.BEFORE_ATTACHMENT) {
                throw new IllegalStateException("Test-only coupon attachment failure.");
            }
            super.attachOrder(paymentId, orderId);
            if (point == FailurePoint.AFTER_REDEMPTION_FLUSH) {
                redemptionRepository.flush();
                throw new IllegalStateException("Test-only coupon redemption failure.");
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FaultInjectionConfig {
        @Bean
        @Primary
        FaultInjectingCouponService faultInjectingCouponService(CouponRepository coupons,
                                                                CouponRedemptionRepository redemptions,
                                                                ProductRepository products) {
            return new FaultInjectingCouponService(coupons, redemptions, products);
        }
    }
}
