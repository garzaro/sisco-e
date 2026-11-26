package com.sisco_e.escola.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.sisco_e.escola.api.dto.request.ProvedorInternetRequestDTO;
import com.sisco_e.escola.api.dto.response.ProvedorInternetResponseDTO;

public interface ProvedorInternetService {

	ProvedorInternetResponseDTO cadastrarProvedorInternet(ProvedorInternetRequestDTO provedorInternetRequestDto);

	void validarProvedorInternet(ProvedorInternetRequestDTO provedorInternetRequestDto);

	List<ProvedorInternetResponseDTO> buscarTodosProvedoresInternetCadastrados();

	Optional<ProvedorInternetResponseDTO> buscarProvedorInternetPorId(UUID uuid);

	Optional<ProvedorInternetResponseDTO> buscarProvedorInternetPorNome(String nomeProvedor);

	Optional<ProvedorInternetResponseDTO> buscarProvedorInternetPorCnpj(String cnpj);

	List<ProvedorInternetResponseDTO> buscarProvedoresInternetPorParteDoNome(String parteNomeProvedor);

	ProvedorInternetResponseDTO atualizarProvedorInternet(ProvedorInternetRequestDTO provedorInternetRequestDto);

	void deletarProvedorInternet(UUID uuid);

	Optional<ProvedorInternetResponseDTO> obterProvedorInternetPorId(UUID uuid);
}
