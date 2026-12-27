package com.shringara.interiors.service;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.OrderItemResponse;
import com.shringara.interiors.dto.OrderResponse;
import com.shringara.interiors.dto.OrderDeliveryResponse;
import com.shringara.interiors.dto.OrderPaymentResponse;
import com.shringara.interiors.dto.OrderPreviewResponse;
import com.shringara.interiors.dto.OrderSummaryResponse;
import com.shringara.interiors.dto.PurchasedItemSnapshot;
import com.shringara.interiors.entity.Order;
import com.shringara.interiors.entity.OrderItem;
import com.shringara.interiors.entity.Payment;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.OrderRepository;
import com.shringara.interiors.repository.ProductImageRepository;
import com.shringara.interiors.repository.PaymentRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Collection;
import java.util.Set;

@Service
public class OrderService {
    private static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("5000.00");
    private static final BigDecimal DELIVERY_CHARGE = new BigDecimal("350.00");
    private static final Duration ESTIMATED_DELIVERY_MIN = Duration.ofDays(5);
    private static final Duration ESTIMATED_DELIVERY_MAX = Duration.ofDays(8);
    private static final TypeReference<List<PurchasedItemSnapshot>> SNAPSHOT_TYPE = new TypeReference<>() {};
    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ObjectMapper objectMapper;
    private final CouponService coupons;
    private final NotificationService notifications;
    private final com.shringara.interiors.repository.StoreSettingsRepository storeSettings;

