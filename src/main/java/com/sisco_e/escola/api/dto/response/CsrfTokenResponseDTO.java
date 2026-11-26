package com.sisco_e.escola.api.dto.response;

/** Token CSRF entregue ao cliente; não é credencial de autenticação. */
public record CsrfTokenResponseDTO(String token, String headerName) {
}
