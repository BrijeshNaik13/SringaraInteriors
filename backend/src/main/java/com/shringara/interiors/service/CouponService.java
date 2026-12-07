package com.shringara.interiors.service;

import com.shringara.interiors.dto.CartLineRequest;
import com.shringara.interiors.dto.CouponValidationResponse;
import com.shringara.interiors.dto.CouponWriteRequest;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class CouponService {
    private static final ZoneId BUSINESS_ZONE=ZoneId.of("Asia/Kolkata");
    private static final BigDecimal FREE_DELIVERY=new BigDecimal("5000.00");
    private static final BigDecimal DELIVERY=new BigDecimal("350.00");
    private final CouponRepository coupons; private final CouponRedemptionRepository redemptions; private final ProductRepository products;
    public CouponService(CouponRepository coupons,CouponRedemptionRepository redemptions,ProductRepository products) { this.coupons=coupons;this.redemptions=redemptions;this.products=products; }

    public CouponValidationResponse validate(Long userId,String code,List<CartLineRequest> lines) {
        Basket basket=basket(lines);
        BigDecimal discount=preview(code,userId,basket.subtotal());
        Coupon coupon=coupons.findByCodeIgnoreCase(code.trim()).orElseThrow(()->invalid("This coupon code is not valid."));
        return response(coupon.getCode(),basket.subtotal(),basket.delivery(),discount);
    }

    public BigDecimal preview(String code,Long userId,BigDecimal subtotal) {
        Coupon coupon=requireUsable(code,userId,subtotal,null);
        return discount(coupon,subtotal);
    }

    @Transactional
    public BigDecimal reserve(Long userId,String code,Long paymentId,BigDecimal subtotal) {
        if(code==null||code.isBlank()) return BigDecimal.ZERO.setScale(2);
        Coupon coupon=coupons.findByCodeForUpdate(code.trim()).orElseThrow(()->invalid("This coupon code is not valid."));
        requireUsable(coupon,userId,subtotal,paymentId);
        BigDecimal discount=discount(coupon,subtotal);
        redemptions.saveAndFlush(new CouponRedemption(coupon,userId,paymentId,discount,Instant.now().plusSeconds(1200)));
        return discount;
    }

    @Transactional public void redeem(Long paymentId) { redemptions.findByPaymentId(paymentId).ifPresent(CouponRedemption::redeem); }
    @Transactional public void attachOrder(Long paymentId,Long orderId) { redemptions.findByPaymentId(paymentId).ifPresent(r->r.attachOrder(orderId)); }
    @Transactional public void release(Long paymentId) { redemptions.findByPaymentId(paymentId).ifPresent(CouponRedemption::release); }

    public List<Map<String,Object>> list(String q,String status) {
        return coupons.findAll().stream().filter(c->q==null||q.isBlank()||c.getCode().toLowerCase().contains(q.trim().toLowerCase())||c.getDescription().toLowerCase().contains(q.trim().toLowerCase()))
                .filter(c->status==null||status.isBlank()||("ACTIVE".equalsIgnoreCase(status)==c.isActive()))
                .sorted(Comparator.comparing(Coupon::getCreatedAt,Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::view).toList();
    }
    public Map<String,Object> get(Long id) { return view(coupons.findById(id).orElseThrow(()->new EntityNotFoundException("Coupon not found."))); }
    @Transactional public Map<String,Object> create(CouponWriteRequest body) { validateWrite(body); Coupon c=coupons.save(new Coupon(normalize(body.code()),body.description().trim(),body.discountType(),body.discountValue(),body.minimumOrderAmount(),body.maximumDiscountAmount(),body.startsOn(),body.expiresOn(),body.usageLimit(),body.perCustomerLimit(),body.active()));return view(c); }
    @Transactional public Map<String,Object> update(Long id,CouponWriteRequest body) { validateWrite(body);Coupon c=coupons.findById(id).orElseThrow(()->new EntityNotFoundException("Coupon not found."));c.update(normalize(body.code()),body.description().trim(),body.discountType(),body.discountValue(),body.minimumOrderAmount(),body.maximumDiscountAmount(),body.startsOn(),body.expiresOn(),body.usageLimit(),body.perCustomerLimit(),body.active());return view(c); }
    @Transactional public void delete(Long id) { Coupon c=coupons.findById(id).orElseThrow(()->new EntityNotFoundException("Coupon not found.")); if(redemptions.countByCouponIdAndStatus(id,CouponRedemptionStatus.REDEEMED)>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"This coupon has redemption history. Deactivate it to preserve audit records."); coupons.delete(c); }
    public List<Map<String,Object>> usage(Long id) { if(!coupons.existsById(id)) throw new EntityNotFoundException("Coupon not found.");return redemptions.findAllByCouponIdOrderByCreatedAtDesc(id).stream().map(r->Map.<String,Object>of("id",r.getId(),"userId",r.getUserId(),"paymentId",r.getPaymentId(),"orderId",r.getOrderId()==null?0:r.getOrderId(),"discount",r.getDiscountAmount(),"status",r.getStatus(),"createdAt",r.getCreatedAt())).toList(); }

    private Coupon requireUsable(String code,Long userId,BigDecimal subtotal,Long paymentId) {
        if(code==null||code.isBlank()) throw invalid("Enter a coupon code.");
        Coupon coupon=coupons.findByCodeIgnoreCase(code.trim()).orElseThrow(()->invalid("This coupon code is not valid."));
        return requireUsable(coupon,userId,subtotal,paymentId);
    }
    private Coupon requireUsable(Coupon coupon,Long userId,BigDecimal subtotal,Long paymentId) {
        LocalDate today=LocalDate.now(BUSINESS_ZONE);
        if(!coupon.isActive()) throw invalid("This coupon is inactive.");
        if(today.isBefore(coupon.getStartsOn())||today.isAfter(coupon.getExpiresOn())) throw invalid("This coupon is not valid today.");
        if(subtotal.compareTo(coupon.getMinimumOrderAmount())<0) throw invalid("Your order does not meet the minimum amount for this coupon.");
        Instant now=Instant.now();
        long redeemed=redemptions.countByCouponIdAndStatus(coupon.getId(),CouponRedemptionStatus.REDEEMED);
        long reserved=redemptions.countByCouponIdAndStatusAndExpiresAtAfter(coupon.getId(),CouponRedemptionStatus.RESERVED,now);
        if(coupon.getUsageLimit()!=null&&redeemed+reserved>=coupon.getUsageLimit()) throw invalid("This coupon has reached its usage limit.");
        long used=redemptions.countByCouponIdAndUserIdAndStatus(coupon.getId(),userId,CouponRedemptionStatus.REDEEMED);
        long held=redemptions.countByCouponIdAndUserIdAndStatusAndExpiresAtAfter(coupon.getId(),userId,CouponRedemptionStatus.RESERVED,now);
        if(paymentId!=null) { var prior=redemptions.findByPaymentId(paymentId).orElse(null); if(prior!=null&&prior.getStatus()==CouponRedemptionStatus.RESERVED) { reserved--; held--; } }
        if(used+held>=coupon.getPerCustomerLimit()) throw invalid("You have reached the per-customer usage limit for this coupon.");
        return coupon;
    }
    private BigDecimal discount(Coupon coupon,BigDecimal subtotal) {
        BigDecimal value=coupon.getDiscountType()==DiscountType.PERCENTAGE
                ? subtotal.multiply(coupon.getDiscountValue()).divide(new BigDecimal("100"),2,RoundingMode.HALF_UP)
                : coupon.getDiscountValue();
        if(coupon.getMaximumDiscountAmount()!=null) value=value.min(coupon.getMaximumDiscountAmount());
        return value.min(subtotal).setScale(2,RoundingMode.HALF_UP);
    }
    private Basket basket(List<CartLineRequest> lines) {
        if(lines==null||lines.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Your cart is empty.");
        Set<Long> seen=new HashSet<>(); BigDecimal subtotal=BigDecimal.ZERO;
        for(CartLineRequest line:lines) {
            if(line==null||line.productId()==null||line.quantity()<1||line.quantity()>1000||!seen.add(line.productId())) throw invalid("Your cart has changed. Please review your cart and try again.");
            Product p=products.findByIdAndStatusAndCategoryActiveTrue(line.productId(),ProductStatus.ACTIVE).orElseThrow(()->invalid("One or more products are no longer available."));
            if(p.getStock()<line.quantity()) throw invalid("One or more products are no longer available in the requested quantity.");
            subtotal=subtotal.add(p.getPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }
        BigDecimal delivery=subtotal.compareTo(FREE_DELIVERY)>=0?BigDecimal.ZERO:DELIVERY;
        return new Basket(subtotal.setScale(2,RoundingMode.HALF_UP),delivery);
    }
    private CouponValidationResponse response(String code,BigDecimal subtotal,BigDecimal delivery,BigDecimal discount) {
        BigDecimal amount=subtotal.add(delivery).subtract(discount);
        return new CouponValidationResponse(code,toPaise(subtotal),toPaise(delivery),toPaise(discount),toPaise(amount));
    }
    private long toPaise(BigDecimal value) { return value.movePointRight(2).longValueExact(); }
    private void validateWrite(CouponWriteRequest b) {
        if(b.expiresOn().isBefore(b.startsOn())) throw new IllegalArgumentException("Coupon expiry date must be on or after its start date.");
        if(b.discountType()==DiscountType.PERCENTAGE&&b.discountValue().compareTo(new BigDecimal("100"))>0) throw new IllegalArgumentException("Percentage discount cannot exceed 100%.");
    }
    private Map<String,Object> view(Coupon c) { Map<String,Object> r=new LinkedHashMap<>();r.put("id",c.getId());r.put("code",c.getCode());r.put("description",c.getDescription());r.put("discountType",c.getDiscountType());r.put("discountValue",c.getDiscountValue());r.put("minimumOrderAmount",c.getMinimumOrderAmount());r.put("maximumDiscountAmount",c.getMaximumDiscountAmount());r.put("startsOn",c.getStartsOn());r.put("expiresOn",c.getExpiresOn());r.put("usageLimit",c.getUsageLimit());r.put("perCustomerLimit",c.getPerCustomerLimit());r.put("active",c.isActive());r.put("usedCount",redemptions.countByCouponIdAndStatus(c.getId(),CouponRedemptionStatus.REDEEMED));r.put("createdAt",c.getCreatedAt());return r; }
    private String normalize(String code) { return code.trim().toUpperCase(Locale.ROOT); }
    private ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
    private record Basket(BigDecimal subtotal,BigDecimal delivery) {}
}
