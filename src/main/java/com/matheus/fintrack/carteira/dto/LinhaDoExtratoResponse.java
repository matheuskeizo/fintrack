package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.model.TipoTransacao;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Uma compra ou venda do histórico")
public record LinhaDoExtratoResponse(
        @Schema(description = "Identificador da transação", example = "10")
        Long id,
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "Nome do ativo", example = "Petrobras PN")
        String nome,
        @Schema(description = "ACAO ou FII")
        TipoAtivo tipoAtivo,
        @Schema(description = "COMPRA ou VENDA")
        TipoTransacao tipo,
        @Schema(description = "Quantidade negociada", example = "100")
        long quantidade,
        @Schema(description = "Preço unitário (R$)", example = "45.0000")
        BigDecimal preco,
        @Schema(description = "Corretagem e taxas (R$)", example = "4.9000")
        BigDecimal taxas,
        @Schema(description = "Compra: quanto saiu do bolso (quantidade x preço + taxas). Venda: quanto entrou (quantidade x preço - taxas)",
                example = "4504.9000")
        BigDecimal valorTotal,
        @Schema(description = "Data da operação", example = "2026-11-20")
        LocalDate data,
        @Schema(description = "Resultado da venda. Nulo nas compras")
        DetalheDaVendaResponse venda) {
}
