package com.shringara.interiors.controller;

import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminProductUpdateIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ProductRepository products;
    @Autowired EntityManager entityManager;
    @Autowired ObjectMapper objectMapper;

    @Test
    @WithMockUser(roles = "ADMIN")
    void updatingProductOneNameKeepsItsSkuCategoryStockAndExistingImages() throws Exception {
        Product before = products.findById(1L).orElseThrow();
        Long categoryId = before.getCategory().getId();
        int stock = before.getStock();
        String sku = before.getSku();
        List<String> images = before.getImages().stream().map(image -> image.getImageUrl()).toList();
        ProductWriteRequest request = new ProductWriteRequest(categoryId, sku, "TEST-ARIA-EDIT-999",
                before.getDescription(), before.getPrice(), stock, before.getRating(), before.getMaterial(),
                before.getDimensions(), before.getCareInstructions(), before.isNew(), before.isFeatured(),
                images, before.getStatus());

        String responseBody = mockMvc.perform(put("/api/admin/products/1")
                        .contentType("application/json").content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode response = objectMapper.readTree(responseBody);
        assertEquals("TEST-ARIA-EDIT-999", response.path("name").asText());
        assertEquals(sku, response.path("sku").asText());
        assertEquals(categoryId, response.path("categoryId").longValue());
        assertEquals(stock, response.path("stock").intValue());
        List<String> responseImages = new ArrayList<>();
        response.path("images").forEach(image -> responseImages.add(image.asText()));
        assertEquals(images.size(), responseImages.size());
        assertTrue(responseImages.containsAll(images));

        entityManager.flush();
        entityManager.clear();
        Product after = products.findById(1L).orElseThrow();
        assertEquals("TEST-ARIA-EDIT-999", after.getName());
        assertEquals(sku, after.getSku());
        assertEquals(categoryId, after.getCategory().getId());
        assertEquals(stock, after.getStock());
        assertEquals(images.size(), after.getImages().size());
        assertTrue(after.getImages().stream().map(image -> image.getImageUrl()).toList().containsAll(images));
    }
}
