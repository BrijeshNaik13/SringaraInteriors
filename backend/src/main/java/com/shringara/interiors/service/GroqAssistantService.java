package com.shringara.interiors.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.shringara.interiors.dto.AssistantChatRequest;
import com.shringara.interiors.dto.AssistantChatResponse;
import com.shringara.interiors.dto.ProductResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient.Builder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class GroqAssistantService {
    private static final Logger log = LoggerFactory.getLogger(GroqAssistantService.class);
    private static final int PRODUCT_LIMIT = 8;
    private static final Pattern PRICE_CEILING = Pattern.compile("(?i)(?:under|below|less than|up to|maximum|max)\\s*(?:\\p{Sc}\\s*)?([\\d,]+)|\\p{Sc}\\s*([\\d,]+)");
    private static final Pattern WORD = Pattern.compile("[\\p{L}]{3,}");
    private static final Set<String> STOP_WORDS = Set.of("the", "and", "for", "with", "what", "which", "this", "that", "are", "used", "use", "show", "suggest", "recommend", "some", "please", "under", "below", "less", "than", "maximum", "max", "up", "to", "from", "into", "have", "want", "need", "find", "tell", "about", "price", "cost", "room", "home", "modern", "style", "ideas", "idea", "product", "products", "cheapest", "cheaper", "cheap", "lowest", "low", "affordable", "available", "availability", "in", "stock", "instock");
    private static final Set<String> CATALOG_TERMS = Set.of("product", "products", "furniture", "chair", "sofa", "couch", "table", "desk", "bed", "lamp", "light", "lighting", "decor", "decoration", "room", "bedroom", "living", "wall", "mirror", "rug", "carpet", "cushion", "vase", "bookshelf", "shelf", "console", "material", "materials", "dimension", "dimensions", "size", "stock", "available", "collection", "price", "cost", "under", "below", "design", "interior", "interiors", "home", "₹");

    private final ProductService products;
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String model;

    public GroqAssistantService(ProductService products, Builder builder, ObjectMapper mapper,
            @Value("${app.groq.api-key:}") String apiKey,
            @Value("${app.groq.endpoint:https://api.groq.com/openai/v1/chat/completions}") String endpoint,
            @Value("${app.groq.model:openai/gpt-oss-20b}") String model) {
        this.products = products;
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.model = model;
        this.client = builder.baseUrl(endpoint).defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE).build();
    }

    public AssistantChatResponse chat(AssistantChatRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The AI assistant is not configured. Add GROQ_API_KEY to backend/.env and restart the backend.");
        }
        String message = request.message().trim();
        boolean catalogQuestion = isCatalogQuestion(message);
        List<ProductResponse> catalog = catalogQuestion ? findProducts(message) : List.of();

        List<Map<String, String>> chatMessages = new ArrayList<>();
        chatMessages.add(Map.of("role", "system", "content", systemPrompt(catalogQuestion, catalog)));
        if (request.history() != null) {
            request.history().stream().filter(turn -> "user".equals(turn.role()) || "assistant".equals(turn.role()))
                    .limit(6).forEach(turn -> chatMessages.add(Map.of("role", turn.role(), "content", turn.content())));
        }
        chatMessages.add(Map.of("role", "user", "content", message));

        try {
            JsonNode payload = client.post()
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(Map.of("model", model, "messages", chatMessages, "temperature", 0.5, "max_completion_tokens", 512))
                    .retrieve().body(JsonNode.class);
            String reply = extractReply(payload);
            if (reply == null || reply.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI provider returned an empty answer. Please try again.");
            }
            return new AssistantChatResponse(reply.trim());
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            throw mapProviderError(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            if (hasTimeoutCause(exception)) {
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "The AI assistant took too long to respond. Please try again.");
            }
            log.warn("Groq connection failed: exceptionType={}", exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not connect to the AI assistant. Check the connection and try again.");
        } catch (RestClientException exception) {
            log.warn("Groq response could not be read: exceptionType={}", exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI provider returned an unreadable response. Please try again.");
        }
    }

    private String extractReply(JsonNode payload) {
        if (payload == null) return null;
        JsonNode choices = payload.path("choices");
        if (!choices.isArray() || choices.isEmpty()) return null;
        JsonNode message = choices.path(0).path("message");
        JsonNode content = message.path("content");
        if (content.isString()) return content.asString();
        if (content.isArray()) {
            StringBuilder text = new StringBuilder();
            for (JsonNode part : content) {
                JsonNode textPart = part.path("text");
                if (textPart.isString()) text.append(textPart.asString());
            }
            return text.toString();
        }
        return null;
    }

    private ResponseStatusException mapProviderError(int status) {
        if (status == 401 || status == 403) {
            log.warn("Groq rejected the configured credentials or access: status={}", status);
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The AI provider rejected its credentials or access. Check the backend GROQ_API_KEY configuration.");
        }
        if (status == 429) {
            return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "The AI provider is at its current request limit. Please wait a minute and try again.");
        }
        if (status == 400) {
            log.warn("Groq rejected the chat request: status=400 model={}", model);
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI provider rejected the request. Check the model and chat request settings.");
        }
        if (status == 404) {
            log.warn("Groq could not find the configured model: status=404 model={}", model);
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI provider did not recognize the configured model. Check the model ID in the backend configuration.");
        }
        log.warn("Groq request failed: status={}", status);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI provider is temporarily unavailable. Please try again.");
    }

    private boolean hasTimeoutCause(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.net.SocketTimeoutException || cause instanceof java.net.http.HttpTimeoutException) return true;
        }
        return false;
    }

    private boolean isCatalogQuestion(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);
        return CATALOG_TERMS.stream().anyMatch(normalized::contains) || PRICE_CEILING.matcher(message).find();
    }

    private List<ProductResponse> findProducts(String message) {
        BigDecimal maxPrice = parsePriceCeiling(message);
        boolean cheapest = isCheapestRequest(message);
        List<ProductResponse> activeInStock = products.list(null, null, null, maxPrice, true, null, null, cheapest ? "price-low" : "featured");
        Set<String> terms = searchTerms(message);
        Comparator<Map.Entry<ProductResponse, Integer>> ranking = Comparator.<Map.Entry<ProductResponse, Integer>>comparingInt(Map.Entry::getValue).reversed();
        ranking = cheapest
                ? ranking.thenComparing(entry -> entry.getKey().price())
                : ranking.thenComparing(entry -> entry.getKey().isFeatured(), Comparator.reverseOrder());
        return activeInStock.stream()
                .map(product -> Map.entry(product, relevance(product, terms)))
                .filter(scored -> terms.isEmpty() || scored.getValue() > 0)
                .sorted(ranking)
                .limit(PRODUCT_LIMIT)
                .map(Map.Entry::getKey)
                .toList();
    }

    private BigDecimal parsePriceCeiling(String message) {
        Matcher matcher = PRICE_CEILING.matcher(message);
        if (!matcher.find()) return null;
        String amount = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
        try { return new BigDecimal(amount.replace(",", "")); }
        catch (NumberFormatException exception) { return null; }
    }

    private boolean isCheapestRequest(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);
        return normalized.contains("cheapest") || normalized.contains("cheaper")
                || normalized.contains("lowest price") || normalized.contains("low price")
                || normalized.contains("most affordable") || normalized.contains("least expensive");
    }

    private Set<String> searchTerms(String message) {
        Matcher matcher = WORD.matcher(message.toLowerCase(Locale.ROOT));
        java.util.LinkedHashSet<String> terms = new java.util.LinkedHashSet<>();
        while (matcher.find()) {
            String term = matcher.group();
            if (!STOP_WORDS.contains(term)) terms.add(term);
        }
        return Set.copyOf(terms);
    }

    private int relevance(ProductResponse product, Set<String> terms) {
        String name = safe(product.name()).toLowerCase(Locale.ROOT);
        String category = safe(product.category()).toLowerCase(Locale.ROOT);
        String details = (safe(product.description()) + " " + safe(product.material()) + " " + safe(product.dimensions())).toLowerCase(Locale.ROOT);
        int score = 0;
        for (String term : terms) {
            if (name.contains(term)) score += 5;
            if (category.contains(term)) score += 4;
            if (details.contains(term)) score += 2;
        }
        return score;
    }

    private String safe(String value) { return value == null ? "" : value; }

    private String systemPrompt(boolean catalogQuestion, List<ProductResponse> products) {
        if (!catalogQuestion) {
            return "You are the friendly Shringara Interiors shopping and home-decoration assistant. " +
                    "Answer greetings and brief conversational questions naturally. If asked what you can do, explain that you help discover furniture, lighting, home decor, and interior design ideas. " +
                    "For unrelated topics, politely say you focus on home decor and guide the conversation back. " +
                    "Do not claim product availability, prices, or product-specific details unless catalog data is supplied.";
        }
        return "You are the Shringara Interiors product and decor assistant. Give concise, useful recommendations. " +
                "Use only the supplied active, in-stock products for product names, prices, availability, materials, descriptions, and dimensions. " +
                "Use exact product names and values as supplied; do not alter spelling, repeat characters, or invent a product or price. " +
                "If the supplied list is non-empty, never say that no products are available. If it is empty, say so plainly and offer to try another search. " +
                "For product recommendations, show a brief explanation followed by a Markdown table with columns ID, Product, Price, Category, Material, and Link. Include the exact catalog ID and /product/{id} link. Preserve the supplied order, especially when products are sorted by price. " +
                "When asked for a product attribute such as material or dimensions, answer with the exact value from the catalog. If multiple products match a generic item such as 'this chair', list each matching product and its exact requested attribute before asking which one the customer means. Do not ask for clarification before sharing catalog details already available. " +
                "For decoration advice, you may suggest ideas but distinguish them from items available in the store. Link listed products as /product/{id}. " +
                "Matching active, in-stock catalog products: " + serializeProducts(products);
    }

    private String serializeProducts(List<ProductResponse> products) {
        try {
            List<Map<String, Object>> compact = products.stream().map(product -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", product.id()); row.put("name", product.name()); row.put("category", product.category());
                row.put("description", product.description()); row.put("price", product.price()); row.put("stock", product.stock());
                row.put("material", product.material()); row.put("dimensions", product.dimensions()); row.put("care", product.careInstructions());
                row.put("image", product.images() == null || product.images().isEmpty() ? null : product.images().get(0));
                return row;
            }).toList();
            return mapper.writeValueAsString(compact);
        } catch (Exception exception) {
            log.warn("Unable to serialize catalog context: exceptionType={}", exception.getClass().getSimpleName());
            return "[]";
        }
    }
}
