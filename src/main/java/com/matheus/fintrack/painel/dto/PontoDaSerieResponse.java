package com.matheus.fintrack.painel.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Um ponto do gráfico: o fechamento de um dia")
public record PontoDaSerieResponse(
        @Schema(description = "Dia do pregão (AAAA-MM-DD)", example = "2026-11-24")
        LocalDate data,
        @Schema(description = "Fechamento em reais (R$). No último ponto é o preço atual", example = "38.52")
        BigDecimal fechamento) {
}
