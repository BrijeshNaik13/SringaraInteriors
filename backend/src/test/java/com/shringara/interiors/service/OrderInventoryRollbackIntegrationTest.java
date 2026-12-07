package com.shringara.interiors.service;

import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.PurchasedItemSnapshot;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OrderInventoryRollbackIntegrationTest {
    @Autowired OrderService orderService;
    @Autowired ProductRepository products;
    @Autowired PaymentRepository payments;
    @Autowired UserRepository users;
    @Autowired ObjectMapper objectMapper;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void insufficientLaterLineRollsBackEarlierStockDeduction() throws Exception {
        List<Product> catalog = products.findAll();
        Product first = catalog.stream().filter(p -> p.getStock() > 0).findFirst().orElseThrow();
        Product second = catalog.stream().filter(p -> !p.getId().equals(first.getId())).findFirst().orElseThrow();
        int firstStock = first.getStock();
        int secondStock = second.getStock();
        int excessiveQuantity = secondStock + 1;
        User user = users.findAll().stream().findFirst().orElseThrow();

        BigDecimal subtotal = first.getPrice().add(second.getPrice().multiply(BigDecimal.valueOf(excessiveQuantity)));
        BigDecimal delivery = subtotal.compareTo(new BigDecimal("5000.00")) >= 0 ? BigDecimal.ZERO : new BigDecimal("350.00");
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String orderId = "order_inv" + suffix;
        String paymentId = "pay_inv" + suffix;
        String snapshot = objectMapper.writeValueAsString(List.of(
                new PurchasedItemSnapshot(first.getId(), first.getName(), first.getSku(), first.getPrice(), 1),
                new PurchasedItemSnapshot(second.getId(), second.getName(), second.getSku(), second.getPrice(), excessiveQuantity)));
        Payment saved = payments.saveAndFlush(new Payment(user.getId(), subtotal.add(delivery), "INR", orderId, snapshot));
        saved.markSuccess(paymentId);
        payments.saveAndFlush(saved);

        try {
            CreateOrderRequest request = new CreateOrderRequest(orderId, "Inventory Test", "9876543210",
                    "1 Test Street", null, "Bengaluru", null, "560001", "IN");
            ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> orderService.create(user, request));
            assertTrue(error.getReason().contains("Insufficient stock"));
        } finally {
            payments.deleteById(saved.getId());
        }

        assertEquals(firstStock, products.findById(first.getId()).orElseThrow().getStock());
        assertEquals(secondStock, products.findById(second.getId()).orElseThrow().getStock());
    }
}
