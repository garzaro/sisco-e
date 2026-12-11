package com.sisco_e.escola.security.refresh;

import com.sisco_e.escola.config.RedisConfig;
import com.sisco_e.escola.exception.InvalidRefreshTokenException;
import com.sisco_e.escola.model.enums.StatusRefreshToken;
import com.sisco_e.escola.service.RefreshTokenService;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenServiceImpl.class);
    private static final int REFRESH_TOKEN_BYTES = 32;
    private static final long WINDOW_MS = 5_000L;

    /** TTL do refresh token (ms), configurado em application.properties. */
    @Value("${app.security.jwt.refresh-expiration}")
    private long refreshExpirationMs;

    private final SecureRandom secureRandom = new SecureRandom();
    private final StringRedisTemplate stringRedisTemplate;
    private final RedisConfig redisConfig;
    private final MeterRegistry meterRegistry;

    public RefreshTokenServiceImpl(
            StringRedisTemplate stringRedisTemplate,
            RedisConfig redisConfig,
            MeterRegistry meterRegistry
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.redisConfig = redisConfig;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Scripts Lua responsáveis pelas operações atômicas dos Refresh Tokens no Redis.
     *
     * ISSUE:
     * Executa a emissão de um novo Refresh Token.
     * Retorna uma String com o resultado da operação.
     **/
    private static final RedisScript<String> ISSUE_SCRIPT =
            RedisScript.of(
                    new ClassPathResource("redis/emissao.lua"),
                    String.class
            );
    /**
     * ROTATE:
     * Executa a rotação do Refresh Token.
     * Invalida o token anterior e cria um novo token para a mesma família.
     * Retorna uma List com os dados definidos pelo script.
     **/
    private static final RedisScript<List> ROTATE_SCRIPT =
            RedisScript.of(
                    new ClassPathResource("redis/rotacionar.lua"),
                    List.class
            );
    /**
     * REVOKE:
     * Executa a revogação do Refresh Token.
     * Impede que o token revogado continue sendo utilizado.
     * Retorna um Long com o resultado da operação.
     **/
    private static final RedisScript<Long> REVOKE_SCRIPT =
            RedisScript.of(
                    new ClassPathResource("redis/revogar.lua"),
                    Long.class
            );
    /**
     * Gera um Refresh Token opaco vinculado a uma nova família de sessão.
     *
     * @param userId identificador do usuário associado ao token
     * @param ip endereço IP informado na solicitação
     * @param userAgent identificador do agente informado na solicitação
     * @return o valor opaco bruto que deve ser entregue ao cliente
     * @throws IllegalStateException quando ocorre colisão ou a configuração é inválida
     */
    @Override
    public String generate(UUID userId, String ip, String userAgent) {
        String familyId = UUID.randomUUID().toString();
        String rawToken = generateOpaqueToken();
        String hash = hash(rawToken);
        long expiresAt = System.currentTimeMillis() + emissaoVigenteTtlMs();
        // Executa a emissão no Redis com as chaves do token e da família.
        String scriptResult = stringRedisTemplate.execute(
                ISSUE_SCRIPT,
                List.of(
                        redisConfig.refreshTokenKey(hash),
                        redisConfig.sessionFamilyKey(familyId)
                ),
                familyId,
                userId.toString(),
                Long.toString(expiresAt),
                ip == null ? "" : hash(ip),
                userAgent == null ? "" : userAgent
                //hash
        );

        if (!"OK".equals(scriptResult)) {
            throw new IllegalStateException("Colisão ao criar refresh token");
        }
        // Retorna somente o valor bruto; o Redis recebe e usa o hash correspondente.
        return rawToken;
    }

    /**
     * Valida o valor recebido, consulta o registro correspondente no Redis e solicita sua rotação.
     *
     * @param rawToken Refresh Token opaco recebido do cliente
     * @return o resultado da rotação, incluindo usuário, novo token ou situação do token
     */
    @Override
    public Rotation rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return new Rotation(
                    StatusRefreshToken.INVALID,
                    null,
                    null,
                    0L
            );
        }
        // A chave consultada é derivada do hash do token recebido.
        String tokenKey = redisConfig.refreshTokenKey(hash(rawToken));
        Object familyId = stringRedisTemplate.opsForHash().get(tokenKey, "familyId");
        if (familyId == null) {
            return new Rotation(
                    StatusRefreshToken.INVALID,
                    null,
                    null,
                    0L
            );
        }
        // Gera o novo valor opaco e obtém o instante da rotação.
        String nextToken = generateOpaqueToken();
        long now = System.currentTimeMillis();
        // Executa o script Lua de rotação com as chaves e os argumentos necessários.
        List<?> scriptResult = stringRedisTemplate.execute(
                ROTATE_SCRIPT,
                List.of(
                        tokenKey,
                        redisConfig.refreshTokenKey(hash(rawToken)),
                        redisConfig.refreshTokenKey(hash(nextToken))
                ),
                familyId.toString(),
                Long.toString(now),
                Long.toString(WINDOW_MS),
                hash(nextToken)
        );

        if (scriptResult == null || scriptResult.isEmpty()) {
            return new Rotation(
                    StatusRefreshToken.INVALID,
                    null,
                    null,
                    0L
            );
        }
        // O primeiro elemento da resposta informa a situação calculada pelo script.
        String status = scriptResult.get(0).toString();
        // Para uma rotação bem-sucedida, os demais elementos informam usuário e expiração.
        if ("ROTATED".equals(status)) {
            UUID userId = parseUserId(scriptResult.get(1).toString());
            long expiresAt = Long.parseLong(scriptResult.get(2).toString());
            return new Rotation(StatusRefreshToken.ROTATED, userId, nextToken, expiresAt - now);
        }
        // Na reutilização detectada, registra o evento e a métrica correspondente.
        if ("REUSED".equals(status)) {
            UUID userId = parseUserId(scriptResult.get(1).toString());
            log.warn("event=refresh_reuse_detected timestamp={} userId={} sessionId={} reason=token_reuse",
                    Instant.now(), userId, familyId);
            // Incrementa o contador usado para observabilidade da reutilização.
            meterRegistry.counter("auth.refresh.reuse").increment();
            return new Rotation(
                    StatusRefreshToken.REUSED,
                    userId, null,
                    0L
            );
        }
        // Situações não reconhecidas são devolvidas como token inválido.
        return new Rotation(
                StatusRefreshToken.INVALID,
                null,
                null,
                0L);

    }
    /**
     * Solicita a revogação da família associada ao Refresh Token recebido.
     *
     * @param rawToken Refresh Token opaco cujo registro deve ser revogado
     */
    @Override
    public void revoke(String rawToken) {
        // Valores nulos ou vazios não possuem uma chave Redis válida.
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        // Deriva a chave do Redis a partir do hash do valor recebido.
        String tokenKey = redisConfig.refreshTokenKey(hash(rawToken));
        // Recupera o identificador da sessão associado ao registro do token.
        Object sessionId = stringRedisTemplate.opsForHash().get(tokenKey, "session_id");
        if (sessionId == null) {
            return;
        }
        // Executa o script Lua usando a chave do token e a chave da família.
        stringRedisTemplate.execute(
                REVOKE_SCRIPT,
                List.of(tokenKey, redisConfig.sessionFamilyKey(sessionId.toString())),
                sessionId.toString()
        );
    }
    /**
     * Retorna o tempo de validade configurado para novos Refresh Tokens.
     *
     * @return duração efetiva em milissegundos
     */
    @Override
    public long expirationEfetivaMillis() {
        return emissaoVigenteTtlMs();
    }

    // Valida e fornece a configuração interna de expiração usada pela emissão.
    private long emissaoVigenteTtlMs() {
        if (refreshExpirationMs <= 0) {
            throw new IllegalStateException("Configuração de expiração do refresh token inválida");
        }
        return refreshExpirationMs;
    }
    /**
     * Converte o identificador textual armazenado no Redis para um UUID.
     *
     * @param rawUserId texto do identificador do usuário
     * @return UUID correspondente
     * @throws IllegalArgumentException quando o texto não representa um UUID válido
     */
    private UUID parseUserId(String rawUserId) {
        return UUID.fromString(rawUserId);
    }
    /**
     * Calcula o identificador hexadecimal usado para localizar o token no Redis.
     *
     * @param rawToken valor opaco recebido ou gerado
     * @return hash SHA-256 representado em hexadecimal
     */
    private String hash(String rawToken) {
        try {
            // Aplica SHA-256 aos bytes UTF-8 do valor bruto.
            byte[] digest = MessageDigest
                    .getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo não disponível!", e);
        }
    }

    /**
     * Gera um valor opaco aleatório com 32 bytes produzidos por SecureRandom.
     *
     * @return token bruto codificado em Base64 URL-safe sem preenchimento
     */
    private String generateOpaqueToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }
}
