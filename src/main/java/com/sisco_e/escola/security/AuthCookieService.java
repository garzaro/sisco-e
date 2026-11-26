package com.sisco_e.escola.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Cria, lê e expira os cookies HTTP de access e refresh tokens, aplicando os atributos
 * configurados e o Max-Age de cada token. É chamado pelo AuthController nos fluxos de
 * login, renovação e logout, e pelo JwtAuthenticationFilter para ler o cookie de access.
 */
@Component
public class AuthCookieService {

    public static final String ACCESS_COOKIE = "access_token";
    public static final String REFRESH_COOKIE = "refresh_token";

    private final boolean secure;
    private final String sameSite;
    private final String domain;
    private final String accessPath;
    private final String refreshPath;

    /** Recebe do Spring a política de segurança, domínio e paths dos cookies de autenticação. */
    public AuthCookieService(
            @Value("${app.security.cookie.secure:false}") boolean secure,
            @Value("${app.security.cookie.same-site:Strict}") String sameSite,
            @Value("${app.security.cookie.domain:}") String domain,
            @Value("${app.security.cookie.access-path:/api}") String accessPath,
            @Value("${app.security.cookie.refresh-path:/api/auth}") String refreshPath
    ) {
        this.secure = secure;
        this.sameSite = sameSite;
        this.domain = domain;
        this.accessPath = accessPath;
        this.refreshPath = refreshPath;
    }

    /**
     * Monta o cookie HttpOnly do access token com seu próprio Max-Age.
     * Chamador: AuthController, ao responder login ou renovação; o controller adiciona o
     * {@code ResponseCookie} ao cabeçalho {@code Set-Cookie}.
     */
    public ResponseCookie writeAccessCookie(String token, Duration maxAge) {
        return buildCookie(ACCESS_COOKIE, token, maxAge, accessPath);
    }

    /**
     * Monta o cookie HttpOnly do refresh token com seu próprio Max-Age.
     * Chamador: AuthController, ao responder login ou renovação; o controller adiciona o
     * {@code ResponseCookie} ao cabeçalho {@code Set-Cookie}.
     */
    public ResponseCookie writeRefreshCookie(String token, Duration maxAge) {
        return buildCookie(REFRESH_COOKIE, token, maxAge, refreshPath);
    }

    /**
     * Lê o valor do cookie solicitado, ou {@code null} quando não estiver presente.
     * Chamadores: AuthController, para refresh/logout, e JwtAuthenticationFilter,
     * para o access token.
     */
    public String read(HttpServletRequest request, String cookieName) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> cookieName.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    /**
     * Cria cookies expirados para remover access e refresh tokens do navegador.
     * Chamador: AuthController, no logout; o controller adiciona ambos ao cabeçalho
     * {@code Set-Cookie}.
     */
    public List<ResponseCookie> clearCookies() {
        return List.of(
                buildCookie(ACCESS_COOKIE, "", Duration.ZERO, accessPath),
                buildCookie(REFRESH_COOKIE, "", Duration.ZERO, refreshPath)
        );
    }

    /** Aplica atributos e path ao cookie; chamado pelos métodos de escrita e limpeza. */
    private ResponseCookie buildCookie(
            String name,
            String value,
            Duration maxAge,
            String path
    ) {
        Objects.requireNonNull(value);
        Objects.requireNonNull(maxAge);
        if (maxAge.isNegative()) {
            throw new IllegalArgumentException("A duração do cookie não pode ser negativa");
        }

        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(duracaoSegundosInteiros(maxAge));

        if (domain != null && !domain.isBlank()) {
            builder.domain(domain);
        }
        return builder.build();
    }

    /** Arredonda Max-Age para cima, pois cookies representam essa duração em
     *  segundos inteiros.
     *  */
    private Duration duracaoSegundosInteiros(Duration duration) {
        if (duration.isZero()) {
            return Duration.ZERO;
        }
        long seconds = duration.getSeconds() + (duration.getNano() == 0 ? 0 : 1);
        return Duration.ofSeconds(seconds);
    }
}
