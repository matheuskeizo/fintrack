package com.matheus.fintrack.painel.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Estatísticas do ativo no período do gráfico")
public record EstatisticasResponse(
        @Schema(description = "Menor fechamento do período (R$)", example = "35.10")
        BigDecimal minima,
        @Schema(description = "Maior fechamento do período (R$)", example = "39.80")
        BigDecimal maxima,
        @Schema(description = "Variação (%) contra o fechamento de 5 pregões antes; nula se a série for curta demais",
                example = "2.1500", nullable = true)
        BigDecimal variacaoSemana,
        @Schema(description = "Variação (%) do início ao fim do período do gráfico; nula se a série for curta demais",
                example = "7.0000", nullable = true)
        BigDecimal variacaoPeriodo,
        @Schema(description = "Volume médio diário no período; nulo se o provedor não informou volumes",
                example = "21345000", nullable = true)
        Long volumeMedio,
        @Schema(description = "Quantidade de pontos (pregões) do gráfico", example = "21")
        int pregoes) {
}
