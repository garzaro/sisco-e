package com.sisco_e.escola.service;

import java.util.List;
import java.util.UUID;

import com.sisco_e.escola.api.dto.request.LoginRequestDto;
import com.sisco_e.escola.api.dto.request.UsuarioRequestDTO;
import com.sisco_e.escola.api.dto.AuthTokens;
import com.sisco_e.escola.api.dto.response.LoginResponseDTO;
import com.sisco_e.escola.api.dto.response.UsuarioResponseDTO;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public interface UsuarioService {
	/*Autenticao do usuario na base*/
//	LoginResponseDTO autenticar(LoginRequestDto loginRequest);

	UsuarioResponseDTO cadastrarUsuario(UsuarioRequestDTO usuarioRequest);

	/**validar ver se ja existe usuario na base*/
    void validarUsuario(UsuarioRequestDTO usuarioDto);
    
    /*ver se existe o email ou email na base*/
    void validarEmail(String email);
    
    /*ver se existe o cpf na base*/
    void validarCpf(String cpf);

	/*Deletar o usuario da base*/
	void deletarUsuario(UUID uuid);

	/*Buscar todos os usuarios cadastrados na base de dados*/
	List<UsuarioResponseDTO> buscarTodosOsUsuariosCadastrados();

	/*Buscar o usuario por uuid na base*/
	Optional<UsuarioResponseDTO> buscarUsuarioPorId(UUID uuid);

	/*atualizar o usuario*/
	UsuarioResponseDTO atualizarUsuario(UsuarioRequestDTO usuario);

	/*Buscar o usuario por email na base*/
	Optional<UsuarioResponseDTO> buscarUsuarioPorEmail(String email);

	/*Buscar o usuario por nome na base*/
	Optional<UsuarioResponseDTO> buscarUsuarioPorNome(String nomeCompleto);

	/*Buscar o usuario por cpf na base*/
	Optional<UsuarioResponseDTO> buscarUsuarioPorCpf(String cpf);

	/*Buscar o usuario por parte do nome na base*/
	List<UsuarioResponseDTO> buscarUsuarioPorParteDoNome(String parteDoNome);

	/*Atualizar as informações do usuario*/
	UsuarioResponseDTO atualizarPerfilUsuario(UsuarioRequestDTO usuario);

	AuthTokens refresh(String refreshToken);

	void logout(String refreshToken);
}
