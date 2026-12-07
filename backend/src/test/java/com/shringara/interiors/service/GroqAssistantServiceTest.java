package com.shringara.interiors.service;

import tools.jackson.databind.ObjectMapper;
import com.shringara.interiors.dto.AssistantChatRequest;
import com.shringara.interiors.dto.ProductResponse;
import com.shringara.interiors.entity.ProductStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GroqAssistantServiceTest {
    private static final String ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    private static final String API_KEY = "test-secret-key";

    @Test
    void sendsBearerAuthenticationAndPriceFilteredCatalogToGroq() {
        ProductService products = mock(ProductService.class);
        ProductResponse lamp = product(10L, "Meera Table Lamp", "Lighting", "8900.00", "Ceramic, cotton");
        when(products.list(isNull(), isNull(), isNull(), eq(new BigDecimal("10000")), eq(true), isNull(), isNull(), eq("featured")))
                .thenReturn(List.of(lamp));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + API_KEY))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("openai/gpt-oss-20b"),
                        org.hamcrest.Matchers.containsString("Meera Table Lamp"),
                        org.hamcrest.Matchers.containsString("8900.00"))))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"The Meera Table Lamp costs ₹8,900.\"}}]}", MediaType.APPLICATION_JSON));

        GroqAssistantService service = service(products, builder);
        assertEquals("The Meera Table Lamp costs ₹8,900.", service.chat(new AssistantChatRequest("Show me lighting under ₹10,000", List.of())).reply());
        verify(products).list(null, null, null, new BigDecimal("10000"), true, null, null, "featured");
        server.verify();
    }

    @Test
    void recognizesRupeePriceCeilingsAndSendsOnlyMatchingInStockCatalog() {
        ProductService products = mock(ProductService.class);
        ProductResponse lamp = product(10L, "Meera Table Lamp", "Lighting", "8900.00", "Ceramic, cotton");
        when(products.list(isNull(), isNull(), isNull(), eq(new BigDecimal("50000")), eq(true), isNull(), isNull(), eq("featured")))
                .thenReturn(List.of(lamp));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Meera Table Lamp"),
                        org.hamcrest.Matchers.containsString("8900.00"))))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"Meera Table Lamp — ₹8,900.\"}}]}", MediaType.APPLICATION_JSON));

        GroqAssistantService service = service(products, builder);
        assertTrue(service.chat(new AssistantChatRequest("Show me products under " + (char) 0x20B9 + "50,000", List.of())).reply().contains("Meera Table Lamp"));
        verify(products).list(null, null, null, new BigDecimal("50000"), true, null, null, "featured");
        server.verify();
    }

    @Test
    void cheapestAvailableProductsAreNotFilteredAsIrrelevantAndStayPriceSorted() {
        ProductService products = mock(ProductService.class);
        ProductResponse cheapest = product(15L, "Diya Decorative Bowl", "Decor", "3200.00", "Ceramic");
        ProductResponse next = product(2L, "Noor Ceramic Vase", "Decor", "4200.00", "Ceramic");
        when(products.list(isNull(), isNull(), isNull(), isNull(), eq(true), isNull(), isNull(), eq("price-low")))
                .thenReturn(List.of(cheapest, next));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Diya Decorative Bowl"),
                        org.hamcrest.Matchers.containsString("Noor Ceramic Vase"))))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"Here are the lowest priced items.\"}}]}", MediaType.APPLICATION_JSON));

        service(products, builder).chat(new AssistantChatRequest("Show me the cheapest products available", List.of()));
        verify(products).list(null, null, null, null, true, null, null, "price-low");
        server.verify();
    }

    @Test
    void answersGreetingsWithoutQueryingTheProductDatabase() {
        ProductService products = mock(ProductService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Answer greetings"),
                        org.hamcrest.Matchers.containsString("Hello"))))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"Hello! Welcome to Shringara Interiors. How can I help you today?\"}}]}", MediaType.APPLICATION_JSON));

        GroqAssistantService service = service(products, builder);
        assertEquals("Hello! Welcome to Shringara Interiors. How can I help you today?", service.chat(new AssistantChatRequest("Hello", List.of())).reply());
        verifyNoInteractions(products);
        server.verify();
    }

    @Test
    void returnsSafeConfigurationErrorWhenGroqRejectsCredentials() {
        ProductService products = mock(ProductService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"invalid api key\"}}"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service(products, builder).chat(new AssistantChatRequest("Hello", List.of())));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        assertTrue(error.getReason().contains("GROQ_API_KEY"));
        assertFalse(error.getReason().contains(API_KEY));
        server.verify();
    }

    @Test
    void rejectsEmptyProviderContentInsteadOfReturningBlankReply() {
        ProductService products = mock(ProductService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\" \"}}]}", MediaType.APPLICATION_JSON));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service(products, builder).chat(new AssistantChatRequest("Hello", List.of())));
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertTrue(error.getReason().contains("empty answer"));
        server.verify();
    }

    @Test
    void mapsGroqRateLimitToAHelpful429Response() {
        ResponseStatusException error = providerError(HttpStatus.TOO_MANY_REQUESTS);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatusCode());
        assertTrue(error.getReason().contains("request limit"));
    }

    @Test
    void explainsWhenGroqDoesNotRecognizeTheConfiguredModel() {
        ResponseStatusException error = providerError(HttpStatus.NOT_FOUND);
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertTrue(error.getReason().contains("model"));
    }

    private GroqAssistantService service(ProductService products, RestClient.Builder builder) {
        return new GroqAssistantService(products, builder, new ObjectMapper(), API_KEY, ENDPOINT, "openai/gpt-oss-20b");
    }

    private ResponseStatusException providerError(HttpStatus providerStatus) {
        ProductService products = mock(ProductService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(providerStatus)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"provider detail\"}}"));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service(products, builder).chat(new AssistantChatRequest("Hello", List.of())));
        server.verify();
        return error;
    }

    private ProductResponse product(Long id, String name, String category, String price, String material) {
        return new ProductResponse(id, "SKU" + id, name, 1L, category, "A useful home lighting piece.",
                new BigDecimal(price), new BigDecimal("4.8"), 5, List.of("/images/item.jpg"), material,
                "28 x 28 x 46 cm", "Dust clean", false, true, ProductStatus.ACTIVE);
    }
}
