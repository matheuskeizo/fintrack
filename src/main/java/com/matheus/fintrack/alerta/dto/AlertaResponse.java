package com.matheus.fintrack.alerta.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.matheus.fintrack.alerta.model.CondicaoAlerta;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Alerta de preço")
public record AlertaResponse(
        @Schema(description = "Identificador do alerta", example = "5")
        Long id,
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "ACIMA ou ABAIXO")
        CondicaoAlerta condicao,
        @Schema(description = "Preço que dispara o alerta (R$)", example = "40.0000")
        BigDecimal valorAlvo,
        @Schema(description = "true enquanto o alerta aguarda o disparo; false depois de disparado (cada alerta dispara uma vez só)", example = "true")
        boolean ativa,
        @Schema(description = "Momento da criação (UTC)", example = "2026-11-24T17:00:00Z")
        Instant criadoEm,
        @Schema(description = "Momento do disparo (UTC); nulo enquanto ativo", example = "2026-11-24T18:30:00Z", nullable = true)
        Instant disparadoEm,
        @Schema(description = "Preço que satisfez a condição (R$); nulo enquanto ativo", example = "40.1000", nullable = true)
        BigDecimal precoNoDisparo) {
}
