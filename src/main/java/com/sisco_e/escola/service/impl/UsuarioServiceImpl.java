package com.sisco_e.escola.service.impl;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.sisco_e.escola.api.dto.Rotation;
import com.sisco_e.escola.api.dto.AuthTokens;
import com.sisco_e.escola.api.dto.request.LoginRequestDto;
import com.sisco_e.escola.api.dto.request.UsuarioRequestDTO;
import com.sisco_e.escola.api.dto.response.LoginResponseDTO;
import com.sisco_e.escola.api.dto.response.UsuarioResponseDTO;
import com.sisco_e.escola.config.UsuarioDetailsService;
import com.sisco_e.escola.exception.CustomException;
import com.sisco_e.escola.service.JwtService;
import com.sisco_e.escola.service.RefreshTokenService;
import com.sisco_e.escola.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.sisco_e.escola.exception.CpfAlreadyExistsException;
import com.sisco_e.escola.exception.RegraNegocioException;
import com.sisco_e.escola.mapper.UsuarioMapper;
import com.sisco_e.escola.model.entity.Usuario;
import com.sisco_e.escola.model.repository.UsuarioRepository;
import com.sisco_e.escola.service.UsuarioService;

import jakarta.transaction.Transactional;

/**
 * TODO-list
 * [x] Autenticar usuario
 * [x] Salvar usuario
 * [] Validar usuario
 * [x] Validar cpf
 * [x] Validar email
 *
 * **/

@Service
@RequiredArgsConstructor
public class UsuarioServiceImpl implements UsuarioService {

	private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);


	private final UsuarioRepository usuarioRepository;
	private final UsuarioMapper usuarioMapper;
	private final PasswordEncoder passwordEncoder; // Injetado via construtor
	private final JwtService jwtService;
	private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokenService;
	private final UsuarioDetailsService usuarioDetailsService;

//    /**fazendo de forma manual ate a implemteção do com oa
//    thenticationManager **/
//	@Override
//	public LoginResponseDTO autenticar(LoginRequestDto loginRequest) {
//
//		var auth = authenticationManager.authenticate(
//				new UsernamePasswordAuthenticationToken(
//						loginRequest.getEmail(),
//						loginRequest.getPassword()));
//		UserDetails principal = (UserDetails) auth.getPrincipal();
//		return LoginResponseDTO.builder()
//				.email(principal.getUsername())
//				.build();
//	}


	@Override
	@Transactional
	public UsuarioResponseDTO cadastrarUsuario(UsuarioRequestDTO usuarioRequest) {
		/** se existe **/
		validarEmail(usuarioRequest.getEmail());
		validarCpf(usuarioRequest.getCpf());
//		usuarioRequest.setIsAtivo(true);
		/** Codifica antes de mapear para a entidade **/
		usuarioRequest.setPassword(passwordEncoder.encode(usuarioRequest.getPassword()));
		/** agora que está convertido... **/
		Usuario entity = usuarioMapper.dtoToEntity(usuarioRequest);
		entity.setIsAtivo(true);
		/** ...chamo o repository para salvar o dto convertido para entidade **/
		Usuario salvarUsuario = usuarioRepository.save(entity);
		return usuarioMapper.entityToDto(salvarUsuario);
	}

	@Override
	public void validarUsuario(UsuarioRequestDTO usuarioDto) {
		// TODO Auto-generated method stub

	}

	@Override
	public void validarEmail(String email) {
		boolean existeEmail = usuarioRepository.existsByEmail(email);
		if (existeEmail) {
			throw new RegraNegocioException("Verifique seu email. Dado não permitido para cadastro.");
		}
	}

	@Override
	public void validarCpf(String cpf) {
		boolean existeCpf = usuarioRepository.existsByCpf(cpf);
		if (existeCpf) {
			throw new CpfAlreadyExistsException("verifique seu CPF, Dado não permitido para cadastro.");
		}
	}

	@Override
	public List<UsuarioResponseDTO> buscarTodosOsUsuariosCadastrados() {
		return null;
	}

	@Override
	public Optional<UsuarioResponseDTO> buscarUsuarioPorId(UUID uuid) {
		return null;
	}

	@Override
	public UsuarioResponseDTO atualizarUsuario(UsuarioRequestDTO usuario) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Optional<UsuarioResponseDTO> buscarUsuarioPorEmail(String email) {
		return null;
	}

	@Override
	public Optional<UsuarioResponseDTO> buscarUsuarioPorNome(String nomeCompleto) {
		return null;//usuarioRepository.findByNomeCompleto(nomeCompleto).map(usuarioMapper::entityToRequestDto);
	}

	@Override
	public Optional<UsuarioResponseDTO> buscarUsuarioPorCpf(String cpf) {
		return null;//usuarioRepository.findByCpf(cpf).map(usuarioMapper::entityToRequestDto);
	}

	@Override
	public List<UsuarioResponseDTO> buscarUsuarioPorParteDoNome(String parteDoNome) {
		return null;
	}

	@Override
	public void deletarUsuario(UUID uuid) {
		usuarioRepository.deleteById(uuid);
	}

	@Override
	public UsuarioResponseDTO atualizarPerfilUsuario(UsuarioRequestDTO usuario) {
		// TODO Auto-generated method stub
		return null;
	}

	/**
	 * Troca um token de atualização (refresh token) por um novo par de tokens.
	 * O token de atualização fornecido é consumido: um novo token é retornado
	 * e deve substituí-lo no cliente.
	 */
	@Override
	public AuthTokens refresh(String refreshToken) {
		Rotation rotation = refreshTokenService.rotate(refreshToken);
		UUID userId = UUID.fromString(rotation.userId());

		Usuario usuario = usuarioRepository.findByUuid(userId)
				.orElseThrow(() ->
						new CustomException("Usuário não encontrado", HttpStatus.NOT_FOUND));
		SecurityUser userDetails = usuarioDetailsService.loadUserByUsername(usuario.getEmail());
		String accessToken = jwtService.generateToken(userDetails);
		log.info("Refreshed tokens for user: {}", usuario.getEmail());

		return new AuthTokens(
				accessToken,
				rotation.newRefreshToken(),
				jwtService.getValidityInSeconds(),
				rotation.refreshExpiresInMillis()
		);
	}

	/** Revoga um token de atualização, de modo que ele não possa mais ser trocado. */
	@Override
	public void logout(String refreshToken) {
		refreshTokenService.revoke(refreshToken);
	}
}
