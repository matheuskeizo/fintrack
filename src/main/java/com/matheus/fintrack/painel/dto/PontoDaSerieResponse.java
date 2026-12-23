package com.matheus.fintrack.painel.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

public record PontoDaSerieResponse(
        @Schema(example = "2026-11-24")
        LocalDate data,
        @Schema(description = "Fechamento em reais (R$). No último ponto é o preço atual", example = "38.52")
        BigDecimal fechamento) {
}
