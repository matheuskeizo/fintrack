package com.matheus.fintrack.usuario.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Usuário cadastrado (a senha nunca é devolvida)")
public record UsuarioResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "Matheus Keizo") String nome,
        @Schema(description = "E-mail, sempre em minúsculas", example = "matheus@email.com") String email,
        @Schema(example = "2026-11-24T17:00:00Z") Instant criadoEm) {
}
