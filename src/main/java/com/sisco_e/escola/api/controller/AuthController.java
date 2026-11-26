package com.sisco_e.escola.api.controller;




import com.sisco_e.escola.api.dto.request.LoginRequestDto;
import com.sisco_e.escola.api.dto.request.UsuarioRequestDTO;
import com.sisco_e.escola.api.dto.response.ApiResponse;
import com.sisco_e.escola.api.dto.response.CsrfTokenResponseDTO;
import com.sisco_e.escola.api.dto.AuthTokens;
import com.sisco_e.escola.api.dto.response.LoginResponseDTO;
import com.sisco_e.escola.api.dto.response.UsuarioResponseDTO;
import com.sisco_e.escola.exception.InvalidRefreshTokenException;
import com.sisco_e.escola.security.AuthCookieService;
import com.sisco_e.escola.security.SecurityUser;
import com.sisco_e.escola.service.JwtService;
import com.sisco_e.escola.service.RefreshTokenService;
import com.sisco_e.escola.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.time.Duration;

/**controlador de autenticacao
 * [] Registro / Cadastro inicial (/auth/register), mantê-lo aqui centraliza a porta de entrada.
 * [x] Login (/auth/login)
 * [] Renovação de Token (/auth/refresh)
 * [] Logout ( qundo houver invalidação de refresh token)
 *
 * https://github.com/No-Country-simulation/g9-br-team-09/issues/114
 *
 * Refresh Token
 * Controller + Service
 * 1. Recebe a solicitação em /auth/refresh.
 * 2. Extrai o refresh token.
 * 3. O service consulta o armazenamento e valida o token.
 * 4. Verifica expiração, revogação e finalidade.
 * 5. Gera um novo access token e, preferencialmente, rotaciona o refresh token.
 *
 * /auth/login        -> AuthController (Gera o Token)
 * /auth/register     -> AuthController (Cria a conta e libera acesso)
 * /auth/refresh      -> AuthController (Renova o Access Token)
 * **/

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
FIZ A AUDITORIA DO REFREESH E DO ACCESS. VER FUNCIONAMENTO COM O CONTROLLER AUTH E RESOLVER O 403 AO SALVAR O USUARIO
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final UsuarioService usuarioService;
    private final AuthCookieService authCookieService;

    @Value("${app.security.jwt.refresh-expiration}")
    private long refreshExpirationMs;
    
    /**
     * Erros de validação e conflito são tratados pelo GlobalExceptionHandler por exemplo.
     * O Controller apenas recebe o DTO e delega ao Service. Nao deve saber dos detalhes da entidade e servico
     * Cadastra um novo usuário.
     */
    @PostMapping("/join/sign-up")
    public ResponseEntity<ApiResponse<UsuarioResponseDTO>> cadastrarUsuario(
            @RequestBody @Valid UsuarioRequestDTO usuarioDto){

        UsuarioResponseDTO usuarioCriado = usuarioService.cadastrarUsuario(usuarioDto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Usuário criado com sucesso!", usuarioCriado));
    }

    /**
     * Entrega apenas o token CSRF ao cliente; não é access/refresh token nem cria sessão.
     * O cookie XSRF-TOKEN é HttpOnly, por isso o valor volta no corpo para ser reenviado
     * em X-XSRF-TOKEN. O cadastro continua sem emissão de credenciais: tokens de
     * autenticação são gerados somente no login.
     */
    @GetMapping("/csrf")
    public CsrfTokenResponseDTO csrf(CsrfToken csrfToken) {
        String token = csrfToken.getToken();
        return new CsrfTokenResponseDTO(token, csrfToken.getHeaderName());
    }

    @PostMapping("/sign-in")
    public ResponseEntity<LoginResponseDTO> login(
        @RequestBody @Valid LoginRequestDto request) {
        //Autentica o usuário com base no email e senha fornecidos
        Authentication authentication = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken( request.getEmail(), request.getPassword()));
        // Obtém os detalhes do usuário autenticado
        Object principal = authentication.getPrincipal();
        // Verifica se o principal é uma instância de UserDetails
        if (!(principal instanceof SecurityUser securityUser)) {
            throw new IllegalStateException("A autenticação falhou");
        }
        // Gera o access token e o refresh token para o usuário autenticado
        String accessToken = jwtService.generateToken(securityUser);
        String refreshToken = refreshTokenService.generate(securityUser.getUuid());
        // O corpo contém apenas o email; os tokens são definidos nos cookies.
        LoginResponseDTO response = LoginResponseDTO.builder()
                .email(securityUser.getUsername())
                .build();
        // Retorna os tokens nos cookies e o corpo da resposta
        return ResponseEntity.ok()
        // Define os cookies de acesso e atualização na resposta HTTP 
                .header(HttpHeaders.SET_COOKIE,
                        authCookieService.writeAccessCookie(
                                accessToken, Duration.ofSeconds(jwtService.getValidityInSeconds())).toString(),
                        authCookieService.writeRefreshCookie(
                                refreshToken, Duration.ofMillis(refreshExpirationMs)).toString())
                .body(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<Void> refresh(HttpServletRequest request) {
       String refreshToken = authCookieService.read(request, AuthCookieService.REFRESH_COOKIE);
       if (refreshToken == null || refreshToken.isBlank()) {
           throw new InvalidRefreshTokenException("Refresh token ausente");
       }
       AuthTokens tokens = usuarioService.refresh(refreshToken);
       return ResponseEntity.ok()
               .header(HttpHeaders.SET_COOKIE,
                       authCookieService.writeAccessCookie(
                               tokens.accessToken(), Duration.ofSeconds(tokens.accessExpiresInSeconds())).toString(),
                       authCookieService.writeRefreshCookie(
                               tokens.refreshToken(), Duration.ofMillis(tokens.refreshExpiresInMillis())).toString())
               .build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        String refreshToken = authCookieService.read(request, AuthCookieService.REFRESH_COOKIE);
        if (refreshToken != null && !refreshToken.isBlank()) usuarioService.logout(refreshToken);
        HttpHeaders headers = new HttpHeaders();
        authCookieService.clearCookies()
                .forEach(cookie -> headers.add(HttpHeaders.SET_COOKIE, cookie.toString()));
        return ResponseEntity.noContent().headers(headers).build();
    }
}
