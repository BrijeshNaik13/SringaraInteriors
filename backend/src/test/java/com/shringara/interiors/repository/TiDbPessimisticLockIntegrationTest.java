package com.shringara.interiors.repository;

import com.shringara.interiors.dto.PaymentDeliveryRequest;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Coupon;
import com.shringara.interiors.entity.DiscountType;
import com.shringara.interiors.entity.Order;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.OrderService;
import com.shringara.interiors.service.PaymentVerificationService;
import com.shringara.interiors.service.RazorpayGateway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in integration checks for an explicitly configured, isolated staging TiDB database.
 * This test never falls back to DB_URL or credentials from backend/.env.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.show-sql=false",
        "app.jwt.secret=integration-test-only-signing-secret-at-least-32-bytes",
        "app.razorpay.key-id=rzp_test_integration_only",
        "app.razorpay.key-secret=integration-test-only-provider-secret"
})
@ActiveProfiles("mysql")
@ExtendWith(StagingTiDbCondition.class)
class TiDbPessimisticLockIntegrationTest {
    @org.springframework.beans.factory.annotation.Autowired PaymentRepository payments;
    @org.springframework.beans.factory.annotation.Autowired ProductRepository products;
    @org.springframework.beans.factory.annotation.Autowired OrderRepository orders;
    @org.springframework.beans.factory.annotation.Autowired CouponRepository coupons;
    @org.springframework.beans.factory.annotation.Autowired UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired CategoryRepository categories;
    @org.springframework.beans.factory.annotation.Autowired ProductImageRepository productImages;
    @org.springframework.beans.factory.annotation.Autowired PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void stagingDataSource(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> required("STAGING_TIDB_URL"));
        properties.add("spring.datasource.username", () -> required("STAGING_TIDB_USERNAME"));
        properties.add("spring.datasource.password", () -> required("STAGING_TIDB_PASSWORD"));
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        properties.add("spring.datasource.hikari.data-source-properties.sslMode", () -> "VERIFY_IDENTITY");
        properties.add("spring.datasource.hikari.data-source-properties.fallbackToSystemTrustStore", () -> "true");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        properties.add("spring.jpa.show-sql", () -> "false");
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

        OrderService orderService = new OrderService(payments, orders, products, productImages, new ObjectMapper());
        PaymentVerificationService verification = new PaymentVerificationService(payments, null, orderService);
        RazorpayGateway.ProviderPayment providerCapture = new RazorpayGateway.ProviderPayment(
                fixture.providerPaymentId(), fixture.providerOrderId(), 45000L, "INR", "captured");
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
            payments.deleteById(fixture.payment().getId());
            coupons.deleteById(fixture.coupon().getId());
            products.deleteById(fixture.product().getId());
            categories.deleteById(fixture.product().getCategory().getId());
            users.deleteById(fixture.user().getId());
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
        Payment payment = payments.saveAndFlush(new Payment(user.getId(), new BigDecimal("450.00"), "INR",
                providerOrderId, snapshot));
        Coupon coupon = coupons.saveAndFlush(new Coupon("LOCK-" + suffix.substring(0, 16), "Integration fixture",
                DiscountType.FIXED, new BigDecimal("1.00"), BigDecimal.ZERO, null,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), null, 1, true));
        return new Fixture(user, product, payment, coupon, providerOrderId, providerPaymentId);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required staging test setting is missing: " + name);
        return value;
    }

    private record Fixture(User user, Product product, Payment payment, Coupon coupon,
                           String providerOrderId, String providerPaymentId) {}
}

final class StagingTiDbCondition implements ExecutionCondition {
    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        boolean explicitlySelected = "shringara-staging".equals(System.getenv("STAGING_TIDB_INSTANCE"));
        boolean connectionSettingsPresent = present("STAGING_TIDB_URL")
                && present("STAGING_TIDB_USERNAME") && present("STAGING_TIDB_PASSWORD");
        String url = System.getenv("STAGING_TIDB_URL");
        boolean expectedDatabase = url != null && url.matches("(?i)^jdbc:mysql://[^/]+/shringara_interiors_db(?:\\?.*)?$");
        if (explicitlySelected && connectionSettingsPresent && expectedDatabase) {
            return ConditionEvaluationResult.enabled("Explicit staging TiDB settings are present.");
        }
        return ConditionEvaluationResult.disabled("Set explicit STAGING_TIDB_INSTANCE=shringara-staging and STAGING_TIDB_URL/USERNAME/PASSWORD to run this staging-only test; generic DB_* settings are ignored.");
    }

    private static boolean present(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }
}
