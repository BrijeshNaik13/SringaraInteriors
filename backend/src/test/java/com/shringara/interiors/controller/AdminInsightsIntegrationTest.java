package com.shringara.interiors.controller;

import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminInsightsIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired PasswordEncoder passwords;
    @Autowired EntityManager entityManager;

    @Test
    @WithMockUser(roles="ADMIN")
    void revenueAnalyticsAndCsvEndpointsUseDatabaseAggregates() throws Exception {
        String from=LocalDate.now().minusDays(30).toString(),to=LocalDate.now().toString();
        mockMvc.perform(get("/api/admin/revenue/summary").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.totalRevenue").exists()).andExpect(jsonPath("$.pendingPayments").exists());
        mockMvc.perform(get("/api/admin/revenue/daily").param("from",from).param("to",to)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/revenue/monthly").param("from",from).param("to",to)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/revenue/sales").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
        mockMvc.perform(get("/api/admin/analytics/overview").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.salesGrowthPercent").exists());
        mockMvc.perform(get("/api/admin/analytics/products").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.bestSelling").isArray());
        mockMvc.perform(get("/api/admin/analytics/categories").param("from",from).param("to",to)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/analytics/customers").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.growth").isArray());
        mockMvc.perform(get("/api/admin/analytics/orders").param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(jsonPath("$.byStatus").exists());
        for(String type:new String[]{"sales","orders","products","customers"}) {
            var response=mockMvc.perform(get("/api/admin/reports/"+type).param("from",from).param("to",to)).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv")).andReturn().getResponse();
            String csv=response.getContentAsString();assertTrue(csv.contains("\r\n")||csv.contains("payment_id")||csv.contains("order_id")||csv.contains("product_id")||csv.contains("registration_date"));
            if(type.equals("customers")) assertFalse(csv.contains("@"));
        }
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void revenueCountsSuccessfulPaymentsOnceAndExcludesCancelledOrdersAndFailures() throws Exception {
        String suffix=UUID.randomUUID().toString().replace("-","");
        User customer=users.saveAndFlush(new User("revenue-"+suffix.substring(0,10),"revenue-"+suffix+"@example.test",passwords.encode("not-a-real-password")));
        String today=LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toString();
        JsonNode before=objectMapper.readTree(mockMvc.perform(get("/api/admin/revenue/summary").param("from",today).param("to",today)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        Order paid=saveOrder(customer,new BigDecimal("200.00"),OrderStatus.PLACED);savePayment(customer,paid,new BigDecimal("200.00"),PaymentStatus.SUCCESS,suffix+"-paid");savePayment(customer,paid,new BigDecimal("200.00"),PaymentStatus.SUCCESS,suffix+"-paid-duplicate");
        Order cancelled=saveOrder(customer,new BigDecimal("100.00"),OrderStatus.CANCELLED);savePayment(customer,cancelled,new BigDecimal("100.00"),PaymentStatus.SUCCESS,suffix+"-cancelled");
        Order failed=saveOrder(customer,new BigDecimal("50.00"),OrderStatus.PLACED);savePayment(customer,failed,new BigDecimal("50.00"),PaymentStatus.FAILED,suffix+"-failed");
        entityManager.flush();
        JsonNode after=objectMapper.readTree(mockMvc.perform(get("/api/admin/revenue/summary").param("from",today).param("to",today)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0,new BigDecimal(after.path("totalRevenue").asText()).subtract(new BigDecimal(before.path("totalRevenue").asText())).compareTo(new BigDecimal("200.00")));
        assertEquals(1,after.path("successfulOrders").asInt()-before.path("successfulOrders").asInt());
        assertEquals(1,after.path("failedPayments").asInt()-before.path("failedPayments").asInt());
        assertEquals(1,after.path("cancelledOrders").asInt()-before.path("cancelledOrders").asInt());
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void customerDetailsExposeSafeFieldsAndAdminCanLockAndUnlockVerifiedCustomer() throws Exception {
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,12);
        User customer=users.saveAndFlush(new User("customer-"+suffix,"customer-"+suffix+"@example.test",passwords.encode("not-a-real-password")));
        mockMvc.perform(get("/api/admin/customers").param("q",suffix).param("status","ACTIVE").param("sort","registeredDesc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].email").value(customer.getEmail())).andExpect(jsonPath("$.content[0].totalSpent").exists());
        String detail=mockMvc.perform(get("/api/admin/customers/"+customer.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.totalOrders").value(0)).andExpect(jsonPath("$.emailVerified").value(true)).andReturn().getResponse().getContentAsString();
        JsonNode detailJson=objectMapper.readTree(detail);assertFalse(detailJson.has("passwordHash"));assertFalse(detailJson.has("jwtTokens"));
        mockMvc.perform(get("/api/admin/customers/"+customer.getId()+"/orders")).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
        mockMvc.perform(patch("/api/admin/customers/"+customer.getId()+"/status").contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));
        mockMvc.perform(patch("/api/admin/customers/"+customer.getId()+"/status").contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        customer.setAccountStatus(AccountStatus.INACTIVE);entityManager.flush();
        mockMvc.perform(patch("/api/admin/customers/"+customer.getId()+"/status").contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles="CUSTOMER")
    void nonAdminCannotReadAnalyticsOrChangeInventory() throws Exception {
        mockMvc.perform(get("/api/admin/analytics/overview")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/inventory")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void cancelledOrderRestoresStockExactlyOnce() throws Exception {
        Product product=products.findAll().stream().findFirst().orElseThrow();
        int original=product.getStock();
        User customer=users.saveAndFlush(new User("cancel-"+UUID.randomUUID().toString().substring(0,8),"cancel-"+UUID.randomUUID()+"@example.test",passwords.encode("not-a-real-password")));
        product.changeStock(original+4);
        Order order=new Order(customer.getId(),new BigDecimal("100.00"),"INR",BigDecimal.ZERO,"Test recipient","0000000000","1 Test Street",null,"Test City",null,"00000","IN");
        order.addItem(new OrderItem(product,product.getName(),product.getSku(),2,product.getPrice()));
        Order saved=orders.saveAndFlush(order);
        Payment payment=new Payment(customer.getId(),new BigDecimal("100.00"),"INR","test-order-"+UUID.randomUUID(),"[]");payment.markSuccess("test-payment-"+UUID.randomUUID());payment.linkOrder(saved.getId());payments.saveAndFlush(payment);
        product.changeStock(original+2);entityManager.flush();
        mockMvc.perform(patch("/api/admin/orders/"+saved.getId()+"/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}")).andExpect(status().isOk());
        entityManager.flush();entityManager.clear();
        assertEquals(original+4,products.findById(product.getId()).orElseThrow().getStock());
        mockMvc.perform(patch("/api/admin/orders/"+saved.getId()+"/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}")).andExpect(status().isConflict());
        entityManager.clear();assertEquals(original+4,products.findById(product.getId()).orElseThrow().getStock());
    }

    private Order saveOrder(User customer,BigDecimal amount,OrderStatus status) {
        Order order=new Order(customer.getId(),amount,"INR",BigDecimal.ZERO,"Report recipient","0000000000","1 Report Street",null,"Report City",null,"00000","IN");order.changeStatus(status);return orders.saveAndFlush(order);
    }

    private void savePayment(User customer,Order order,BigDecimal amount,PaymentStatus status,String id) {
        Payment payment=new Payment(customer.getId(),amount,"INR","report-order-"+id,"[]");if(status==PaymentStatus.SUCCESS)payment.markSuccess("report-payment-"+id);else payment.markFailed();payment.linkOrder(order.getId());payments.saveAndFlush(payment);
    }
}
