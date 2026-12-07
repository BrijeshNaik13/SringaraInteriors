package com.shringara.interiors.controller;
import com.shringara.interiors.dto.*;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.CouponService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
@RestController
public class CouponController {
    private final CouponService coupons;
    public CouponController(CouponService coupons) { this.coupons=coupons; }
    @PostMapping("/api/coupons/validate") public CouponValidationResponse validate(@AuthenticationPrincipal User user,@Valid @RequestBody CouponValidationRequest body) { return coupons.validate(user.getId(),body.code(),body.items()); }
    @GetMapping("/api/admin/coupons") public List<Map<String,Object>> list(@RequestParam(required=false) String q,@RequestParam(required=false) String status) { return coupons.list(q,status); }
    @GetMapping("/api/admin/coupons/{id}") public Map<String,Object> get(@PathVariable Long id) { return coupons.get(id); }
    @PostMapping("/api/admin/coupons") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> create(@Valid @RequestBody CouponWriteRequest body) { return coupons.create(body); }
    @PutMapping("/api/admin/coupons/{id}") public Map<String,Object> update(@PathVariable Long id,@Valid @RequestBody CouponWriteRequest body) { return coupons.update(id,body); }
    @DeleteMapping("/api/admin/coupons/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { coupons.delete(id); }
    @GetMapping("/api/admin/coupons/{id}/usage") public List<Map<String,Object>> usage(@PathVariable Long id) { return coupons.usage(id); }
}
