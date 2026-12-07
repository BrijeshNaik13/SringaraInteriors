package com.shringara.interiors.service;

import com.shringara.interiors.dto.AuthResponse;
import com.shringara.interiors.dto.LoginRequest;
import com.shringara.interiors.dto.ProfileResponse;
import com.shringara.interiors.entity.AccountStatus;
import com.shringara.interiors.entity.JwtToken;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.JwtTokenRepository;
import com.shringara.interiors.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
public class AuthService {
    private final UserRepository users;
    private final JwtTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, JwtTokenRepository tokens, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users; this.tokens = tokens; this.passwordEncoder = passwordEncoder; this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElseThrow(() -> invalidCredentials());
        if (user.getAccountStatus() != AccountStatus.ACTIVE || !passwordEncoder.matches(request.password(), user.getPasswordHash()))
            throw invalidCredentials();
        return issue(user);
    }

    @Transactional(readOnly = true)
    public ProfileResponse profile(Long userId) {
        User user = users.findById(userId)
                .filter(candidate -> candidate.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required."));
        return new ProfileResponse(user.getUsername(), user.getEmail(), user.getRole().name(), user.getAccountStatus().name());
    }

    private AuthResponse issue(User user) {
        JwtService.IssuedToken issued = jwtService.issue(user);
        tokens.save(new JwtToken(user, sha256(issued.value()), issued.expiresAt()));
        return new AuthResponse(issued.value(), "Bearer", Instant.now().until(issued.expiresAt(), java.time.temporal.ChronoUnit.SECONDS),
                new AuthResponse.AccountView(user.getId(), user.getUsername(), user.getEmail(), user.getRole().name()));
    }

    private String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 is unavailable", ex); }
    }
    private ResponseStatusException invalidCredentials() { return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect."); }
}
