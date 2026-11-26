package com.sisco_e.escola.api.dto;

public record AuthTokens(
        String accessToken,
        String refreshToken,
        long accessExpiresInSeconds,
        long refreshExpiresInMillis
) {}
