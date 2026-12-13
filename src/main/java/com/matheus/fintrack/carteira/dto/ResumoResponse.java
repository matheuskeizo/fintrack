package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resumo da carteira inteira")
public record ResumoResponse(
        @Schema(description = "Quantidade de ativos com posição aberta", example = "3")
        int posicoesAbertas,
        @Schema(description = "Posições para as quais não foi possível obter cotação (ficam fora dos totais de investido e valor atual)", example = "0")
        int posicoesSemCotacao,
        @Schema(description = "true se alguma cotação usada veio da última cotação salva", example = "false")
        boolean cotacoesDesatualizadas,
        @Schema(description = "Totais em reais (R$)")
        ValoresDaCarteira emReais,
        @Schema(description = "Cotação do dólar usada na conversão (R$ por US$); nula se o dólar estiver indisponível", example = "5.0000", nullable = true)
        BigDecimal cotacaoDolar,
        @Schema(description = "Os mesmos totais convertidos para dólares (US$) pela cotação atual; nulo se o dólar estiver indisponível", nullable = true)
        ValoresDaCarteira emDolares) {
}
