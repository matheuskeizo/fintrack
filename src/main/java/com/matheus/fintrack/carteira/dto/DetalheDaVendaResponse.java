package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Como ficou o resultado de uma venda, pelo preço médio")
public record DetalheDaVendaResponse(
        @Schema(description = "Preço médio por unidade na hora da venda, já com as taxas das compras (R$)", example = "35.0000")
        BigDecimal precoMedioPago,
        @Schema(description = "Quanto se pagou pelas unidades vendidas (R$)", example = "1750.0000")
        BigDecimal custoDaVenda,
        @Schema(description = "Quanto entrou: quantidade x preço menos as taxas da venda (R$)", example = "2245.1000")
        BigDecimal valorRecebido,
        @Schema(description = "Lucro (ou prejuízo, se negativo) da venda: valor recebido menos o custo (R$)", example = "495.1000")
        BigDecimal lucro,
        @Schema(description = "Lucro sobre o custo, em %. Nulo se o custo for zero", example = "28.2914")
        BigDecimal lucroPercentual) {
}
