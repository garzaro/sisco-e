package com.sisco_e.escola.config;

import com.sisco_e.escola.exception.CustomAccessDeniedHandler;
import com.sisco_e.escola.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import lombok.RequiredArgsConstructor;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;

/**
 * TODO-list
 * []
 *
 * **/

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UsuarioDetailsService usuarioDetailsService;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    @Value("${app.security.cookie.secure:false}")
    private boolean cookieSecure;
    @Value("${app.security.cookie.same-site:Lax}")
    private String cookieSameSite;
    @Value("${app.security.cookie.domain:}")
    private String cookieDomain;
    @Value("${app.security.cookie.csrf-path:/api}")
    private String csrfCookiePath;
    @Value("${app.security.cors.allowed-origins:http://localhost:3000}")
    private String allowedOrigins;

	@Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .cors(cors ->
                        cors.configurationSource(corsConfigurationSource()))

                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                /**Regras de autorização de rotas - "/api/auth/sign-in", "/api/auth/join/sign-up"**/
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers(
                            "/api/auth/csrf",
                            "/api/auth/sign-in",
                            "/api/auth/join/sign-up",
                            "/api/auth/refresh",
                            "/api/auth/logout",
                            "/v3/api-docs/**",
                            "/swagger-ui/**",
                            "/swagger-ui.html"
                            ).permitAll() // rotas publicas
//                    .requestMatchers("/actuator/**").hasRole("ADMIN")
//	                .requestMatchers("/api/admin/**").hasAuthority("ADMIN")
                    .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json");
                            response.getWriter().write(
                                    "{\"error\":\"unauthenticated\",\"message\":\"Access token ausente ou inválido\"}"
                            );
                        })
                .accessDeniedHandler(customAccessDeniedHandler)) //403 user autenticado nao tem permissoes
                .addFilterBefore(jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class)

//                .headers(headers ->
//                        headers.frameOptions(frame -> frame.deny()))
                .authenticationProvider(authenticationProvider())
                .build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new
                DaoAuthenticationProvider(usuarioDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    /** Expõe o gerenciador de autenticação para o Controller **/
    @Bean
    AuthenticationManager authenticationManager(
            AuthenticationConfiguration config
    ) throws Exception {
        return config.getAuthenticationManager();
    }

     @Bean
     public PasswordEncoder passwordEncoder() {
         return new Argon2PasswordEncoder(
                 16,
                 32,
                 1,
                 1 << 16,
                 3
         );
     }

//    @Bean
//    PasswordEncoder passwordEncoder() {
//        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
//    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowCredentials(true);
        configuration.setAllowedHeaders(List.of(
                "Cache-Control",
                "Content-Type",
                "X-Requested-With",
                "Accept",
                "Origin",
                "Access-Control-Request-Method",
                "Access-Control-Request-Headers",
                "X-XSRF-TOKEN"
        ));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    private CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = new CookieCsrfTokenRepository();
        repository.setCookieName("XSRF-TOKEN");
        repository.setHeaderName("X-XSRF-TOKEN");
        repository.setCookiePath(csrfCookiePath);
        repository.setCookieCustomizer(cookie -> {
            cookie.sameSite(cookieSameSite).secure(cookieSecure);
            if (!cookieDomain.isBlank()) cookie.domain(cookieDomain);
        });
        return repository;
    }
}


// sameOrigin())) - Situação	SAMEORIGIN
//React incorpora uma página do próprio Sisco em iframe, mesma origem
//<iframe
//src="/relatorios/financeiros"
//title="Relatórios financeiros"
//        />

/**
 * Ativei CSRF com CookieCsrfTokenRepository do Spring Security em SecurityConfig.java.
 * O cliente deve chamar GET /api/auth/csrf e enviar o token recebido no cabeçalho
 * X-XSRF-TOKEN nas requisições mutáveis, incluindo login, refresh e logout. CORS aceita
 * esse cabeçalho e origens configuráveis.
 * **/