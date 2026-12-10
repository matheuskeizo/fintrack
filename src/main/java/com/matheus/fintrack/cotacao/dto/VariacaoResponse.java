package com.matheus.fintrack.cotacao.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Variação de preço de um ativo em um período")
public record VariacaoResponse(
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "Período pedido (número seguido de d, m ou a: dias, meses, anos)", example = "7d")
        String periodo,
        @Schema(description = "Preço no início do período (R$)", example = "36.00")
        BigDecimal precoInicial,
        @Schema(description = "Preço mais recente (R$)", example = "38.52")
        BigDecimal precoFinal,
        @Schema(description = "Diferença entre o preço final e o inicial (R$)", example = "2.52")
        BigDecimal variacaoAbsoluta,
        @Schema(description = "Variação em %, com 4 casas decimais", example = "7.0000")
        BigDecimal variacaoPercentual,
        @Schema(description = "Momento da cotação usada como início (UTC)", example = "2026-11-17T17:00:00Z")
        Instant inicioEm,
        @Schema(description = "Momento da cotação usada como fim (UTC)", example = "2026-11-24T17:00:00Z")
        Instant fimEm,
        @Schema(description = "false quando o histórico guardado é mais curto que o período pedido e foi usada a cotação mais antiga disponível", example = "true")
        boolean periodoCompleto) {
}
