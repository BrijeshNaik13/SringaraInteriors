package com.shringara.interiors.config;

import com.shringara.interiors.entity.User;
import com.shringara.interiors.repository.JwtTokenRepository;
import com.shringara.interiors.repository.UserRepository;
import com.shringara.interiors.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository users;
    private final JwtTokenRepository tokens;
    public JwtAuthenticationFilter(JwtService jwtService, UserRepository users, JwtTokenRepository tokens) { this.jwtService = jwtService; this.users = users; this.tokens = tokens; }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ") && SecurityContextHolder.getContext().getAuthentication() == null) {
            String raw = authorization.substring(7);
            try {
                Long userId = jwtService.subjectId(raw);
                String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
                boolean active = tokens.findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(digest, Instant.now()).isPresent();
                if (active) users.findById(userId).filter(u -> u.getAccountStatus().name().equals("ACTIVE")).ifPresent(user -> authenticate(user));
            } catch (RuntimeException | java.security.NoSuchAlgorithmException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(User user) {
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
        var authentication = new UsernamePasswordAuthenticationToken(user, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