    public OrderService(PaymentRepository payments, OrderRepository orders,
                        ProductRepository products, ProductImageRepository productImages, ObjectMapper objectMapper, CouponService coupons, NotificationService notifications) {
        this(payments,orders,products,productImages,objectMapper,coupons,notifications,null);
    }
    @Autowired public OrderService(PaymentRepository payments, OrderRepository orders,
                        ProductRepository products, ProductImageRepository productImages, ObjectMapper objectMapper, CouponService coupons, NotificationService notifications, com.shringara.interiors.repository.StoreSettingsRepository storeSettings) {
        this.payments = payments;
        this.orders = orders;
        this.products = products;
        this.productImages = productImages;
        this.objectMapper = objectMapper;
        this.coupons = coupons;
        this.notifications=notifications;
        this.storeSettings=storeSettings;
    }
    public OrderService(PaymentRepository payments, OrderRepository orders,ProductRepository products,ProductImageRepository productImages,ObjectMapper objectMapper) {
        this(payments,orders,products,productImages,objectMapper,null,null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderResponse create(User user, CreateOrderRequest request) {
        Payment payment = payments.findByRazorpayOrderIdForUpdate(request.razorpayOrderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Verified payment not found."));
        if (!payment.getUserId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Verified payment not found.");
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A refunded payment cannot be used to finalize an order. Contact support for payment review.");
        }
        if (payment.getOrderId() != null) {
            Order existing = orders.findByIdAndUserId(payment.getOrderId(), user.getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The payment is already linked to an order."));
            return response(existing, payment, primaryImageUrls(List.of(existing)));
        }
        if (payment.getStatus() != PaymentStatus.SUCCESS || payment.getRazorpayPaymentId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A successfully verified payment is required to place this order.");
        }
        List<PurchasedItemSnapshot> snapshot = readSnapshot(payment.getPurchaseSnapshot());
        if (snapshot.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "The purchased items are unavailable for order placement.");

        Set<Long> productIds = new HashSet<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (PurchasedItemSnapshot item : snapshot) {
            if (item.productId() == null || item.quantity() < 1 || item.unitPrice() == null
                    || item.unitPrice().signum() < 0 || item.productName() == null || item.sku() == null
                    || !productIds.add(item.productId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The verified purchase details are invalid.");
            }
            subtotal = subtotal.add(item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())));
        }
        var settings=storeSettings==null?null:storeSettings.findById(1).orElse(null);
        BigDecimal threshold=settings==null?FREE_DELIVERY_THRESHOLD:settings.getFreeShippingThreshold();
        BigDecimal charge=settings==null?DELIVERY_CHARGE:settings.getShippingCharge();
        BigDecimal delivery = subtotal.compareTo(threshold) >= 0 ? BigDecimal.ZERO : charge;
        BigDecimal discount=payment.getDiscountAmount()==null?BigDecimal.ZERO:payment.getDiscountAmount();
        if(discount.signum()<0||discount.compareTo(subtotal)>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"The verified coupon discount is invalid.");
        BigDecimal total = subtotal.add(delivery).subtract(discount).setScale(2);
        if (!"INR".equals(payment.getCurrency()) || payment.getAmount().compareTo(total) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The verified payment total does not match the purchased items.");
        }

        Order order = new Order(user.getId(), total, payment.getCurrency(), delivery,discount,payment.getCouponCode(),
                request.recipientName().trim(), request.phone().trim(), request.addressLine1().trim(),
                blankToNull(request.addressLine2()), request.city().trim(), blankToNull(request.region()),
                request.postalCode().trim(), request.countryCode());
        for (PurchasedItemSnapshot item : snapshot) {
            Product product = products.findByIdForUpdate(item.productId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "A purchased product is no longer available."));
            if (product.getStock() < item.quantity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for " + product.getName() + ". Available: " + product.getStock() + ".");
            }
            product.changeStock(product.getStock() - item.quantity());
            order.addItem(new OrderItem(product, item.productName(), item.sku(), item.quantity(), item.unitPrice()));
        }

        Order saved = orders.saveAndFlush(order);
        payment.linkOrder(saved.getId());
        payments.save(payment);
        if(coupons!=null && payment.getCouponCode()!=null) coupons.attachOrder(payment.getId(),saved.getId());
        if(notifications!=null) {
            notifications.customer(user.getId(),"ORDER_PLACED","Order placed","Your Shringara order has been placed successfully.",saved.getId());
            notifications.admins("NEW_ORDER","New order placed","A customer placed a new order.",saved.getId());
        }
        return response(saved, payment, primaryImageUrls(List.of(saved)));
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryResponse> myOrders(User user) {
        List<Order> customerOrders = orders.findByUserIdOrderByCreatedAtDesc(user.getId());
        Map<Long, String> imageUrls = primaryImageUrls(customerOrders);
        return customerOrders.stream()
                .map(order -> summary(order, payments.findByOrderId(order.getId()).orElse(null), imageUrls))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getMyOrder(User user, Long orderId) {
        Order order = orders.findByIdAndUserId(orderId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
        return response(order, payments.findByOrderId(order.getId()).orElse(null), primaryImageUrls(List.of(order)));
    }

    private List<PurchasedItemSnapshot> readSnapshot(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try { return objectMapper.readValue(raw, SNAPSHOT_TYPE); }
        catch (JacksonException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The verified purchase details are unavailable.");
        }
    }

    private OrderResponse response(Order order, Payment payment, Map<Long, String> imageUrls) {
        List<OrderItemResponse> items = order.getItems().stream().map(item -> new OrderItemResponse(
                item.getId(), item.getProduct().getId(), item.getProductName(), item.getProduct().getCategory().getName(),
                item.getSku(), imageUrls.get(item.getProduct().getId()),
                item.getQuantity(), item.getPricePerUnit(), item.getTotalPrice())).toList();
        int itemCount = items.stream().mapToInt(OrderItemResponse::quantity).sum();
        BigDecimal subtotal = order.getItems().stream().map(OrderItem::getTotalPrice).reduce(BigDecimal.ZERO,BigDecimal::add);
        Instant orderDate = order.getCreatedAt() == null ? Instant.now() : order.getCreatedAt();
        OrderDeliveryResponse deliveryAddress = new OrderDeliveryResponse(order.getRecipientName(), order.getPhone(),
                order.getAddressLine1(), order.getAddressLine2(), order.getCity(), order.getRegion(),
                order.getPostalCode(), order.getCountryCode());
        OrderPaymentResponse paymentDetails = payment == null ? null : new OrderPaymentResponse("Razorpay",
                payment.getStatus().name(), payment.getRazorpayPaymentId(), payment.getRazorpayOrderId(),
                payment.getAmount(), payment.getCurrency(), payment.getUpdatedAt());
        int minDays=storeSettings==null?5:storeSettings.findById(1).map(com.shringara.interiors.entity.StoreSettings::getDeliveryMinDays).orElse(5);
        int maxDays=storeSettings==null?8:storeSettings.findById(1).map(com.shringara.interiors.entity.StoreSettings::getDeliveryMaxDays).orElse(8);
        return new OrderResponse(order.getId(), orderDate, order.getStatus().name(), subtotal,
                order.getDeliveryAmount(), order.getDiscountAmount(), BigDecimal.ZERO, order.getTotalAmount(), order.getCurrency(),
                payment == null ? null : payment.getStatus().name(), deliveryAddress, paymentDetails,
                orderDate.plus(Duration.ofDays(minDays)), orderDate.plus(Duration.ofDays(maxDays)), itemCount, items,
                order.getDeliveryStatus(),order.getTrackingNumber(),order.getCourierName(),order.getEstimatedDeliveryAt());
    }

    private OrderSummaryResponse summary(Order order, Payment payment, Map<Long, String> imageUrls) {
        int itemCount = order.getItems().stream().mapToInt(OrderItem::getQuantity).sum();
        OrderPreviewResponse preview = order.getItems().stream().findFirst().map(item ->
                new OrderPreviewResponse(item.getProduct().getId(), item.getProductName(), imageUrls.get(item.getProduct().getId()))).orElse(null);
        return new OrderSummaryResponse(order.getId(), order.getCreatedAt(), order.getStatus().name(), itemCount,
                order.getTotalAmount(), order.getCurrency(), payment == null ? null : payment.getStatus().name(), preview);
    }

    private Map<Long, String> primaryImageUrls(Collection<Order> customerOrders) {
        Set<Long> productIds = customerOrders.stream().flatMap(order -> order.getItems().stream())
                .map(item -> item.getProduct().getId()).collect(java.util.stream.Collectors.toSet());
        if (productIds.isEmpty()) return Map.of();
        Map<Long, String> imageUrls = new LinkedHashMap<>();
        productImages.findByProductIdInOrderByPrimaryDescIdAsc(productIds).forEach(image ->
                imageUrls.putIfAbsent(image.getProduct().getId(), image.getImageUrl()));
        return imageUrls;
    }

    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
