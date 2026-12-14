package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Totais das transações que passaram pelos filtros (todas as páginas, não só a atual)")
public record ResumoDoExtratoResponse(
        @Schema(description = "Quantidade de compras", example = "3")
        int compras,
        @Schema(description = "Quantidade de vendas", example = "2")
        int vendas,
        @Schema(description = "Total gasto nas compras, com taxas (R$)", example = "9000.0000")
        BigDecimal totalComprado,
        @Schema(description = "Total recebido nas vendas, já sem as taxas (R$)", example = "5000.0000")
        BigDecimal totalVendido,
        @Schema(description = "Quanto se pagou pelo que foi vendido (R$)", example = "4200.0000")
        BigDecimal custoDasVendas,
        @Schema(description = "Lucro realizado nas vendas: total vendido menos o custo (R$)", example = "800.0000")
        BigDecimal lucroRealizado,
        @Schema(description = "Soma das taxas de todas as transações (R$)", example = "29.4000")
        BigDecimal totalTaxas) {
}
