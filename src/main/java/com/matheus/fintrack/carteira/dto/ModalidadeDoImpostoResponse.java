package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Imposto estimado de uma modalidade (ações ou FIIs) em um mês")
public record ModalidadeDoImpostoResponse(
        @Schema(description = "Total vendido no mês, valor bruto (R$)", example = "18000.0000")
        BigDecimal totalVendas,
        @Schema(description = "Lucro (ou prejuízo, se negativo) das vendas do mês (R$)", example = "1200.0000")
        BigDecimal lucro,
        @Schema(description = "Verdadeiro se as vendas do mês ficaram dentro do limite de isenção", example = "true")
        boolean isento,
        @Schema(description = "Limite mensal de vendas para isenção (R$). Nulo quando não há isenção (FIIs)", example = "20000.0000")
        BigDecimal limiteDeIsencao,
        @Schema(description = "Alíquota, em %", example = "15")
        BigDecimal aliquotaPercentual,
        @Schema(description = "Prejuízo de meses anteriores abatido do lucro deste mês (R$)", example = "0.0000")
        BigDecimal prejuizoCompensado,
        @Schema(description = "Lucro depois de abater o prejuízo compensado (R$)", example = "0.0000")
        BigDecimal baseDeCalculo,
        @Schema(description = "Imposto estimado do mês (R$)", example = "0.0000")
        BigDecimal imposto,
        @Schema(description = "Prejuízo que sobra para compensar nos próximos meses (R$)", example = "0.0000")
        BigDecimal prejuizoAcumulado) {
}
