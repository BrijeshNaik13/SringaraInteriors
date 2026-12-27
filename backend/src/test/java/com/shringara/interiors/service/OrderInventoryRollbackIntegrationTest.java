package com.shringara.interiors.service;

import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.PurchasedItemSnapshot;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.OrderRepository;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.StoreSettingsRepository;
import com.shringara.interiors.repository.UserRepository;
import com.shringara.interiors.test.StagingTiDbCondition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.show-sql=false",
        "app.jwt.secret=integration-test-only-signing-secret-at-least-32-bytes",
        "app.razorpay.key-id=rzp_test_integration_only",
        "app.razorpay.key-secret=integration-test-only-provider-secret"
})
@ActiveProfiles("mysql")
@ExtendWith(StagingTiDbCondition.class)
class OrderInventoryRollbackIntegrationTest {
    @Autowired OrderService orderService;
    @Autowired ProductRepository products;
    @Autowired PaymentRepository payments;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired OrderRepository orders;
    @Autowired StoreSettingsRepository storeSettings;
    @Autowired PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void stagingDataSource(DynamicPropertyRegistry properties) {
        StagingTiDbCondition.addDataSourceProperties(properties);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void insufficientLaterLineRollsBackEarlierStockDeduction() throws Exception {
        InventoryFixture fixture = createFixture();
        User user = fixture.user();

        try {
            CreateOrderRequest request = new CreateOrderRequest(fixture.providerOrderId(), "Inventory Test", "9876543210",
                    "1 Test Street", null, "Bengaluru", null, "560001", "IN");
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> orderService.create(user, request));
            assertTrue(error.getReason().contains("Insufficient stock"));
            assertEquals(0, orders.countByUserId(user.getId()));
            org.junit.jupiter.api.Assertions.assertNull(payments.findById(fixture.paymentId()).orElseThrow().getOrderId());
            assertEquals(5, products.findById(fixture.availableProductId()).orElseThrow().getStock());
            assertEquals(0, products.findById(fixture.unavailableProductId()).orElseThrow().getStock());
        } finally {
            TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
            cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            cleanup.executeWithoutResult(status -> {
                Long linkedOrder = payments.findById(fixture.paymentId()).map(Payment::getOrderId).orElse(null);
                payments.findById(fixture.paymentId()).ifPresent(payments::delete);
                if (linkedOrder != null) orders.findById(linkedOrder).ifPresent(orders::delete);
                products.findById(fixture.unavailableProductId()).ifPresent(products::delete);
                products.findById(fixture.availableProductId()).ifPresent(products::delete);
                categories.findById(fixture.categoryId()).ifPresent(categories::delete);
                users.findById(fixture.userId()).ifPresent(users::delete);
            });
        }
    }

    private InventoryFixture createFixture() {
        TransactionTemplate setup = new TransactionTemplate(transactionManager);
        return setup.execute(status -> {
            String suffix = UUID.randomUUID().toString().replace("-", "");
            User user = users.saveAndFlush(new User("inv-" + suffix.substring(0, 16),
                    "inv-" + suffix + "@example.test", "unused-integration-test-hash"));
            Category category = categories.saveAndFlush(new Category("Inventory test " + suffix, null,
                    "https://example.test/inventory-test.jpg"));
            Product available = products.saveAndFlush(new Product(category, "INV-A-" + suffix,
                    "Inventory rollback available", "Integration fixture", new BigDecimal("100.00"),
                    BigDecimal.ZERO, 5, "Test", "1x1", "Test only", false, false));
            Product unavailable = products.saveAndFlush(new Product(category, "INV-B-" + suffix,
                    "Inventory rollback unavailable", "Integration fixture", new BigDecimal("100.00"),
                    BigDecimal.ZERO, 0, "Test", "1x1", "Test only", false, false));
            String providerOrderId = "order_inv" + suffix;
            String providerPaymentId = "pay_inv" + suffix;
            String snapshot = new tools.jackson.databind.ObjectMapper().writeValueAsString(List.of(
                    new PurchasedItemSnapshot(available.getId(), available.getName(), available.getSku(), available.getPrice(), 1),
                    new PurchasedItemSnapshot(unavailable.getId(), unavailable.getName(), unavailable.getSku(), unavailable.getPrice(), 1)));
            var settings = storeSettings.findById(1).orElse(null);
            BigDecimal subtotal = new BigDecimal("200.00");
            BigDecimal threshold = settings == null ? new BigDecimal("5000.00") : settings.getFreeShippingThreshold();
            BigDecimal delivery = subtotal.compareTo(threshold) >= 0 ? BigDecimal.ZERO
                    : settings == null ? new BigDecimal("350.00") : settings.getShippingCharge();
            Payment payment = new Payment(user.getId(), subtotal.add(delivery), "INR", providerOrderId, snapshot);
            payment.markSuccess(providerPaymentId);
            Payment saved = payments.saveAndFlush(payment);
            return new InventoryFixture(user, category.getId(), available.getId(), unavailable.getId(),
                    saved.getId(), providerOrderId);
        });
    }

    private record InventoryFixture(User user, Long categoryId, Long availableProductId,
                                    Long unavailableProductId, Long paymentId, String providerOrderId) {
        Long userId() { return user.getId(); }
    }
}
