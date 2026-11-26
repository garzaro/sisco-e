package com.sisco_e.escola.security;

import java.io.IOException;

import com.sisco_e.escola.service.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Filtro de Requisição JWT.
 * Lê o access token do cookie HttpOnly, valida-o e injeta a autenticação no contexto do Spring Security.
 * A sequência principal está correta
 * sequência lógica do filtro:
 * [x] Lê o cookie access_token.
 * [x] Extrai o JWT do cookie.
 * [x] Obtém o identificador do usuário.
 * [x] Carrega o usuário pelo UserDetailsService.
 * [x] Valida o token.
 * [x] Cria o objeto Authentication.
 * [x] Coloca a autenticação no SecurityContext.
 * [x] Continua a cadeia de filtros.
 * [] Só se for um problema real. O obterSubjectAccessToken devolve Optional, o que sugere
 * que ele já captura as exceções do jjwt e devolve vazio. Se capturar, o filtro está certo.
 * Teste com um token expirado e outro adulterado: se responder 401, não mude nada; se
 * responder 500, falta o try/catch.
 *
 *
 * Filtro JWT
 * 1. Recebe a requisição.
 * 2. Lê o cookie access_token.
 * 3. Valida assinatura e expiração.
 * 4. Configura o SecurityContext.
 * 5. Permite ou nega o acesso.
 *
 * **/

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final AuthCookieService authCookieService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String token = authCookieService.read(request, AuthCookieService.ACCESS_COOKIE);
        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        var subject = jwtService.obterSubjectAccessToken(token);
        if (subject.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        SecurityContext context = SecurityContextHolder.getContext();
        if (context.getAuthentication() == null) {
            try {
                UserDetails userDetails = userDetailsService
                        .loadUserByUsername(subject.get());
                if (userDetails.isEnabled() && jwtService
                        .isTokenValid(token, userDetails)) {
                    var authentication = new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    );
                    authentication.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request)
                    );
                    context.setAuthentication(authentication);
                }
            } catch (UsernameNotFoundException ex) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
