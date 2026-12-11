package com.sisco_e.escola.service;

import com.sisco_e.escola.model.enums.StatusRefreshToken;

import java.util.UUID;

/** Gera refresh tokens opacos usando fonte criptograficamente segura. */

public interface RefreshTokenService {

    String generate(UUID userId, String ip, String userAgent);

    Rotation rotate(String rawToken);

    void revoke(String rawToken);

    long expirationEfetivaMillis();

    /** Identificador do usuário e token substituto resultantes da rotação. */
    record Rotation(
            StatusRefreshToken status,
            UUID userId,
            String newRawToken,
            long refreshExpiresInMillis
    ) {
        public Rotation(String userId, String newRawToken, long refreshExpiresInMillis) {
            this(StatusRefreshToken.ROTATED, UUID.fromString(userId), newRawToken, refreshExpiresInMillis);
        }

        public String newRefreshToken() {
            return newRawToken;
        }

        public enum RotationStatus {
            ROTATED, INVALID, REUSED
        }
    }
}
