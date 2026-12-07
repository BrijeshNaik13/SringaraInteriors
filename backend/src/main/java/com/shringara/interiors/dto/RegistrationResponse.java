package com.shringara.interiors.dto;

public record RegistrationResponse(String message, AuthResponse.AccountView account) {}
