package com.shringara.interiors.service;

import com.shringara.interiors.dto.ProductResponse;
import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.OrderItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Service
public class ProductService {
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final OrderItemRepository orderItems;
    public ProductService(ProductRepository products, CategoryRepository categories, OrderItemRepository orderItems) { this.products = products; this.categories = categories; this.orderItems=orderItems; }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(Long categoryId, String query, BigDecimal minPrice, BigDecimal maxPrice,
                                      Boolean inStock, Boolean featured, Boolean newOnly, String sort) {
        return list(categoryId, false, query, minPrice, maxPrice, inStock, featured, newOnly, sort);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(Long categoryId, boolean includeDescendants, String query,
                                      BigDecimal minPrice, BigDecimal maxPrice, Boolean inStock,
                                      Boolean featured, Boolean newOnly, String sort) {
        String normalizedQuery = blankToNull(query);
        List<Product> rows;
        if (categoryId != null && includeDescendants) {
            List<Long> categoryIds = activeSubtreeIds(categoryId);
            if (categoryIds.isEmpty()) return List.of();
            rows = products.searchByCategoryIds(categoryIds, ProductStatus.ACTIVE, normalizedQuery,
                    minPrice, maxPrice, inStock, featured, newOnly);
        } else {
            rows = products.search(ProductStatus.ACTIVE, categoryId, normalizedQuery, minPrice,
                    maxPrice, inStock, featured, newOnly);
        }
        Comparator<Product> order = switch (sort == null ? "featured" : sort) {
            case "newest" -> Comparator.comparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
            case "price-low" -> Comparator.comparing(Product::getPrice);
            case "price-high" -> Comparator.comparing(Product::getPrice).reversed();
            case "rating" -> Comparator.comparing(Product::getRating).reversed();
            default -> Comparator.comparing(Product::isFeatured).reversed().thenComparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        };
        rows.sort(order);
        return rows.stream().map(this::view).toList();
    }

    private List<Long> activeSubtreeIds(Long rootId) {
        List<Category> activeCategories = categories.findAllByActiveTrueOrderByNameAsc();
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        Set<Long> activeIds = new LinkedHashSet<>();
        for (Category category : activeCategories) {
            Long id = category.getId();
            activeIds.add(id);
            Category parent = category.getParentCategory();
            if (parent != null) childrenByParent.computeIfAbsent(parent.getId(), ignored -> new ArrayList<>()).add(id);
        }
        if (!activeIds.contains(rootId)) return List.of();

        LinkedHashSet<Long> subtree = new LinkedHashSet<>();
        ArrayDeque<Long> pending = new ArrayDeque<>();
        pending.add(rootId);
        while (!pending.isEmpty()) {
            Long id = pending.removeFirst();
            if (!subtree.add(id)) continue;
            pending.addAll(childrenByParent.getOrDefault(id, List.of()));
        }
        return List.copyOf(subtree);
    }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    @Transactional(readOnly = true)
    public ProductResponse get(Long id) { return products.findByIdAndStatusAndCategoryActiveTrue(id, ProductStatus.ACTIVE).map(this::view).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found.")); }
    @Transactional
    public ProductResponse create(ProductWriteRequest request) {
        String sku = request.sku().trim();
        if (products.existsBySkuIgnoreCase(sku)) throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is already in use.");
        Category category = categories.findById(request.categoryId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found."));
        if (!category.isActive()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an active category.");
        Product product = new Product(category, sku, request.name().trim(), request.description(), request.price(), request.rating(), request.stock(), request.material().trim(), request.dimensions().trim(), request.careInstructions().trim(), request.isNew(), request.isFeatured());
        product.replaceImages(request.images());
        if (request.status() != null) product.update(category, product.getSku(), product.getName(), product.getDescription(), product.getPrice(), product.getRating(), product.getStock(), product.getMaterial(), product.getDimensions(), product.getCareInstructions(), product.isNew(), product.isFeatured(), request.status());
        return view(products.save(product));
    }
    @Transactional
    public ProductResponse update(Long id, ProductWriteRequest request) {
        Product product = products.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found."));
        String sku = request.sku().trim();
        if (products.existsBySkuIgnoreCaseAndIdNot(sku, id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU is already in use.");
        Category category = categories.findById(request.categoryId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found."));
        product.update(category, sku, request.name().trim(), request.description(), request.price(), request.rating(), product.getStock(), request.material().trim(), request.dimensions().trim(), request.careInstructions().trim(), request.isNew(), request.isFeatured(), request.status() == null ? product.getStatus() : request.status());
        if (request.images() != null) product.replaceImages(request.images());
        return view(product);
    }
    @Transactional(readOnly = true)
    public ProductResponse adminGet(Long id) {
        return products.findById(id).map(this::view).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found."));
    }
    @Transactional
    public ProductResponse changeStatus(Long id, ProductStatus status) {
        Product product=products.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found."));
        product.update(product.getCategory(),product.getSku(),product.getName(),product.getDescription(),product.getPrice(),product.getRating(),product.getStock(),product.getMaterial(),product.getDimensions(),product.getCareInstructions(),product.isNew(),product.isFeatured(),status);
        return view(product);
    }
    @Transactional
    public void delete(Long id) {
        if (!products.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found.");
        if (products.isReferencedByCart(id) || orderItems.existsByProductId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This product is referenced by a cart or order history. Deactivate it instead of deleting it.");
        }
        products.deleteById(id);
    }
    private ProductResponse view(Product product) {
        List<String> imageUrls = product.getImages().stream().sorted((a,b) -> Boolean.compare(b.isPrimary(), a.isPrimary())).map(i -> i.getImageUrl()).toList();
        return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getCategory().getId(), product.getCategory().getName(), product.getDescription(), product.getPrice(), product.getRating(), product.getStock(), imageUrls, product.getMaterial(), product.getDimensions(), product.getCareInstructions(), product.isNew(), product.isFeatured(), product.getStatus());
    }
}
