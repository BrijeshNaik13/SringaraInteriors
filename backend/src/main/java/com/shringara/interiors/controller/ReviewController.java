package com.shringara.interiors.controller;
import com.shringara.interiors.dto.ReviewStatusRequest;
import com.shringara.interiors.dto.ReviewWriteRequest;
import com.shringara.interiors.entity.ReviewStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.ProductReviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
@RestController
public class ReviewController {
    private final ProductReviewService reviews;
    public ReviewController(ProductReviewService reviews) { this.reviews=reviews; }
    @GetMapping("/api/products/{productId}/reviews") public Map<String,Object> publicReviews(@PathVariable Long productId) { return reviews.publicReviews(productId); }
    @PostMapping("/api/products/{productId}/reviews") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> create(@AuthenticationPrincipal User user,@PathVariable Long productId,@Valid @RequestBody ReviewWriteRequest body) { return reviews.create(user,productId,body); }
    @PutMapping("/api/reviews/{id}") public Map<String,Object> update(@AuthenticationPrincipal User user,@PathVariable Long id,@Valid @RequestBody ReviewWriteRequest body) { return reviews.update(user,id,body); }
    @DeleteMapping("/api/reviews/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteOwn(@AuthenticationPrincipal User user,@PathVariable Long id) { reviews.deleteOwn(user,id); }
    @GetMapping("/api/admin/reviews") public List<Map<String,Object>> admin(@RequestParam(required=false) String q,@RequestParam(required=false) Integer rating,@RequestParam(required=false) ReviewStatus status) { return reviews.adminList(q,rating,status); }
    @PatchMapping("/api/admin/reviews/{id}/status") public Map<String,Object> moderate(@PathVariable Long id,@Valid @RequestBody ReviewStatusRequest body) { return reviews.moderate(id,body.status()); }
    @DeleteMapping("/api/admin/reviews/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { reviews.delete(id); }
}
