package com.sisco_e.escola.service;


import io.jsonwebtoken.Claims;

import java.util.Optional;

import com.sisco_e.escola.security.SecurityUser;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Contrato do serviço JWT da aplicação.
 * Responsabilidades:
 * Geração de tokens assinados com HMAC-SHA
 * Extração e validação de claims
 * Verificação de assinatura, ISSUER e expiração
 * Retornar o login do usuario
 * O {@link com.cleber.financas.security.JwtAuthenticationFilter} consome este serviço
 * para autenticar cada requisição.
 */
public interface JwtService {

    /**
     * Gera e retorna um token JWT com dado do usuario como subject e outras infomrações.
     * Usado internamente pelo filtro de autenticação e pelo endpoint de login.
     */
    String generateToken(SecurityUser usuario);
//
//    // Retorna o subject (login do usuario) do token de acesso, se válido e não expirado, no filtro.
//    Optional<String> obterSubjectAccessToken(String token);

    /**
     * retornar todas as informações contidas no token, - subject, nome, uuid, etc...
     * ao decodificar verifica se o usuario possui acesso a api
     **/
    Claims obterClaims(String token);

    Optional<String> obterSubjectAccessToken(String token);

    /**
     * Retorna {@code true} se o token for válido, não expirado e pertencer ao usuário.
     */
    boolean isTokenValid(String token, UserDetails userDetails);

    long getValidityInSeconds();

    /**
     * atraves do token retorna detalhes do usaurio que esta tentando acessar a aplicação
     * douglas colocou String
     **/
    String obterUsernameLogin(String token);

}
