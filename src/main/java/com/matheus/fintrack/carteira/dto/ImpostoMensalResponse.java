package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Estimativa de imposto de um mês que teve vendas")
public record ImpostoMensalResponse(
        @Schema(description = "Mês de apuração, AAAA-MM", example = "2026-11")
        String mes,
        @Schema(description = "Ações (swing trade)")
        ModalidadeDoImpostoResponse acoes,
        @Schema(description = "Fundos imobiliários")
        ModalidadeDoImpostoResponse fiis,
        @Schema(description = "Imposto estimado do mês, ações + FIIs (R$)", example = "0.0000")
        BigDecimal impostoTotal,
        @Schema(description = "Dias do mês com compra e venda do mesmo ativo (possível day trade)")
        List<PossivelDayTradeResponse> possiveisDayTrades) {
}
