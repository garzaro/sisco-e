package com.sisco_e.escola.config;

import com.sisco_e.escola.model.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import com.sisco_e.escola.security.SecurityUser;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * TODO-List
 * []
 * **/
@Service
@RequiredArgsConstructor
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    @Override
    public SecurityUser loadUserByUsername(String email) throws UsernameNotFoundException {
        return usuarioRepository.findByEmail(email)
                .filter(usuario -> Boolean.TRUE.equals(usuario.getIsAtivo()))
                .map(usuario -> new SecurityUser(
                        usuario.getUuid(),
                        usuario.getEmail(),
                        usuario.getPassword(),
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))
                ))
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Credenciais inválidas!"
                ));
    }
}
