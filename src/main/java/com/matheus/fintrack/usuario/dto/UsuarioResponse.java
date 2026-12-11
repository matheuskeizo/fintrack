package com.matheus.fintrack.usuario.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Usuário cadastrado (a senha nunca é devolvida)")
public record UsuarioResponse(
        @Schema(description = "Identificador do usuário", example = "1") Long id,
        @Schema(description = "Nome do usuário", example = "Matheus Keizo") String nome,
        @Schema(description = "E-mail, sempre em minúsculas", example = "matheus@email.com") String email,
        @Schema(description = "Momento do cadastro (UTC)", example = "2026-11-24T17:00:00Z") Instant criadoEm) {
}
