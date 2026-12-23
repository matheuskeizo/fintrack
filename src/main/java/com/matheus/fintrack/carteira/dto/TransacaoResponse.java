package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.matheus.fintrack.carteira.model.TipoTransacao;

import io.swagger.v3.oas.annotations.media.Schema;

public record TransacaoResponse(
        @Schema(example = "10")
        Long id,
        @Schema(example = "PETR4")
        String ticker,
        TipoTransacao tipo,
        @Schema(example = "100")
        long quantidade,
        @Schema(example = "38.52")
        BigDecimal preco,
        @Schema(example = "4.90")
        BigDecimal taxas,
        @Schema(example = "2026-11-20")
        LocalDate data,
        @Schema(description = "Posição do usuário neste ativo depois da transação")
        PosicaoAtualResponse posicaoAposTransacao) {
}
