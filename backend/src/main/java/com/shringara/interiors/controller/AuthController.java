package com.shringara.interiors.controller;

import com.shringara.interiors.dto.AuthResponse;
import com.shringara.interiors.dto.LoginRequest;
import com.shringara.interiors.dto.RegisterRequest;
import com.shringara.interiors.dto.RegistrationResponse;
import com.shringara.interiors.dto.ProfileResponse;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.AuthService;
import com.shringara.interiors.service.AuthFlowService;
import com.shringara.interiors.dto.EmailRequest;
import com.shringara.interiors.dto.OtpRequest;
import com.shringara.interiors.dto.ResetPasswordRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuthFlowService authFlowService;
    public AuthController(AuthService authService, AuthFlowService authFlowService) { this.authService = authService; this.authFlowService=authFlowService; }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResponse register(@Valid @RequestBody RegisterRequest request) { return authFlowService.register(request); }
    @PostMapping("/verify-email") public java.util.Map<String,String> verifyEmail(@Valid @RequestBody OtpRequest request) { return java.util.Map.of("message",authFlowService.verifyEmail(request)); }
    @PostMapping("/resend-verification") public java.util.Map<String,String> resend(@Valid @RequestBody EmailRequest request) { return java.util.Map.of("message",authFlowService.resendEmail(request)); }
    @PostMapping("/forgot-password") public java.util.Map<String,String> forgot(@Valid @RequestBody EmailRequest request) { return java.util.Map.of("message",authFlowService.forgot(request)); }
    @PostMapping("/verify-reset-otp") public java.util.Map<String,String> verifyResetOtp(@Valid @RequestBody OtpRequest request) { return java.util.Map.of("resetToken",authFlowService.verifyResetOtp(request)); }
    @PostMapping("/reset-password") public java.util.Map<String,String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) { return java.util.Map.of("message",authFlowService.resetPassword(request)); }
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) { return authService.login(request); }
    @GetMapping("/me")
    public ProfileResponse profile(@AuthenticationPrincipal User user) { return authService.profile(user.getId()); }
}
