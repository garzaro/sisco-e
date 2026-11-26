package com.sisco_e.escola.service.impl;

import com.sisco_e.escola.config.UsuarioDetailsService;
import com.sisco_e.escola.exception.CpfAlreadyExistsException;
import com.sisco_e.escola.exception.RegraNegocioException;
import com.sisco_e.escola.mapper.UsuarioMapper;
import com.sisco_e.escola.model.repository.UsuarioRepository;
import com.sisco_e.escola.service.JwtService;
import com.sisco_e.escola.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceImplTest {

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
    void devePermitirEmailAindaNaoCadastrado() {
        when(usuarioRepository.existsByEmail("usuario@gmail.com")).thenReturn(false);

        assertDoesNotThrow(() -> usuarioService.validarEmail("usuario@gmail.com"));
    }

    @Test
    void deveLancarErroQuandoEmailJaCadastrado() {
        when(usuarioRepository.existsByEmail("usuario@gmail.com")).thenReturn(true);

        RegraNegocioException exception = assertThrows(
                RegraNegocioException.class,
                () -> usuarioService.validarEmail("usuario@gmail.com")
        );

        assertEquals("Verifique seu email. Dado não permitido para cadastro.", exception.getMessage());
    }

    @Test
    void deveLancarErroQuandoCpfJaCadastrado() {
        when(usuarioRepository.existsByCpf("12345678901")).thenReturn(true);

        CpfAlreadyExistsException exception = assertThrows(
                CpfAlreadyExistsException.class,
                () -> usuarioService.validarCpf("12345678901")
        );

        assertEquals("verifique seu CPF, Dado não permitido para cadastro.", exception.getMessage());
    }
}
