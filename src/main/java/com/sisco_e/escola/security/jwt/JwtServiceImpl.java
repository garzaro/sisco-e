package com.sisco_e.escola.security.jwt;

import com.sisco_e.escola.service.JwtService;
import com.sisco_e.escola.security.SecurityUser;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Esta implementação é responsável por assinar o token usando uma chave secreta,
 * extrair o nome de usuário (subject) e validar se o token expirou ou é inválido.
 *
 * TODO-list
 * [] Verificar o tempo de access token e refreshtoken, ste deve ser maior - 7 dias.
 * [x] Gerartoken
 * [x] Extracao - obterClaims
 * [x] Validar token - isTokenValid
 * [x] Retorno de sub - obterUsernameLogin
 * **/

@Service
public class JwtServiceImpl implements JwtService {
    
    private static final String ISSUER = "Sisco-E";
    private final SecretKey signingKey;
    private final long expirationMs;

    private static final Logger logger = LoggerFactory.getLogger(JwtService.class);

    public JwtServiceImpl(
            @Value("${app.security.jwt.jwtSecretKey}") String secret,
            @Value("${app.security.jwt.jwtExpirationMs}") long accessTokenExpirationMs
    ){
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("Secret Key não configurada. Verifique as variáveis de ambiente!");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = accessTokenExpirationMs;
    }

    @Override
    public String generateToken(SecurityUser usuario) {
        String username = usuario.getUsername();
        Instant agora =  Instant.now();
        Instant dataExpiracao = agora.plusMillis(expirationMs);

        String horaFormatada = DateTimeFormatter
                .ofPattern("HH:mm:ss")
                .withZone(ZoneOffset.UTC)
                .format(dataExpiracao);

        logger.debug("Subject (email) gravado no token: {}", username);
        String jti = UUID.randomUUID().toString();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(username)
                .claim("uuid", usuario.getUuid().toString())
                .id(jti)
                .issuedAt(Date.from(agora))
                .expiration(Date.from(dataExpiracao))
                .claim("horaExpiração", horaFormatada)
                .signWith(signingKey)
                .compact();
    }

    /**extração de usuario**/
    @Override
    public Claims obterClaims(String token) throws JwtException, IllegalArgumentException {
        return Jwts
                .parser()
                .requireIssuer(ISSUER)
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @Override
    public Optional<String> obterSubjectAccessToken(String token) {
        try {
            return Optional.ofNullable(obterClaims(token).getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean isTokenValid(String token, UserDetails userDetails) {
        try {
            if (!(userDetails instanceof SecurityUser user)) return false;
            Claims claims = obterClaims(token);
            String email = claims.getSubject(); // email gravado na criaçãõ do token
            return email != null
                    && email.equals(user.getUsername())
                    && user.getUuid().toString()
                    .equals(claims.get("uuid", String.class))
                    && claims.getExpiration() != null; //apenas confirma que existe um valor de expiração no objeto retornado
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public long getValidityInSeconds() {
        return expirationMs / 1000;
    }

    @Override
    public String obterUsernameLogin(String token) {
        Claims claims = obterClaims(token);
        return claims.getSubject();
    }
}

//@Override
//public String generateToken(SecurityUser usuario) {
//    String username = usuario.getUsername();
//    Instant agora =  Instant.now();
//    Instant dataExpiracao = agora.plusMillis(expirationMs);
//
//    String horaFormatada = DateTimeFormatter
//            .ofPattern("HH:mm:ss")
//            .withZone(ZoneOffset.UTC)
//            .format(dataExpiracao);
//
//    logger.debug("Subject (email) gravado no token: {}", username);
//    String jti = UUID.randomUUID().toString();
//    return Jwts.builder()
//            .issuer(ISSUER)
//            .subject(username)
//            .claim("uuid", usuario.getUuid().toString())
//            .id(jti)
//            .issuedAt(Date.from(agora))
//            .expiration(Date.from(dataExpiracao))
//            .claim("horaExpiração", horaFormatada)
//            .signWith(signingKey)
//            .compact();
//}