package com.sisco_e.escola.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sisco_e.escola.model.entity.Usuario;
import com.sisco_e.escola.model.repository.EscolaRepository;
import com.sisco_e.escola.model.repository.ProvedorInternetRepository;
import com.sisco_e.escola.model.repository.UsuarioRepository;
import com.sisco_e.escola.security.SecurityUser;
import com.sisco_e.escola.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;
import java.util.UUID;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@DisplayName("SecurityIntegrationTest - Testes de Integração de Segurança")
class SecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @MockitoBean
    private EscolaRepository escolaRepository;

    @MockitoBean
    private ProvedorInternetRepository provedorInternetRepository;

    /** Bean real da aplicação: os testes geram tokens de verdade (mesma chave do contexto). **/
    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("I-01: rota protegida sem token deve retornar 401")
    void rotaProtegida_SemToken_Retorna401() throws Exception {
        mockMvc.perform(get("/api/escola"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I-02: rota protegida com token malformado deve retornar 401")
    void rotaProtegida_TokenInvalido_Retorna401() throws Exception {
        mockMvc.perform(get("/api/escola")
                .header("Authorization", "Bearer token-invalido"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I-04: rota pública deve retornar 200 sem token")
    void rotaPublica_SemToken_Retorna200() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("I-06: login com senha errada deve retornar 401")
    void login_SenhaErrada_Retorna401() throws Exception {
        String email = "admin@test.com";
        Usuario usuario = Usuario.builder()
                .uuid(UUID.randomUUID())
                .email(email)
                .password(passwordEncoder.encode("SenhaCorreta123!"))
                .isAtivo(true)
                .build();
        
        when(usuarioRepository.findByEmail(email)).thenReturn(Optional.of(usuario));

        String loginJson = "{\"email\":\"" + email + "\", \"password\":\"SenhaErrada123!\"}";
        mockMvc.perform(post("/api/auth/sign-in")
                .contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie("XSRF-TOKEN", "csrf-test-token"))
                .header("X-XSRF-TOKEN", "csrf-test-token")
                .content(loginJson))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I-07: rota protegida com access token real deve retornar 200")
    void rotaProtegida_AccessTokenReal_Retorna200() throws Exception {
        String email = "user-access@test.com";
        UUID userUuid = UUID.randomUUID();
        Usuario usuario = Usuario.builder()
                .uuid(userUuid)
                .email(email)
                .password("$argon2id$v=19$m=65536,t=3,p=1$c29tZXNhbHQ$P1/S+8n/S+8n/S+8n/S+8n/S+8n/S+8n/S+8n/S+8")
                .isAtivo(true)
                .build();
        when(usuarioRepository.findByEmail(email)).thenReturn(Optional.of(usuario));
        when(escolaRepository.findAll(any(Pageable.class))).thenReturn(Page.empty());

        SecurityUser user = new SecurityUser(
                userUuid,
                email,
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        String accessToken = jwtService.generateToken(user);

        mockMvc.perform(get("/api/escola")
                        .cookie(new Cookie("access_token", accessToken)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("I-08: Bearer não autentica; somente cookie access_token é aceito")
    void rotaProtegida_RefreshTokenReal_Retorna401() throws Exception {
        String email = "user-refresh@test.com";
        String refreshToken = "opaque-refresh-token-not-a-jwt";

        mockMvc.perform(get("/api/escola")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I-09: /api/auth/refresh com access token no corpo deve retornar 401 (antes do Redis)")
    void refresh_ComAccessTokenNoCorpo_Retorna401() throws Exception {
        String email = "user-refresh-body@test.com";
        SecurityUser user = new SecurityUser(
                UUID.randomUUID(),
                email,
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        String accessToken = jwtService.generateToken(user);

        String body = "{\"refreshToken\": \"" + accessToken + "\"}";
        String csrfToken = "csrf-test-token";
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header("X-XSRF-TOKEN", csrfToken)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("I-10: endpoint CSRF entrega token e cookie HttpOnly")
    void csrf_EmiteTokenECookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = new ObjectMapper().readTree(result.getResponse().getContentAsString());
        String token = json.get("token").asText();
        assertThat(token).isNotBlank();
        assertThat(json.get("headerName").asText()).isEqualTo("X-XSRF-TOKEN");

        Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();
        assertThat(csrfCookie.getValue()).isEqualTo(token);
        assertThat(csrfCookie.isHttpOnly()).isTrue();
        assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .anySatisfy(cookie -> assertThat(cookie)
                        .contains("XSRF-TOKEN=")
                        .contains("HttpOnly"));
    }

    @Test
    @DisplayName("I-11: POST sem token CSRF é rejeitado")
    void login_SemCsrf_Retorna403() throws Exception {
        mockMvc.perform(post("/api/auth/sign-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@test.com\",\"password\":\"senha-valida\"}"))
                .andExpect(status().isForbidden());
    }
}
