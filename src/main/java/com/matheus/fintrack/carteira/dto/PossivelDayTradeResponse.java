package com.matheus.fintrack.carteira.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ativo comprado e vendido no mesmo dia: pode ser day trade, que não é calculado aqui")
public record PossivelDayTradeResponse(
        @Schema(example = "PETR4")
        String ticker,
        @Schema(example = "2026-11-20")
        LocalDate data) {
}
