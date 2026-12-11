package com.matheus.fintrack.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Token de acesso. Envie no cabeçalho Authorization: Bearer <token>")
public record TokenResponse(
        @Schema(description = "Tipo do token", example = "Bearer") String tipo,
        @Schema(description = "Token JWT assinado pela API", example = "eyJhbGciOiJIUzI1NiJ9...") String token,
        @Schema(description = "Validade do token em segundos", example = "3600") long expiraEmSegundos) {

    public static final String TIPO_BEARER = "Bearer";
}
