package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.model.TipoTransacao;

import io.swagger.v3.oas.annotations.media.Schema;

public record LinhaDoExtratoResponse(
        @Schema(example = "10")
        Long id,
        @Schema(example = "PETR4")
        String ticker,
        @Schema(example = "Petrobras PN")
        String nome,
        TipoAtivo tipoAtivo,
        TipoTransacao tipo,
        @Schema(example = "100")
        long quantidade,
        @Schema(example = "45.0000")
        BigDecimal preco,
        @Schema(example = "4.9000")
        BigDecimal taxas,
        @Schema(description = "Compra: quanto saiu do bolso (quantidade x preço + taxas). Venda: quanto entrou (quantidade x preço - taxas)",
                example = "4504.9000")
        BigDecimal valorTotal,
        @Schema(example = "2026-11-20")
        LocalDate data,
        @Schema(description = "Resultado da venda. Nulo nas compras")
        DetalheDaVendaResponse venda) {
}
