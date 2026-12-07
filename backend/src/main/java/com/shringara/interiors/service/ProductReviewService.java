package com.shringara.interiors.service;

import com.shringara.interiors.dto.ReviewWriteRequest;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.ProductRepository;
import com.shringara.interiors.repository.ProductReviewRepository;
import com.shringara.interiors.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class ProductReviewService {
    private final ProductReviewRepository reviews; private final ProductRepository products; private final UserRepository users;
    public ProductReviewService(ProductReviewRepository reviews,ProductRepository products,UserRepository users) { this.reviews=reviews;this.products=products;this.users=users; }
    public Map<String,Object> publicReviews(Long productId) {
        if(!products.existsById(productId)) throw new EntityNotFoundException("Product not found.");
        List<Map<String,Object>> rows=reviews.findAllByProductIdAndStatusOrderByCreatedAtDesc(productId,ReviewStatus.APPROVED).stream().map(this::view).toList();
        BigDecimal avg=reviews.averageRating(productId,ReviewStatus.APPROVED);
        return Map.of("productId",productId,"averageRating",avg==null?BigDecimal.ZERO:avg,"count",rows.size(),"reviews",rows);
    }
    public List<Map<String,Object>> adminList(String q,Integer rating,ReviewStatus status) {
        return (status==null?reviews.findAllByOrderByCreatedAtDesc():reviews.findAllByStatusOrderByCreatedAtDesc(status)).stream()
                .filter(r->rating==null||r.getRating()==rating)
                .filter(r->q==null||q.isBlank()||r.getProduct().getName().toLowerCase().contains(q.trim().toLowerCase())||r.getUser().getUsername().toLowerCase().contains(q.trim().toLowerCase())||r.getText().toLowerCase().contains(q.trim().toLowerCase()))
                .map(this::view).toList();
    }
    @Transactional public Map<String,Object> create(User user,Long productId,ReviewWriteRequest body) {
        requireCustomer(user);
        Product product=products.findByIdAndStatusAndCategoryActiveTrue(productId,ProductStatus.ACTIVE).orElseThrow(()->new EntityNotFoundException("Product not found."));
        if(!reviews.hasPurchasedAndPaid(user.getId(),productId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"You can review a product after a successful purchase.");
        if(reviews.existsByUserIdAndProductId(user.getId(),productId)) throw new ResponseStatusException(HttpStatus.CONFLICT,"You have already reviewed this product.");
        return view(reviews.save(new ProductReview(user,product,body.rating(),body.text().trim())));
    }
    @Transactional public Map<String,Object> update(User user,Long id,ReviewWriteRequest body) {
        requireCustomer(user); ProductReview r=reviews.findByIdAndUserId(id,user.getId()).orElseThrow(()->new EntityNotFoundException("Review not found."));
        if(!reviews.hasPurchasedAndPaid(user.getId(),r.getProduct().getId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"A successful purchase is required to review this product.");
        r.update(body.rating(),body.text().trim());refreshRating(r.getProduct());return view(r);
    }
    @Transactional public void deleteOwn(User user,Long id) { requireCustomer(user);ProductReview r=reviews.findByIdAndUserId(id,user.getId()).orElseThrow(()->new EntityNotFoundException("Review not found."));Product p=r.getProduct();reviews.delete(r);reviews.flush();refreshRating(p); }
    @Transactional public Map<String,Object> moderate(Long id,ReviewStatus status) { ProductReview r=reviews.findById(id).orElseThrow(()->new EntityNotFoundException("Review not found."));r.setStatus(status);refreshRating(r.getProduct());return view(r); }
    @Transactional public void delete(Long id) { ProductReview r=reviews.findById(id).orElseThrow(()->new EntityNotFoundException("Review not found."));Product p=r.getProduct();reviews.delete(r);reviews.flush();refreshRating(p); }
    private void refreshRating(Product product) { product.updateRating(reviews.averageRating(product.getId(),ReviewStatus.APPROVED)); }
    private void requireCustomer(User user) { if(user.getRole()!=UserRole.CUSTOMER) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only customer accounts can submit reviews."); }
    private Map<String,Object> view(ProductReview r) { Map<String,Object> m=new LinkedHashMap<>();m.put("id",r.getId());m.put("productId",r.getProduct().getId());m.put("productName",r.getProduct().getName());m.put("customerName",r.getUser().getUsername());m.put("rating",r.getRating());m.put("text",r.getText());m.put("status",r.getStatus());m.put("createdAt",r.getCreatedAt());return m; }
}
