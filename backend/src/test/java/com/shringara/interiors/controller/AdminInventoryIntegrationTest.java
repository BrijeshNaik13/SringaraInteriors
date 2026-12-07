package com.shringara.interiors.controller;

import com.shringara.interiors.entity.Product;
import com.shringara.interiors.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.test.context.support.WithMockUser;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminInventoryIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ProductRepository products;
    @Autowired EntityManager entityManager;
    @Autowired ObjectMapper objectMapper;

    @Test
    @WithMockUser(roles = "ADMIN")
    void inventorySearchFiltersSortsAndReturnsProductImageAndStatus() throws Exception {
        Product product = products.findById(1L).orElseThrow();
        String sku = product.getSku();
        JsonNode result = objectMapper.readTree(mockMvc.perform(get("/api/admin/inventory")
                        .param("q", sku).param("filter", product.getStock() > 5 ? "in" : "low")
                        .param("sort", "sku"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        assertEquals(1, result.path("totalElements").intValue());
        assertTrue(result.path("totalProducts").intValue() >= result.path("totalElements").intValue());
        assertTrue(result.path("lowStockProducts").intValue() >= 0);
        assertTrue(result.path("outOfStockProducts").intValue() >= 0);
        JsonNode row = result.path("content").get(0);
        assertEquals(sku, row.path("sku").asText());
        assertFalse(row.path("imageUrl").asText().isBlank());
        assertEquals(product.getStock() == 0 ? "OUT_OF_STOCK" : product.getStock() <= 5 ? "LOW_STOCK" : "IN_STOCK", row.path("status").asText());

        JsonNode categoryFiltered = objectMapper.readTree(mockMvc.perform(get("/api/admin/inventory")
                        .param("categoryId", String.valueOf(product.getCategory().getId())).param("filter", "all"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(categoryFiltered.path("totalElements").longValue() >= 1);
        for (JsonNode inventoryRow : categoryFiltered.path("content")) assertEquals(product.getCategory().getName(), inventoryRow.path("category").asText());

        JsonNode nameSearch = objectMapper.readTree(mockMvc.perform(get("/api/admin/inventory")
                        .param("q", product.getName()).param("filter", "all"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(nameSearch.path("totalElements").intValue() >= 1);
        assertEquals(sku, nameSearch.path("content").get(0).path("sku").asText());

        mockMvc.perform(get("/api/admin/inventory").param("sort", "updatedDesc"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void stockCanBeIncreasedAndDecreasedWithoutGoingNegative() throws Exception {
        Product product = products.findById(1L).orElseThrow();
        int original = product.getStock();
        assertEquals(original + 10, adjust(1L, 10).path("stock").intValue());
        assertEquals(original + 3, adjust(1L, -7).path("stock").intValue());
        entityManager.flush();
        entityManager.clear();
        assertEquals(original + 3, products.findById(1L).orElseThrow().getStock());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void stockCannotBeReducedBelowZero() throws Exception {
        int original = products.findById(1L).orElseThrow().getStock();
        mockMvc.perform(patch("/api/admin/inventory/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adjustment\":" + (-(original + 1)) + "}"))
                .andExpect(status().isBadRequest());
        entityManager.clear();
        assertEquals(original, products.findById(1L).orElseThrow().getStock());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void lowAndOutOfStockFiltersUseFiveAsTheLowStockBoundary() throws Exception {
        setStock(6);
        JsonNode in = inventory("in");
        assertTrue(hasStatus(in, "IN_STOCK"));
        assertEquals(0, inventory("low").path("totalElements").intValue());

        setStock(5);
        JsonNode low = inventory("low");
        assertTrue(hasStatus(low, "LOW_STOCK"));
        assertEquals(0, inventory("in").path("totalElements").intValue());

        setStock(0);
        JsonNode out = inventory("out");
        assertTrue(hasStatus(out, "OUT_OF_STOCK"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadOrChangeAdminInventory() throws Exception {
        mockMvc.perform(get("/api/admin/inventory")).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/inventory/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adjustment\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedInventoryWriteIsRejected() throws Exception {
        mockMvc.perform(patch("/api/admin/inventory/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adjustment\":1}"))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode adjust(long id, int adjustment) throws Exception {
        String body = mockMvc.perform(patch("/api/admin/inventory/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adjustment\":" + adjustment + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private void setStock(int stock) throws Exception {
        mockMvc.perform(patch("/api/admin/inventory/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":" + stock + "}"))
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
    }

    private JsonNode inventory(String filter) throws Exception {
        String body = mockMvc.perform(get("/api/admin/inventory").param("q", "SI-FU-0001").param("filter", filter))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private boolean hasStatus(JsonNode result, String status) {
        for (JsonNode row : result.path("content")) if (status.equals(row.path("status").asText())) return true;
        return false;
    }
}
