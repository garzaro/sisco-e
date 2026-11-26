package com.sisco_e.escola.service.impl;

import com.sisco_e.escola.api.dto.AuthTokens;
import com.sisco_e.escola.api.dto.Rotation;
import com.sisco_e.escola.config.UsuarioDetailsService;
import com.sisco_e.escola.mapper.UsuarioMapper;
import com.sisco_e.escola.model.entity.Usuario;
import com.sisco_e.escola.model.repository.UsuarioRepository;
import com.sisco_e.escola.security.SecurityUser;
import com.sisco_e.escola.service.JwtService;
import com.sisco_e.escola.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceImplRefreshTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private UsuarioMapper usuarioMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private UsuarioDetailsService usuarioDetailsService;

    @InjectMocks
    private UsuarioServiceImpl usuarioService;

    @Test
    void refreshFindsUserByUuidAndReturnsRotatedTokens() {
        UUID userId = UUID.randomUUID();
        String email = "user@example.com";
        String rawRefreshToken = "old-refresh-token";
        Rotation rotation = new Rotation(userId.toString(), "new-refresh-token", 120_000L);
        Usuario usuario = Usuario.builder().uuid(userId).email(email).build();
        SecurityUser securityUser = new SecurityUser(
                userId,
                email,
                "encoded-password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        when(refreshTokenService.rotate(rawRefreshToken)).thenReturn(rotation);
        when(usuarioRepository.findByUuid(userId)).thenReturn(Optional.of(usuario));
        when(usuarioDetailsService.loadUserByUsername(email)).thenReturn(securityUser);
        when(jwtService.generateToken(securityUser)).thenReturn("new-access-token");
        when(jwtService.getValidityInSeconds()).thenReturn(300L);

        AuthTokens result = usuarioService.refresh(rawRefreshToken);

        assertThat(result).isEqualTo(new AuthTokens(
                "new-access-token",
                "new-refresh-token",
                300L,
                120_000L
        ));
        verify(usuarioRepository).findByUuid(userId);
    }
}
