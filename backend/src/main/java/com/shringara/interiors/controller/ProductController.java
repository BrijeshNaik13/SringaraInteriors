package com.shringara.interiors.controller;

import com.shringara.interiors.dto.ProductResponse;
import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.math.BigDecimal;
import com.shringara.interiors.entity.ProductStatus;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService productService;
    public ProductController(ProductService productService) { this.productService = productService; }
    @GetMapping public List<ProductResponse> list(@RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "false") boolean includeDescendants,
            @RequestParam(required = false) String q, @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice, @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean featured, @RequestParam(required = false) Boolean newOnly,
            @RequestParam(required = false) String sort) { return productService.list(categoryId, includeDescendants, q, minPrice, maxPrice, inStock, featured, newOnly, sort); }
    @GetMapping("/search") public List<ProductResponse> search(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId) { return productService.list(categoryId, q, null, null, null, null, null, "featured"); }
    @GetMapping("/category/{categoryId}") public List<ProductResponse> byCategory(@PathVariable Long categoryId) { return productService.list(categoryId, null, null, null, null, null, null, "featured"); }
    @GetMapping("/{id}") public ProductResponse get(@PathVariable Long id) { return productService.get(id); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public ProductResponse create(@Valid @RequestBody ProductWriteRequest request) { return productService.create(request); }
    @PutMapping("/{id}") public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductWriteRequest request) { return productService.update(id, request); }
    @PatchMapping("/{id}/status") public ProductResponse status(@PathVariable Long id, @Valid @RequestBody StatusRequest request) { return productService.changeStatus(id, request.status()); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { productService.delete(id); }
    public record StatusRequest(@jakarta.validation.constraints.NotNull ProductStatus status) {}
}
