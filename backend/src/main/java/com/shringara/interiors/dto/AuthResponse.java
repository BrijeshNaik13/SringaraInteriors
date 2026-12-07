package com.shringara.interiors.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, AccountView account) {
    public record AccountView(Long id, String username, String email, String role) {}
}
