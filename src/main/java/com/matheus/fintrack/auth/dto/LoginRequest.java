package com.matheus.fintrack.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Credenciais para entrar na API")
public record LoginRequest(
        @Schema(description = "E-mail cadastrado (maiúsculas e minúsculas não importam)", example = "matheus@email.com")
        @NotBlank @Size(max = 150) String email,
        @Schema(description = "Senha da conta", example = "senha-forte-123")
        @NotBlank @Size(max = 72) String senha) {
}
