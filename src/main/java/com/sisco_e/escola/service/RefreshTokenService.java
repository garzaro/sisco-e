package com.sisco_e.escola.service;

import com.sisco_e.escola.api.dto.Rotation;

import java.util.UUID;

/** Gera refresh tokens opacos usando fonte criptograficamente segura. */

public interface RefreshTokenService {

    String generate(UUID userId);

    Rotation rotate(String rawToken);

    void revoke(String rawToken);
}
