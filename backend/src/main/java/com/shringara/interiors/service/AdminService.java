package com.shringara.interiors.service;

import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import com.shringara.interiors.dto.CategoryWriteRequest;
import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.dto.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class AdminService {
    private final ProductRepository products; private final CategoryRepository categories;
    private final OrderRepository orders; private final UserRepository users; private final PaymentRepository payments;
    private final ProductService productService;
    private final AdminReportRepository reports; private final AuthChallengeRepository challenges; private final JwtTokenRepository jwtTokens;
    private final NotificationService notifications;
    private final DeliveryHistoryRepository deliveryHistory;
    private static final ZoneId BUSINESS_ZONE=ZoneId.of("Asia/Kolkata");
    public AdminService(ProductRepository products, CategoryRepository categories, OrderRepository orders, UserRepository users,
                        PaymentRepository payments, ProductService productService, AdminReportRepository reports,
                        AuthChallengeRepository challenges, JwtTokenRepository jwtTokens, NotificationService notifications) {
        this(products,categories,orders,users,payments,productService,reports,challenges,jwtTokens,notifications,null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public AdminService(ProductRepository products, CategoryRepository categories, OrderRepository orders, UserRepository users,
                        PaymentRepository payments, ProductService productService, AdminReportRepository reports,
                        AuthChallengeRepository challenges, JwtTokenRepository jwtTokens, NotificationService notifications, DeliveryHistoryRepository deliveryHistory) {
        this.products=products; this.categories=categories; this.orders=orders; this.users=users; this.payments=payments;
        this.productService=productService; this.reports=reports; this.challenges=challenges; this.jwtTokens=jwtTokens;
        this.notifications=notifications;
        this.deliveryHistory=deliveryHistory;
    }
    public Map<String,Object> dashboard() {
        var today=LocalDate.now(ZoneId.of("Asia/Kolkata")).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("todayRevenue", payments.successfulAmountSince(today)); out.put("totalRevenue", payments.successfulAmount());
        out.put("totalOrders", orders.count()); out.put("todayOrders", orders.countByCreatedAtAfter(today));
        out.put("totalCustomers", users.countByRole(UserRole.CUSTOMER)); out.put("totalProducts", products.count());
        out.put("pendingOrders", orders.countByStatusIn(List.of(OrderStatus.PLACED,OrderStatus.PENDING,OrderStatus.CONFIRMED,OrderStatus.PROCESSING)));
        out.put("lowStockProducts", products.countByStockLessThanEqual(5)-products.countByStock(0)); out.put("outOfStockProducts",products.countByStock(0));
        out.put("successfulPayments",payments.countByStatus(PaymentStatus.SUCCESS)); out.put("failedPayments",payments.countByStatus(PaymentStatus.FAILED));
        out.put("recentOrders", orderPage(0,8,null).get("content")); out.put("lowStock", inventory(0,8,"low",null,"stockAsc",null).get("content"));
        return out;
    }
    public Map<String,Object> productPage(int page,int size,String q,Long categoryId,ProductStatus status,Boolean featured,Boolean newArrival,String stockFilter) {
        Long id=null; String term=q==null||q.isBlank()?null:q.trim();
        if(term!=null) try{id=Long.valueOf(term);}catch(NumberFormatException ignored){}
        var p=products.adminSearch(term,id,categoryId,status,featured,newArrival,stockFilter==null?"all":stockFilter,PageRequest.of(page,size,Sort.by("updatedAt").descending()));
        var rows=p.getContent().stream().map(x->{Map<String,Object> row=new LinkedHashMap<>();row.put("id",x.getId());row.put("name",x.getName());row.put("sku",x.getSku());row.put("description",x.getDescription());row.put("price",x.getPrice());row.put("stock",x.getStock());row.put("rating",x.getRating());row.put("status",x.getStatus());row.put("categoryId",x.getCategory().getId());row.put("category",x.getCategory().getName());row.put("updatedAt",x.getUpdatedAt());row.put("featured",x.isFeatured());row.put("newArrival",x.isNew());row.put("material",x.getMaterial());row.put("dimensions",x.getDimensions());row.put("careInstructions",x.getCareInstructions());row.put("images",x.getImages().stream().sorted(Comparator.comparing(com.shringara.interiors.entity.ProductImage::isPrimary).reversed()).map(com.shringara.interiors.entity.ProductImage::getImageUrl).toList());return row;}).toList();
        return page(rows,p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());
    }
    @Transactional
    public Object createProduct(ProductWriteRequest body){return productService.create(body);}
    public Object getProduct(long id){return productService.adminGet(id);}
    @Transactional
    public Object updateProduct(long id,ProductWriteRequest body){return productService.update(id,body);}
    @Transactional
    public Object productStatus(long id,ProductStatus status){return productService.changeStatus(id,status);}
    @Transactional
    public void deleteProduct(long id){productService.delete(id);}
    @Transactional public Map<String,Object> setStock(long id,int stock) {
        if(stock<0) throw new IllegalArgumentException("Stock cannot be negative.");
        var product=products.findByIdForUpdate(id).orElseThrow(()->new EntityNotFoundException("Product not found.")); int previous=product.getStock();product.changeStock(stock);
        if(previous>5&&stock<=5) notifications.admins("LOW_STOCK","Low stock: "+product.getName(),stock==0?"This product is out of stock.":"Only "+stock+" units remain.",null);
        return Map.of("id",id,"stock",stock,"status",stock==0?"OUT_OF_STOCK":stock<=5?"LOW_STOCK":"IN_STOCK");
    }
    @Transactional public Map<String,Object> adjustStock(long id,int adjustment){if(adjustment==0)throw new IllegalArgumentException("Adjustment must be a non-zero whole number.");var product=products.findByIdForUpdate(id).orElseThrow(()->new EntityNotFoundException("Product not found."));int previous=product.getStock();long next=(long)previous+adjustment;if(next<0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Insufficient stock.");if(next>Integer.MAX_VALUE)throw new IllegalArgumentException("Stock adjustment exceeds the supported inventory limit.");product.changeStock((int)next);if(previous>5&&next<=5)notifications.admins("LOW_STOCK","Low stock: "+product.getName(),next==0?"This product is out of stock.":"Only "+next+" units remain.",null);return Map.of("id",id,"stock",(int)next,"status",next==0?"OUT_OF_STOCK":next<=5?"LOW_STOCK":"IN_STOCK");}
    public Map<String,Object> inventory(int page,int size,String filter,String query,String sort,Long categoryId) {
        String term=query==null||query.isBlank()?null:query.trim();
        Sort ordering=switch(sort==null?"stockAsc":sort){case "name"->Sort.by("name").ascending();case "stockDesc"->Sort.by("stock").descending().and(Sort.by("name").ascending());case "sku"->Sort.by("sku").ascending();case "updatedDesc"->Sort.by("updatedAt").descending();default->Sort.by("stock").ascending().and(Sort.by("name").ascending());};
        var all=products.inventorySearch(term,categoryId,filter==null?"all":filter,PageRequest.of(page,size,ordering));
        var rows=all.getContent().stream().map(p->{Map<String,Object> row=new LinkedHashMap<>();row.put("id",p.getId());row.put("name",p.getName());row.put("sku",p.getSku());row.put("category",p.getCategory().getName());row.put("imageUrl",p.getImages().stream().sorted(Comparator.comparing(com.shringara.interiors.entity.ProductImage::isPrimary).reversed().thenComparing(com.shringara.interiors.entity.ProductImage::getId)).map(com.shringara.interiors.entity.ProductImage::getImageUrl).findFirst().orElse(null));row.put("stock",p.getStock());row.put("threshold",5);row.put("status",p.getStock()==0?"OUT_OF_STOCK":p.getStock()<=5?"LOW_STOCK":"IN_STOCK");row.put("updatedAt",p.getUpdatedAt());return row;}).toList();
        var result=new LinkedHashMap<>(page(rows,all.getNumber(),all.getSize(),all.getTotalElements(),all.getTotalPages()));
        result.put("totalProducts",products.count());result.put("lowStockProducts",products.countByStockLessThanEqual(5)-products.countByStock(0));result.put("outOfStockProducts",products.countByStock(0));
        return result;
    }
    public List<Map<String,Object>> categoryList(String q){var list=q==null||q.isBlank()?categories.findAllByOrderByNameAsc():categories.findAllByNameContainingIgnoreCase(q.trim(),PageRequest.of(0,200,Sort.by("name"))).getContent();return list.stream().map(c->Map.<String,Object>of("id",c.getId(),"name",c.getName(),"description",c.getDescription()==null?"":c.getDescription(),"imageUrl",c.getImageUrl(),"active",c.isActive(),"productCount",products.countByCategoryId(c.getId()))).toList();}
    @Transactional public Map<String,Object> createCategory(CategoryWriteRequest body){Category c=categories.save(new Category(body.name().trim(),body.description(),body.imageUrl().trim()));return Map.of("id",c.getId(),"name",c.getName(),"active",c.isActive(),"productCount",0);}
    @Transactional public Map<String,Object> updateCategory(long id,CategoryWriteRequest body){Category c=categories.findById(id).orElseThrow(()->new EntityNotFoundException("Category not found."));c.update(body.name().trim(),body.description(),body.imageUrl().trim());return Map.of("id",id,"name",c.getName(),"active",c.isActive(),"productCount",products.countByCategoryId(id));}
    @Transactional public Map<String,Object> categoryStatus(long id,boolean active){Category c=categories.findById(id).orElseThrow(()->new EntityNotFoundException("Category not found."));c.setActive(active);return Map.of("id",id,"active",active);}
    @Transactional public void deleteCategory(long id){if(!categories.existsById(id))throw new EntityNotFoundException("Category not found.");if(products.countByCategoryId(id)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"This category contains products and cannot be deleted. Deactivate it instead.");categories.deleteById(id);}
    public Map<String,Object> orderPage(int page,int size,OrderStatus status) {
        var p=status==null?orders.findAllByOrderByCreatedAtDesc(PageRequest.of(page,size)):orders.findAllByStatusOrderByCreatedAtDesc(status,PageRequest.of(page,size));
        var rows=p.getContent().stream().map(o->{var u=users.findById(o.getUserId()).orElse(null);var pay=payments.findByOrderId(o.getId()).orElse(null);var row=new LinkedHashMap<String,Object>();row.put("id",o.getId());row.put("number","SI"+o.getId());row.put("customer",u==null?o.getRecipientName():u.getUsername());row.put("email",u==null?"":u.getEmail());row.put("amount",o.getTotalAmount());row.put("status",o.getStatus());row.put("paymentStatus",pay==null?"PENDING":pay.getStatus());row.put("date",o.getCreatedAt());row.put("items",o.getItems().size());row.put("deliveryStatus",o.getDeliveryStatus());row.put("trackingNumber",o.getTrackingNumber());row.put("courierName",o.getCourierName());row.put("estimatedDeliveryAt",o.getEstimatedDeliveryAt());row.put("address",String.join(", ",java.util.stream.Stream.of(o.getAddressLine1(),o.getAddressLine2(),o.getCity(),o.getRegion(),o.getPostalCode(),o.getCountryCode()).filter(Objects::nonNull).filter(s->!s.isBlank()).toList()));return row;}).toList();
        return page(rows,p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());
    }
    @Transactional public Map<String,Object> updateOrder(long id,OrderStatus status) {
        var o=orders.findByIdForUpdate(id).orElseThrow(()->new EntityNotFoundException("Order not found."));
        if(o.getStatus()==OrderStatus.CANCELLED||o.getStatus()==OrderStatus.DELIVERED) throw new ResponseStatusException(HttpStatus.CONFLICT,"A completed or cancelled order cannot be changed.");
        if(status==OrderStatus.PENDING) throw new IllegalArgumentException("PENDING is reserved for the checkout flow.");
        if(Set.of(OrderStatus.SHIPPED,OrderStatus.OUT_FOR_DELIVERY,OrderStatus.DELIVERED).contains(status)) {
            var payment=payments.findByOrderId(id).orElse(null);
            if(payment==null||payment.getStatus()!=PaymentStatus.SUCCESS) throw new ResponseStatusException(HttpStatus.CONFLICT,"Only paid orders can be shipped.");
        }
        if(status==OrderStatus.CANCELLED) {
            for(var item:o.getItems().stream().sorted(Comparator.comparing(i->i.getProduct().getId())).toList()) {
                var product=products.findByIdForUpdate(item.getProduct().getId()).orElseThrow(()->new EntityNotFoundException("Product not found."));
                long restored=(long)product.getStock()+item.getQuantity();
                if(restored>Integer.MAX_VALUE) throw new ResponseStatusException(HttpStatus.CONFLICT,"Stock cannot be restored safely for this order.");
                product.changeStock((int)restored);
            }
        }
        o.changeStatus(status); notifications.customer(o.getUserId(),status==OrderStatus.CANCELLED?"ORDER_CANCELLED":"ORDER_STATUS","Order "+(status==OrderStatus.CANCELLED?"cancelled":"updated"),"Your order status is now "+status.name().replace('_',' ').toLowerCase()+".",id); return Map.of("id",id,"status",status);
    }
    @Transactional public Map<String,Object> updateDelivery(long id,com.shringara.interiors.controller.AdminController.DeliveryRequest body) {
        var o=orders.findByIdForUpdate(id).orElseThrow(()->new EntityNotFoundException("Order not found."));
        String next=body.status(), current=o.getDeliveryStatus();
        Map<String,Set<String>> transitions=Map.of("PROCESSING",Set.of("PACKED"),"PACKED",Set.of("SHIPPED"),"SHIPPED",Set.of("OUT_FOR_DELIVERY","DELIVERY_FAILED"),"OUT_FOR_DELIVERY",Set.of("DELIVERED","DELIVERY_FAILED"),"DELIVERY_FAILED",Set.of("PACKED","SHIPPED"));
        if(current.equals(next)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Choose a different delivery status.");
        if(!transitions.getOrDefault(current,Set.of()).contains(next)) throw new ResponseStatusException(HttpStatus.CONFLICT,"That delivery status transition is not allowed.");
        var payment=payments.findByOrderId(id).orElse(null);
        if(Set.of("SHIPPED","OUT_FOR_DELIVERY","DELIVERED").contains(next)&&(payment==null||payment.getStatus()!=PaymentStatus.SUCCESS)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Only paid orders can be shipped.");
        String tracking=body.trackingNumber()==null||body.trackingNumber().isBlank()?o.getTrackingNumber():body.trackingNumber().trim();
        String courier=body.courierName()==null||body.courierName().isBlank()?o.getCourierName():body.courierName().trim();
        if(Set.of("SHIPPED","OUT_FOR_DELIVERY").contains(next)&&(tracking==null||courier==null)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Tracking number and courier are required before shipping.");
        o.updateDelivery(next,tracking,courier,body.estimatedDeliveryAt());
        if("SHIPPED".equals(next)) o.changeStatus(OrderStatus.SHIPPED);
        if("OUT_FOR_DELIVERY".equals(next)) o.changeStatus(OrderStatus.OUT_FOR_DELIVERY);
        if("DELIVERED".equals(next)) o.changeStatus(OrderStatus.DELIVERED);
        if(deliveryHistory!=null) deliveryHistory.save(new DeliveryHistory(id,next,tracking,courier));
        notifications.customer(o.getUserId(),"DELIVERY_STATUS","Delivery update","Your order delivery is now "+next.replace('_',' ').toLowerCase()+".",id);
        return Map.of("id",id,"deliveryStatus",next,"trackingNumber",tracking==null?"":tracking,"courierName",courier==null?"":courier);
    }
    public List<Map<String,Object>> deliveryHistory(long id){if(!orders.existsById(id))throw new EntityNotFoundException("Order not found.");if(deliveryHistory==null)return List.of();return deliveryHistory.findByOrderIdOrderByCreatedAtAsc(id).stream().map(h->Map.<String,Object>of("status",h.getStatus(),"trackingNumber",h.getTrackingNumber()==null?"":h.getTrackingNumber(),"courierName",h.getCourierName()==null?"":h.getCourierName(),"createdAt",h.getCreatedAt())).toList();}
    public Map<String,Object> customerPage(int page,int size,String q,AccountStatus status,String sort) {
        Sort ordering="registeredAsc".equals(sort)?Sort.by("createdAt").ascending():Sort.by("createdAt").descending();
        String term=q==null||q.isBlank()?null:q.trim();
        var p=users.adminCustomers(UserRole.CUSTOMER,status,term,PageRequest.of(page,size,ordering));
        return page(p.getContent().stream().map(u->{var row=new LinkedHashMap<String,Object>();row.put("id",u.getId());row.put("name",u.getUsername());row.put("email",u.getEmail());row.put("registeredAt",u.getCreatedAt());row.put("orders",orders.countByUserId(u.getId()));row.put("totalSpent",reports.customerSpend(u.getId()));row.put("status",u.getAccountStatus());row.put("emailVerified",u.getAccountStatus()!=AccountStatus.INACTIVE||challenges.existsByUser_IdAndPurposeAndUsedAtIsNotNull(u.getId(),AuthChallenge.Purpose.EMAIL_VERIFICATION));return row;}).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());
    }
    public Map<String,Object> customerDetails(long id) {
        User u=users.findByIdAndRole(id,UserRole.CUSTOMER).orElseThrow(()->new EntityNotFoundException("Customer not found."));
        var result=new LinkedHashMap<String,Object>();result.put("id",u.getId());result.put("name",u.getUsername());result.put("email",u.getEmail());result.put("registeredAt",u.getCreatedAt());result.put("status",u.getAccountStatus());result.put("emailVerified",u.getAccountStatus()!=AccountStatus.INACTIVE||challenges.existsByUser_IdAndPurposeAndUsedAtIsNotNull(u.getId(),AuthChallenge.Purpose.EMAIL_VERIFICATION));result.put("totalOrders",orders.countByUserId(id));result.put("totalSpent",reports.customerSpend(id));result.put("recentOrders",customerOrders(id,0,5).get("content"));return result;
    }
    public Map<String,Object> customerOrders(long id,int page,int size) {
        if(!users.existsById(id)||users.findByIdAndRole(id,UserRole.CUSTOMER).isEmpty()) throw new EntityNotFoundException("Customer not found.");
        var p=orders.findAllByUserIdOrderByCreatedAtDesc(id,PageRequest.of(page,size));
        var content=p.getContent().stream().map(o->{var pay=payments.findByOrderId(o.getId()).orElse(null);return Map.<String,Object>of("id",o.getId(),"number","SI"+o.getId(),"amount",o.getTotalAmount(),"status",o.getStatus(),"paymentStatus",pay==null?"PENDING":pay.getStatus().name(),"date",o.getCreatedAt(),"items",o.getItems().stream().mapToInt(OrderItem::getQuantity).sum());}).toList();
        return page(content,p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());
    }
    @Transactional public Map<String,Object> customerStatus(long id,boolean active,User administrator) {
        User customer=users.findByIdAndRole(id,UserRole.CUSTOMER).orElseThrow(()->new EntityNotFoundException("Customer not found."));
        if(!active&&administrator!=null&&Objects.equals(administrator.getId(),id)) throw new ResponseStatusException(HttpStatus.CONFLICT,"You cannot deactivate your own administrator account.");
        if(active) {
            if(customer.getAccountStatus()==AccountStatus.LOCKED) customer.setAccountStatus(AccountStatus.ACTIVE);
            else if(customer.getAccountStatus()==AccountStatus.INACTIVE&&!challenges.existsByUser_IdAndPurposeAndUsedAtIsNotNull(id,AuthChallenge.Purpose.EMAIL_VERIFICATION)) throw new ResponseStatusException(HttpStatus.CONFLICT,"This customer has not completed email verification and cannot be activated.");
        } else if(customer.getAccountStatus()==AccountStatus.ACTIVE) {
            customer.setAccountStatus(AccountStatus.LOCKED); jwtTokens.revokeAllForUser(id,Instant.now());
        }
        return Map.of("id",id,"status",customer.getAccountStatus().name(),"active",customer.getAccountStatus()==AccountStatus.ACTIVE);
    }
    public Map<String,Object> paymentPage(int page,int size) {
        var p=payments.findAll(PageRequest.of(page,size,Sort.by("createdAt").descending()));
        return page(p.getContent().stream().map(x->{var u=users.findById(x.getUserId()).orElse(null);return Map.of("id",x.getId(),"orderId",x.getOrderId()==null?"":x.getOrderId(),"razorpayOrderId",x.getRazorpayOrderId()==null?"":x.getRazorpayOrderId(),"customer",u==null?"":u.getUsername(),"amount",x.getAmount(),"currency",x.getCurrency(),"status",x.getStatus(),"method",x.getPaymentMethod(),"date",x.getUpdatedAt());}).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());
    }
    public Map<String,Object> revenue() {long successful=payments.successfulOrderCount();BigDecimal total=payments.successfulAmount();return Map.of("totalRevenue",total,"successfulOrders",successful,"averageOrderValue",successful==0?BigDecimal.ZERO:total.divide(BigDecimal.valueOf(successful),2,java.math.RoundingMode.HALF_UP),"failedPayments",payments.countByStatus(PaymentStatus.FAILED),"cancelledOrders",orders.countByStatus(OrderStatus.CANCELLED));}

    public Map<String,Object> revenueSummary(LocalDate from,LocalDate to) {
        DateRange range=resolveRange(from,to); BigDecimal total=reports.revenue(range.start(),range.until()); long successful=reports.successfulOrders(range.start(),range.until());
        LocalDate today=LocalDate.now(BUSINESS_ZONE); Instant todayStart=dayStart(today), monthStart=dayStart(today.withDayOfMonth(1)), tomorrow=dayStart(today.plusDays(1));
        long pending=reports.paymentCount("CREATED",range.start(),range.until())+reports.paymentCount("PENDING",range.start(),range.until())+reports.paymentCount("AUTHORIZED",range.start(),range.until())+reports.paymentCount("CAPTURED",range.start(),range.until());
        var result=new LinkedHashMap<String,Object>();result.put("from",range.from());result.put("to",range.to());result.put("totalRevenue",total);result.put("todayRevenue",reports.revenue(todayStart,tomorrow));result.put("monthRevenue",reports.revenue(monthStart,tomorrow));result.put("successfulOrders",successful);result.put("averageOrderValue",successful==0?BigDecimal.ZERO:total.divide(BigDecimal.valueOf(successful),2,java.math.RoundingMode.HALF_UP));result.put("successfulPayments",reports.paymentCount("SUCCESS",range.start(),range.until()));result.put("pendingPayments",pending);result.put("failedPayments",reports.paymentCount("FAILED",range.start(),range.until()));result.put("cancelledPayments",reports.paymentCount("CANCELLED",range.start(),range.until()));result.put("refundedPayments",reports.paymentCount("REFUNDED",range.start(),range.until())+reports.paymentCount("PARTIALLY_REFUNDED",range.start(),range.until()));result.put("refundedAmount",reports.refundedAmount(range.start(),range.until()));result.put("cancelledOrders",reports.cancelledOrders(range.start(),range.until()));result.put("totalOrders",reports.orderCount(range.start(),range.until()));return result;
    }
    public List<Map<String,Object>> dailyRevenue(LocalDate from,LocalDate to) {DateRange r=resolveRange(from,to);return reports.dailyRevenue(r.start(),r.until()).stream().map(x->Map.<String,Object>of("date",String.valueOf(x[0]),"revenue",x[1],"orders",((Number)x[2]).longValue())).toList();}
    public List<Map<String,Object>> monthlyRevenue(LocalDate from,LocalDate to) {DateRange r=resolveRange(from,to);return reports.monthlyRevenue(r.start(),r.until()).stream().map(x->Map.<String,Object>of("month",x[0],"revenue",x[1],"orders",((Number)x[2]).longValue())).toList();}
    public Map<String,Object> salesPage(int page,int size,LocalDate from,LocalDate to,String q,PaymentStatus paymentStatus,OrderStatus orderStatus) {
        DateRange r=resolveRange(from,to);String search=q==null||q.isBlank()?null:q.trim();String ps=paymentStatus==null?null:paymentStatus.name(),os=orderStatus==null?null:orderStatus.name();
        var rows=reports.sales(r.start(),r.until(),search,ps,os,page*size,size).stream().map(x->{var row=new LinkedHashMap<String,Object>();row.put("paymentId",((Number)x[0]).longValue());row.put("orderId",x[1]==null?null:((Number)x[1]).longValue());row.put("customer",x[2]);row.put("date",x[3]);row.put("amount",x[4]);row.put("method",x[5]);row.put("paymentStatus",x[6]);row.put("orderStatus",x[7]);return row;}).toList();
        long total=reports.salesCount(r.start(),r.until(),search,ps,os);return page(rows,page,size,total,(int)Math.ceil(total/(double)size));
    }
    public Map<String,Object> analyticsOverview(LocalDate from,LocalDate to) {
        DateRange r=resolveRange(from,to);long days=ChronoUnit.DAYS.between(r.from(),r.to())+1;Instant prevStart=dayStart(r.from().minusDays(days)),prevUntil=r.start();BigDecimal total=reports.revenue(r.start(),r.until()),prior=reports.revenue(prevStart,prevUntil);BigDecimal growth=prior.signum()==0?BigDecimal.ZERO:total.subtract(prior).multiply(BigDecimal.valueOf(100)).divide(prior,2,java.math.RoundingMode.HALF_UP);
        var result=new LinkedHashMap<String,Object>();result.put("from",r.from());result.put("to",r.to());result.put("totalSales",total);result.put("salesGrowthPercent",growth);result.put("orders",reports.orderCount(r.start(),r.until()));result.put("customers",users.countByRole(UserRole.CUSTOMER));result.put("newCustomers",reports.customerCount(r.start(),r.until()));result.put("repeatCustomers",reports.repeatCustomers(r.start(),r.until()));result.put("dailyRevenue",dailyRevenue(r.from(),r.to()));result.put("monthlyRevenue",monthlyRevenue(r.from(),r.to()));return result;
    }
    public Map<String,Object> analyticsProducts(LocalDate from,LocalDate to) {
        DateRange r=resolveRange(from,to);return Map.of("bestSelling",productSales(reports.topProducts(r.start(),r.until(),false,8)),"leastSelling",productSales(reports.topProducts(r.start(),r.until(),true,8)),"lowStock",inventory(0,8,"low",null,"stockAsc",null).get("content"));
    }
    public List<Map<String,Object>> analyticsCategories(LocalDate from,LocalDate to) {DateRange r=resolveRange(from,to);return reports.salesByCategory(r.start(),r.until(),20).stream().map(x->Map.<String,Object>of("id",((Number)x[0]).longValue(),"name",x[1],"units",((Number)x[2]).longValue(),"revenue",x[3])).toList();}
    public Map<String,Object> analyticsCustomers(LocalDate from,LocalDate to) {DateRange r=resolveRange(from,to);return Map.of("totalCustomers",users.countByRole(UserRole.CUSTOMER),"newCustomers",reports.customerCount(r.start(),r.until()),"repeatCustomers",reports.repeatCustomers(r.start(),r.until()),"topCustomers",reports.topCustomers(r.start(),r.until(),8).stream().map(x->Map.<String,Object>of("id",((Number)x[0]).longValue(),"name",x[1],"orders",((Number)x[2]).longValue(),"spent",x[3])).toList(),"growth",reports.customerGrowth(r.start(),r.until()).stream().map(x->Map.<String,Object>of("date",String.valueOf(x[0]),"customers",((Number)x[1]).longValue())).toList());}
    public Map<String,Object> analyticsOrders(LocalDate from,LocalDate to) {DateRange r=resolveRange(from,to);var counts=new LinkedHashMap<String,Long>();for(Object[] x:reports.orderStatusCounts(r.start(),r.until()))counts.put(String.valueOf(x[0]),((Number)x[1]).longValue());return Map.of("total",reports.orderCount(r.start(),r.until()),"byStatus",counts);}
    private List<Map<String,Object>> productSales(List<Object[]> rows) {return rows.stream().map(x->Map.<String,Object>of("id",((Number)x[0]).longValue(),"name",x[1],"sku",x[2],"units",((Number)x[3]).longValue(),"revenue",x[4])).toList();}

    @Transactional(readOnly=true)
    public String csvReport(String type,LocalDate from,LocalDate to) {
        DateRange r=resolveRange(from,to);var rows=new ArrayList<String[]>();
        switch(type) {
            case "sales" -> {rows.add(new String[]{"payment_id","order_id","date","amount","currency","method","payment_status","order_status"});for(Object[] x:reports.salesReport(r.start(),r.until()))rows.add(new String[]{str(x[0]),str(x[1]),str(x[2]),str(x[3]),str(x[4]),str(x[5]),str(x[6]),str(x[7])});}
            case "orders" -> {rows.add(new String[]{"order_id","date","amount","currency","order_status","payment_status","items"});for(Object[] x:reports.ordersReport(r.start(),r.until()))rows.add(new String[]{str(x[0]),str(x[1]),str(x[2]),str(x[3]),str(x[4]),str(x[5]),str(x[6])});}
            case "products" -> {rows.add(new String[]{"product_id","sku","product_name","category","price","stock","status","updated_at"});for(Object[] x:reports.productsReport())rows.add(new String[]{str(x[0]),str(x[1]),str(x[2]),str(x[3]),str(x[4]),str(x[5]),str(x[6]),str(x[7])});}
            case "customers" -> {rows.add(new String[]{"registration_date","account_status","customer_count"});for(Object[] x:reports.customersReport(r.start(),r.until()))rows.add(new String[]{str(x[0]),str(x[1]),str(x[2])});}
            default -> throw new EntityNotFoundException("Report not found.");
        }
        return rows.stream().map(row->Arrays.stream(row).map(this::csvCell).reduce((a,b)->a+","+b).orElse("")).reduce((a,b)->a+"\r\n"+b).orElse("");
    }
    private String csvCell(String value) {String safe=value==null?"":value;if(!safe.isEmpty()&&"=+-@\t\r".indexOf(safe.charAt(0))>=0)safe="'"+safe;return "\""+safe.replace("\"","\"\"")+"\"";}
    private String str(Object value) {return value==null?"":String.valueOf(value);}
    private DateRange resolveRange(LocalDate from,LocalDate to) {
        LocalDate today=LocalDate.now(BUSINESS_ZONE);if(from==null&&to==null){to=today;from=today.minusDays(29);}else if(from==null)from=to;else if(to==null)to=from;
        if(to.isBefore(from))throw new IllegalArgumentException("The end date must be on or after the start date.");if(ChronoUnit.DAYS.between(from,to)>740)throw new IllegalArgumentException("Choose a date range of 741 days or less.");
        return new DateRange(from,to,dayStart(from),dayStart(to.plusDays(1)));
    }
    private Instant dayStart(LocalDate date) {return date.atStartOfDay(BUSINESS_ZONE).toInstant();}
    private record DateRange(LocalDate from,LocalDate to,Instant start,Instant until) {}
    private Map<String,Object> page(List<?> content,int number,int size,long total,int pages){return Map.of("content",content,"page",number,"size",size,"totalElements",total,"totalPages",pages);}
}
