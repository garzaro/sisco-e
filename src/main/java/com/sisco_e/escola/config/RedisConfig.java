package com.sisco_e.escola.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Centraliza a criação das chaves Redis usadas pelo fluxo de refresh token.
 *
 * O prefixo configurável por {@code app.security.redis.key-prefix} (padrão
 * {@code auth}) permite separar as chaves de aplicações que compartilham o
 * mesmo Redis. Cada hash SHA-256 de token é armazenado sob
 * {@code <prefixo>:refresh:<hash>} e aponta para o identificador da família;
 * a chave {@code <prefixo>:family:<id>} guarda o usuário da sessão. O token
 * original não é persistido.
 *
 * Esta classe apenas monta as chaves; o acesso a strings e a execução dos
 * scripts Lua são feitos pelo {@code StringRedisTemplate} auto-configurado pelo
 * Spring Boot.
 */
@Configuration
public class RedisConfig {

    @Value("${app.security.redis.key-prefix:auth}")
    private String keyPrefix;

    public String refreshTokenKey(String tokenHash) {
        return keyPrefix + ":refresh:" + tokenHash;
    }

    public String sessionFamilyKey(String familyId) {
        return keyPrefix + ":family:" + familyId;
    }

    public String sessionFamilyKeyPrefix() {
        return keyPrefix + ":family:";
    }
}
