package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.matheus.fintrack.shared.EscalaMonetaria;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Totais da carteira em uma moeda")
public record ValoresDaCarteira(
        @Schema(description = "Custo das posições abertas que têm cotação", example = "5250.0000")
        BigDecimal totalInvestido,
        @Schema(description = "Valor de mercado das posições abertas que têm cotação", example = "6000.0000")
        BigDecimal valorAtual,
        @Schema(description = "Valor atual menos total investido", example = "750.0000")
        BigDecimal lucroNaoRealizado,
        @Schema(description = "Lucro não realizado em % do total investido (igual nas duas moedas); nulo se o total investido é zero", example = "14.2857", nullable = true)
        BigDecimal lucroNaoRealizadoPercentual,
        @Schema(description = "Lucro (ou prejuízo) já realizado com vendas, incluindo posições já encerradas", example = "500.0000")
        BigDecimal lucroRealizado,
        @Schema(description = "Lucro realizado mais não realizado", example = "1250.0000")
        BigDecimal lucroTotal) {

    public ValoresDaCarteira emDolares(BigDecimal cotacaoDolar) {
        return new ValoresDaCarteira(
                converter(totalInvestido, cotacaoDolar),
                converter(valorAtual, cotacaoDolar),
                converter(lucroNaoRealizado, cotacaoDolar),
                lucroNaoRealizadoPercentual,
                converter(lucroRealizado, cotacaoDolar),
                converter(lucroTotal, cotacaoDolar));
    }

    private static BigDecimal converter(BigDecimal valorEmReais, BigDecimal cotacaoDolar) {
        return valorEmReais.divide(cotacaoDolar, EscalaMonetaria.CASAS_PRECO, RoundingMode.HALF_UP);
    }
}
