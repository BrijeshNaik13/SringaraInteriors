package com.shringara.interiors.controller;

import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.persistence.EntityManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.razorpay.key-id=rzp_test_verification","app.razorpay.key-secret=verification-secret"})
@AutoConfigureMockMvc
@Transactional
class AdminModulesVerificationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired StoreSettingsRepository settings;
    @Autowired EntityManager entityManager;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired ReturnRequestRepository returnRequests;

    @Test
    @WithMockUser(roles="ADMIN")
    void settingsCanBeLoadedUpdatedAndReadBack() throws Exception {
        mvc.perform(get("/api/store-settings")).andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("INR"));
        String name="Verification "+UUID.randomUUID().toString().substring(0,8);
        String body="""
                {"storeName":"%s","description":"Verification only","logoUrl":"https://example.test/logo.png","contactEmail":"verify@example.test","contactPhone":"0000000000","address":"Test address","taxPercent":18,"shippingCharge":225,"freeShippingThreshold":4500,"deliveryMinDays":3,"deliveryMaxDays":6,"instagramUrl":"https://instagram.com/example","facebookUrl":null,"pinterestUrl":null,"open":true}
                """.formatted(name);
        mvc.perform(put("/api/store-settings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.storeName").value(name)).andExpect(jsonPath("$.shippingCharge").value(225));
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/store-settings")).andExpect(status().isOk()).andExpect(jsonPath("$.freeShippingThreshold").value(4500));
        mvc.perform(put("/api/store-settings").contentType(MediaType.APPLICATION_JSON).content(body.replace("\"taxPercent\":18","\"taxPercent\":101")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminBoundariesAndInputValidationAreEnforced() throws Exception {
        mvc.perform(get("/api/admin/returns")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/store-settings").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/store-settings")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles="CUSTOMER")
    void customerCannotUseAdminReturnsOrChangeStoreSettings() throws Exception {
        mvc.perform(get("/api/admin/returns")).andExpect(status().isForbidden());
        mvc.perform(put("/api/store-settings").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void closedStoreRejectsPaymentOrderBeforeCreatingAnAttempt() throws Exception {
        User customer=newCustomer();
        var store=settings.findById(1).orElseThrow();
        store.update(store.getStoreName(),store.getDescription(),store.getLogoUrl(),store.getContactEmail(),store.getContactPhone(),store.getAddress(),store.getTaxPercent(),store.getShippingCharge(),store.getFreeShippingThreshold(),store.getDeliveryMinDays(),store.getDeliveryMaxDays(),store.getInstagramUrl(),store.getFacebookUrl(),store.getPinterestUrl(),false);
        settings.saveAndFlush(store);
        long before=payments.count();
        String request="{\"items\":[{\"productId\":1,\"quantity\":1}]}";
        mvc.perform(post("/api/payments/create-order").with(customerAuth(customer)).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
        org.junit.jupiter.api.Assertions.assertEquals(before,payments.count());
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void adminMarketingListsReuseExistingBannerCollectionAndCouponData() throws Exception {
        mvc.perform(get("/api/admin/banners")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        mvc.perform(get("/api/admin/collections")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        mvc.perform(get("/api/admin/coupons")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void deliveryRequiresValidTransitionsAndSuccessfulPaymentAndKeepsHistory() throws Exception {
        User customer=newCustomer();
        Order paid=order(customer,OrderStatus.PROCESSING,1); payment(customer,paid,true);
        Order unpaid=order(customer,OrderStatus.PROCESSING,2);
        mvc.perform(patch("/api/admin/orders/"+paid.getId()+"/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PACKED\"}" )).andExpect(status().isOk());
        mvc.perform(patch("/api/admin/orders/"+paid.getId()+"/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DELIVERED\"}" )).andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/orders/"+unpaid.getId()+"/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PACKED\"}" )).andExpect(status().isOk());
        mvc.perform(patch("/api/admin/orders/"+unpaid.getId()+"/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SHIPPED\",\"trackingNumber\":\"TRACK-TEST\",\"courierName\":\"Test Courier\"}" )).andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/orders/"+paid.getId()+"/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SHIPPED\",\"trackingNumber\":\"TRACK-TEST\",\"courierName\":\"Test Courier\",\"estimatedDeliveryAt\":\"2026-12-20T00:00:00Z\"}" ))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingNumber").value("TRACK-TEST"));
        mvc.perform(get("/api/admin/orders").param("page","0").param("size","100"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[?(@.id == "+paid.getId()+")].deliveryStatus").value(org.hamcrest.Matchers.hasItem("SHIPPED")));
        mvc.perform(get("/api/orders/"+paid.getId()).with(customerAuth(customer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingNumber").value("TRACK-TEST"))
                .andExpect(jsonPath("$.courierName").value("Test Courier")).andExpect(jsonPath("$.estimatedDeliveryAt").value("2026-12-20T00:00:00Z"));
        mvc.perform(get("/api/admin/orders/"+paid.getId()+"/delivery-history")).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PACKED")).andExpect(jsonPath("$[1].status").value("SHIPPED"));
    }

    @Test
    @WithMockUser(roles="ADMIN")
    void deliveryRejectsInvalidRequestValidation() throws Exception {
        mvc.perform(patch("/api/admin/orders/1/delivery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"NOT_A_STATUS\"}" )).andExpect(status().isBadRequest());
    }

    @Test
    void returnOwnershipEligibilityQuantityAndAdminDecisionAreEnforced() throws Exception {
        User owner=newCustomer(); User other=newCustomer();
        Order delivered=order(owner,OrderStatus.DELIVERED,1); payment(owner,delivered,true);
        Order notDelivered=order(owner,OrderStatus.PROCESSING,1); payment(owner,notDelivered,true);
        long itemId=delivered.getItems().getFirst().getId();
        var auth=customerAuth(owner);
        String tooMany="{\"orderId\":"+delivered.getId()+",\"orderItemId\":"+itemId+",\"quantity\":2,\"reason\":\"Damaged\"}";
        mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(tooMany)).andExpect(status().isConflict());
        String wrongOwner="{\"orderId\":"+delivered.getId()+",\"orderItemId\":"+itemId+",\"quantity\":1,\"reason\":\"Damaged\"}";
        mvc.perform(post("/api/returns").with(customerAuth(other)).contentType(MediaType.APPLICATION_JSON).content(wrongOwner)).andExpect(status().isNotFound());
        String ineligible="{\"orderId\":"+notDelivered.getId()+",\"orderItemId\":"+notDelivered.getItems().getFirst().getId()+",\"quantity\":1,\"reason\":\"Damaged\"}";
        mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(ineligible)).andExpect(status().isConflict());
        mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(wrongOwner)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("REQUESTED"));
        long returnId=returnRequests.findAll().stream().filter(r->r.getOrderId().equals(delivered.getId())).findFirst().orElseThrow().getId();
        mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(wrongOwner)).andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/returns/"+returnId).with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}")).andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/returns/"+returnId).with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\",\"rejectionReason\":\"Outside return window\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rejectionReason").value("Outside return window"));
        mvc.perform(patch("/api/admin/returns/"+returnId).with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REFUNDED\"}")).andExpect(status().isConflict());
        mvc.perform(get("/api/returns").with(auth)).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("REJECTED"));
        String secondRequest=mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(wrongOwner))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long secondId=json.readTree(secondRequest).path("id").asLong();
        mvc.perform(patch("/api/admin/returns/"+secondId).with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/api/returns").with(auth).contentType(MediaType.APPLICATION_JSON).content(wrongOwner)).andExpect(status().isConflict());
    }

    private RequestPostProcessor customerAuth(User user) {
        var authentication=new UsernamePasswordAuthenticationToken(user,null,List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        return SecurityMockMvcRequestPostProcessors.authentication(authentication);
    }
    private User newCustomer(){String suffix=UUID.randomUUID().toString().replace("-","");return users.saveAndFlush(new User("verify-"+suffix.substring(0,12),"verify-"+suffix+"@example.test","not-a-real-password"));}
    private Order order(User user,OrderStatus status,int quantity){Product product=products.findAll().stream().findFirst().orElseThrow();Order order=new Order(user.getId(),new BigDecimal("900.00"),"INR",new BigDecimal("350.00"),"Verification User","0000000000","1 Test Road",null,"Test City",null,"10001","IN");order.changeStatus(status);order.addItem(new OrderItem(product,product.getName(),product.getSku(),quantity,product.getPrice()));Order saved=orders.saveAndFlush(order);saved.getItems().getFirst().getId();return saved;}
    private void payment(User user,Order order,boolean success){Payment payment=new Payment(user.getId(),new BigDecimal("900.00"),"INR","verify-order-"+UUID.randomUUID(),"[]");if(success)payment.markSuccess("verify-pay-"+UUID.randomUUID());payment.linkOrder(order.getId());payments.saveAndFlush(payment);}
}
