package com.sisco_e.escola.security.refresh;

import com.sisco_e.escola.api.dto.Rotation;
import com.sisco_e.escola.config.RedisConfig;
import com.sisco_e.escola.exception.InvalidRefreshTokenException;
import com.sisco_e.escola.service.RefreshTokenService;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final int REFRESH_TOKEN_BYTES = 32;
    private static final long MAX_REFRESH_TOKEN_TTL_MS = Duration.ofDays(7).toMillis();

    private final SecureRandom secureRandom = new SecureRandom();
    private final StringRedisTemplate stringRedisTemplate;
    private final RedisConfig redisConfig;

    @Value("${app.security.jwt.refresh-expiration}")
    private long refreshExpirationMs;

    /**
     * Cria atomicamente a família de sessão e associa o token de refresh a ela,
     * ambos com o mesmo TTL; retorna "COLLISION" se alguma das chaves já existir.
     */
    private static final DefaultRedisScript<String> ISSUE_SCRIPT = new DefaultRedisScript<>(
            """
            if redis.call('EXISTS', KEYS[1]) == 1
               or redis.call('EXISTS', KEYS[2]) == 1 then
                return 'COLLISION'
            end
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2])
            redis.call('SET', KEYS[2], ARGV[3], 'PX', ARGV[2])
            return ARGV[3]
            """, String.class
    );

    /**
     * Valida e rotaciona atomicamente o refresh token: detecta tokens inválidos,
     * reutilizados ou expirados e revoga a família em caso de reutilização;
     * quando válido, marca o token antigo como usado e registra o novo com o menor
     * entre o TTL restante da família e 7 dias.
     */
    private static final DefaultRedisScript<List> ROTATE_SCRIPT = new DefaultRedisScript<>(
            """
            local value = redis.call('GET', KEYS[1])
            if not value then return {'INVALID'} end

            local familyId = value
            if string.sub(value, 1, 2) == 'r:' then
                familyId = string.sub(value, 3)
                redis.call('DEL', ARGV[1] .. familyId)
                return {'REUSED'}
            end

            local familyKey = ARGV[1] .. familyId
            local userId = redis.call('GET', familyKey)
            local familyTtl = redis.call('PTTL', familyKey)
            if not userId or familyTtl <= 0 then return {'EXPIRED'} end

            local tokenTtl = math.min(familyTtl, tonumber(ARGV[2]))
            redis.call('SET', KEYS[1], 'r:' .. familyId, 'PX', familyTtl)
            redis.call('SET', KEYS[2], familyId, 'PX', tokenTtl)
            return {'OK', userId, tostring(tokenTtl)}
            """, List.class
    );

    /**
     * Localiza a família associada ao refresh token e a revoga removendo sua chave
     * de sessão; tokens ausentes são ignorados, inclusive quando já marcados como usados.
     */
    private static final DefaultRedisScript<Long> REVOKE_SCRIPT =
            new DefaultRedisScript<>("""
            local value = redis.call('GET', KEYS[1])
            if not value then return 0 end

            local familyId = value
            if string.sub(value, 1, 2) == 'r:' then
                familyId = string.sub(value, 3)
            end

            return redis.call('DEL', ARGV[1] .. familyId)
            """, Long.class);

    /** Colisão de chave é falha rápida: não há retry e a família não é reutilizada.
     *  Comportamento registrado no design do change; a spec de origem não define nova tentativa. */
    @Override
    public String generate(UUID userId) {
        String familyId = UUID.randomUUID().toString();
        String rawToken = generateOpaqueToken();
        long ttlMs = effectiveIssueTtlMs();

        String scriptResult = stringRedisTemplate.execute(
                ISSUE_SCRIPT,
                List.of(redisConfig.sessionFamilyKey(familyId),
                        redisConfig.refreshTokenKey(hash(rawToken))),
                userId.toString(),
                Long.toString(ttlMs),
                familyId
        );

        if (!familyId.equals(scriptResult)) {
            throw new IllegalStateException("Não foi possível criar a família de sessão");
        }
        return rawToken;
    }

    @Override
    public Rotation rotate(String rawToken) {
        /**gera o token substituto; o Lua valida e consome o atual atomicamente no Redis**/
        String nextToken = generateOpaqueToken();
        List<?> scriptResult = stringRedisTemplate.execute(
                ROTATE_SCRIPT,
                List.of(
                        redisConfig.refreshTokenKey(hash(rawToken)),
                        redisConfig.refreshTokenKey(hash(nextToken))
                ),
                redisConfig.sessionFamilyKeyPrefix(),
                Long.toString(MAX_REFRESH_TOKEN_TTL_MS)
        );
        /**Resultado ausente indica que o script não confirmou uma rotação válida.**/
        if (scriptResult == null || scriptResult.isEmpty()) {
            throw new InvalidRefreshTokenException("Refresh token inválido ou expirado");
        }

        /**Só continua quando o Lua retorna OK; os demais estados representam falha.**/
        String status = scriptResult.get(0).toString();
        if (!"OK".equals(status)) {
            throw new InvalidRefreshTokenException("Refresh token inválido ou expirado");
        }
        /**Monta a rotação com UUID do usuário, token novo e validade efetiva limitada a 7 dias.**/
        return new Rotation(
                scriptResult.get(1).toString(),
                nextToken,
                Long.parseLong(scriptResult.get(2).toString())
        );
    }

    /** Revoga o token fornecido. Tokens desconhecidos são ignorados, de modo que o
     * logout seja sempre idempotente. */
    @Override
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        stringRedisTemplate.execute(
                REVOKE_SCRIPT,
                List.of(redisConfig.refreshTokenKey(hash(rawToken))),
                redisConfig.sessionFamilyKeyPrefix()
        );
    }

    /** Aplica o teto absoluto de 7 dias e rejeita configuração inválida. */
    private long effectiveIssueTtlMs() {
        long ttl = Math.min(refreshExpirationMs, MAX_REFRESH_TOKEN_TTL_MS);
        if (ttl <= 0) {
            throw new IllegalStateException("Configuração de expiração do refresh token inválida");
        }
        return ttl;
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest
                    .getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo não disponível!",e);
        }
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }
}

/**
 * Dois cuidados:
 *
 * O formato do valor é um contrato entre scripts. O script da rotação precisa gravar exatamente
 * r: + familyId no token consumido, e ninguém mais pode usar esse prefixo para outra coisa.
 * Mantenha a convenção nos dois scripts. O retorno (Long) é ignorado em revoke, o que está certo
 * para o logout, que é idempotente.
 * **/