package com.sisco_e.escola.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sisco_e.escola.model.entity.Usuario;
import com.sisco_e.escola.model.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(properties = "app.security.redis.key-prefix=test:auth:integration")
@DisplayName("AuthFlowIntegrationTest - ciclo HTTP de autenticação")
class AuthFlowIntegrationTest {

    private static final String PREFIX = "test:auth:integration";
    private static final String CSRF = "csrf-test-token";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final String EMAIL = "flow@test.com";
    private static final String PASSWORD = "SenhaCorreta123!";

    @Autowired private WebApplicationContext context;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StringRedisTemplate redis;

    @MockitoBean private UsuarioRepository usuarioRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        Usuario usuario = Usuario.builder()
                .uuid(USER_ID)
                .email(EMAIL)
                .password(passwordEncoder.encode(PASSWORD))
                .isAtivo(true)
                .build();
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByUuid(USER_ID)).thenReturn(Optional.of(usuario));
    }

    @AfterEach
    void cleanRedis() {
        Set<String> keys = redis.keys(PREFIX + ":*");
        if (keys != null && !keys.isEmpty()) redis.delete(keys);
    }

    private MvcResult login() throws Exception {
        return mockMvc.perform(post("/api/auth/sign-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .header("X-XSRF-TOKEN", CSRF)
                        .content("{\"email\":\"" + EMAIL
                                + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private List<String> cookies(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
    }

    private String cookieValue(MvcResult result, String name) {
        return cookies(result).stream()
                .filter(header -> header.startsWith(name + "="))
                .findFirst()
                .map(header -> {
                    String value = header.substring(name.length() + 1);
                    int end = value.indexOf(';');
                    return end >= 0 ? value.substring(0, end) : value;
                })
                .orElseThrow();
    }

    @Test
    @DisplayName("Login emite ambos os cookies HttpOnly e o JSON contém somente o email")
    void login_EmiteCookiesEJsonSemTokens() throws Exception {
        MvcResult result = login();

        JsonNode body = new ObjectMapper().readTree(result.getResponse().getContentAsString());
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get("email").asText()).isEqualTo(EMAIL);
        assertThat(body.toString()).doesNotContain("access_token", "refresh_token", "token");

        assertThat(cookies(result)).anySatisfy(cookie -> assertThat(cookie)
                .contains("access_token=").contains("HttpOnly")
                .contains("Path=/api").contains("Max-Age=86400"));
        assertThat(cookies(result)).anySatisfy(cookie -> assertThat(cookie)
                .contains("refresh_token=").contains("HttpOnly")
                .contains("Path=/api/auth").contains("Max-Age=604800"));
    }

    @Test
    @DisplayName("Refresh com cookie válido devolve corpo vazio e novos cookies")
    void refresh_RotacaoComCookieValido() throws Exception {
        String antigo = cookieValue(login(), AuthCookieService.REFRESH_COOKIE);

        MvcResult result = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, antigo))
                        .header("X-XSRF-TOKEN", CSRF))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).isEmpty();
        String novo = cookieValue(result, AuthCookieService.REFRESH_COOKIE);
        assertThat(novo).isNotBlank().isNotEqualTo(antigo);
        assertThat(cookieValue(result, AuthCookieService.ACCESS_COOKIE)).isNotBlank();
    }

    @Test
    @DisplayName("Refresh sem cookie e com cookie inválido retorna 401")
    void refresh_FalhasRetornam401() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .header("X-XSRF-TOKEN", CSRF))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, "token-inexistente"))
                        .header("X-XSRF-TOKEN", CSRF))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Logout revoga a família, expira os cookies e invalida o refresh usado")
    void logout_RevogaEExpiraCookies() throws Exception {
        String refresh = cookieValue(login(), AuthCookieService.REFRESH_COOKIE);

        MvcResult result = mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, refresh))
                        .header("X-XSRF-TOKEN", CSRF))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).isEmpty();
        assertThat(cookies(result)).anySatisfy(c -> assertThat(c)
                .contains("access_token=").contains("Max-Age=0"));
        assertThat(cookies(result)).anySatisfy(c -> assertThat(c)
                .contains("refresh_token=").contains("Max-Age=0"));
        assertThat(redis.keys(PREFIX + ":family:*")).isNullOrEmpty();

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("XSRF-TOKEN", CSRF))
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, refresh))
                        .header("X-XSRF-TOKEN", CSRF))
                .andExpect(status().isUnauthorized());
    }
}
