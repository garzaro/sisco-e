package com.sisco_e.escola.api.dto;

/** Identificador do usuário e token substituto resultantes da rotação. */
public record Rotation(
        String userId,
        String newRefreshToken,
        long refreshExpiresInMillis
){}
