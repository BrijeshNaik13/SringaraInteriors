package com.shringara.interiors.controller;

import com.shringara.interiors.dto.CreateOrderRequest;
import com.shringara.interiors.dto.OrderResponse;
import com.shringara.interiors.dto.OrderSummaryResponse;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;
    public OrderController(OrderService orderService) { this.orderService = orderService; }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody CreateOrderRequest request) {
        return orderService.create(user, request);
    }

    @GetMapping
    public List<OrderSummaryResponse> myOrders(@AuthenticationPrincipal User user) { return orderService.myOrders(user); }

    @GetMapping("/{id}")
    public OrderResponse getMyOrder(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orderService.getMyOrder(user, id);
    }
}
