package com.shringara.interiors.service;

import com.shringara.interiors.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    @Value("${app.jwt.secret:}") private String encodedSecret;
    @Value("${app.jwt.expiration-seconds:3600}") private long expirationSeconds;

    public IssuedToken issue(User user) {
        Instant now = Instant.now();
        Instant expires = now.plusSeconds(expirationSeconds);
        String token = Jwts.builder().id(UUID.randomUUID().toString()).subject(user.getId().toString()).claim("role", user.getRole().name()).claim("type", "access")
                .issuedAt(Date.from(now)).expiration(Date.from(expires)).signWith(signingKey()).compact();
        return new IssuedToken(token, expires);
    }

    public IssuedToken issuePaymentAttempt(Long userId, String razorpayOrderId, long lifetimeSeconds) {
        Instant now = Instant.now();
        Instant expires = now.plusSeconds(lifetimeSeconds);
        String token = Jwts.builder().id(UUID.randomUUID().toString()).subject(userId.toString())
                .claim("type", "payment_attempt").claim("razorpay_order_id", razorpayOrderId)
                .issuedAt(Date.from(now)).expiration(Date.from(expires)).signWith(signingKey()).compact();
        return new IssuedToken(token, expires);
    }

    public Long paymentAttemptSubjectId(String token, String razorpayOrderId) {
        Claims claims = Jwts.parser().verifyWith(signingKey()).build().parseSignedClaims(token).getPayload();
        if (!"payment_attempt".equals(claims.get("type", String.class))
                || !razorpayOrderId.equals(claims.get("razorpay_order_id", String.class))) {
            throw new IllegalArgumentException("Invalid payment attempt token.");
        }
        return Long.valueOf(claims.getSubject());
    }

    public Long subjectId(String token) {
        Claims claims = Jwts.parser().verifyWith(signingKey()).build().parseSignedClaims(token).getPayload();
        if ("payment_attempt".equals(claims.get("type", String.class))) {
            throw new IllegalArgumentException("Payment attempt tokens are not access tokens.");
        }
        return Long.valueOf(claims.getSubject());
    }

    private SecretKey signingKey() {
        if (encodedSecret == null || encodedSecret.isBlank()) throw new IllegalStateException("JWT_SECRET must be configured before authentication is used.");
        byte[] bytes;
        try { bytes = Decoders.BASE64.decode(encodedSecret); }
        catch (RuntimeException ex) { throw new IllegalStateException("JWT_SECRET must be a Base64-encoded key of at least 32 bytes.", ex); }
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes.");
        return Keys.hmacShaKeyFor(bytes);
    }

    public record IssuedToken(String value, Instant expiresAt) {}
}
