package com.shringara.interiors.controller;

import com.shringara.interiors.dto.CreatePaymentOrderRequest;
import com.shringara.interiors.dto.CreatePaymentOrderResponse;
import com.shringara.interiors.dto.PaymentOrderActionRequest;
import com.shringara.interiors.dto.PaymentResultResponse;
import com.shringara.interiors.dto.PaymentRecoveryRequest;
import com.shringara.interiors.dto.RecoverablePaymentAttemptResponse;
import com.shringara.interiors.dto.VerifyPaymentRequest;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService paymentService;
    public PaymentController(PaymentService paymentService) { this.paymentService = paymentService; }

    @PostMapping("/create-order") @ResponseStatus(HttpStatus.CREATED)
    public CreatePaymentOrderResponse createOrder(@AuthenticationPrincipal User user,
                                                  @Valid @RequestBody CreatePaymentOrderRequest request) {
        return paymentService.createOrder(user, request);
    }

    @PostMapping("/verify")
    public PaymentResultResponse verify(@AuthenticationPrincipal User user,
                                        @Valid @RequestBody VerifyPaymentRequest request) {
        return paymentService.verify(user, request);
    }

    @PostMapping("/cancel")
    public PaymentResultResponse cancel(@AuthenticationPrincipal User user,
                                        @Valid @RequestBody PaymentOrderActionRequest request) {
        return paymentService.cancel(user, request);
    }

    @PostMapping("/failure")
    public PaymentResultResponse failure(@AuthenticationPrincipal User user,
                                         @Valid @RequestBody PaymentOrderActionRequest request) {
        return paymentService.fail(user, request);
    }

    @PostMapping("/recover")
    public PaymentResultResponse recover(@AuthenticationPrincipal User user,
                                         @Valid @RequestBody PaymentRecoveryRequest request) {
        return paymentService.recover(user, request);
    }

    @GetMapping("/recoverable")
    public List<RecoverablePaymentAttemptResponse> recoverable(@AuthenticationPrincipal User user) {
        return paymentService.recoverableAttempts(user);
    }
}
