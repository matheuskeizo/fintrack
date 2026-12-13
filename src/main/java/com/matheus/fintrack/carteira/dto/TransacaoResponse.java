package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.matheus.fintrack.carteira.model.TipoTransacao;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Transação registrada e a posição resultante")
public record TransacaoResponse(
        @Schema(description = "Identificador da transação", example = "10")
        Long id,
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "COMPRA ou VENDA")
        TipoTransacao tipo,
        @Schema(description = "Quantidade negociada", example = "100")
        long quantidade,
        @Schema(description = "Preço unitário (R$)", example = "38.52")
        BigDecimal preco,
        @Schema(description = "Corretagem e taxas da operação (R$)", example = "4.90")
        BigDecimal taxas,
        @Schema(description = "Data da operação", example = "2026-11-20")
        LocalDate data,
        @Schema(description = "Posição do usuário neste ativo depois da transação")
        PosicaoAtualResponse posicaoAposTransacao) {
}
