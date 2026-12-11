package com.matheus.fintrack.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Dados para criar uma conta")
public record RegistroRequest(
        @Schema(description = "Nome do usuário", example = "Matheus Keizo")
        @NotBlank @Size(max = 100) String nome,
        @Schema(description = "E-mail, único no sistema. Também recebe os alertas de preço", example = "matheus@email.com")
        @NotBlank @Email @Size(max = 150) String email,
        @Schema(description = "Senha com 8 a 72 caracteres. É guardada com BCrypt, nunca em texto puro", example = "senha-forte-123")
        @NotBlank @Size(min = 8, max = 72) String senha) {
}
