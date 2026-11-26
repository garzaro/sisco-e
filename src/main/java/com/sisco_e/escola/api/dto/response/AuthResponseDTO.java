package com.sisco_e.escola.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Metadados de autenticação; os tokens são enviados exclusivamente em cookies. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDTO {
    @Schema(description = "Tempo de vida do cookie de acesso, em segundos")
    private long expiresIn;
}
