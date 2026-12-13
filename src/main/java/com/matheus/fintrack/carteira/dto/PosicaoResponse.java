package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import com.matheus.fintrack.ativo.model.TipoAtivo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Posição aberta da carteira, valorizada pela cotação atual")
public record PosicaoResponse(
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "Nome do ativo", example = "PETROBRAS PN N2")
        String nome,
        @Schema(description = "Tipo do ativo")
        TipoAtivo tipo,
        @Schema(description = "Quantidade em carteira", example = "150")
        long quantidade,
        @Schema(description = "Preço médio de compra (R$)", example = "35.0000")
        BigDecimal precoMedio,
        @Schema(description = "Quantidade x preço médio (R$)", example = "5250.0000")
        BigDecimal custoTotal,
        @Schema(description = "Cotação atual (R$); nulo se não foi possível obter", example = "40.0000", nullable = true)
        BigDecimal precoAtual,
        @Schema(description = "Quantidade x cotação atual (R$); nulo se não há cotação", example = "6000.0000", nullable = true)
        BigDecimal valorAtual,
        @Schema(description = "Valor atual menos custo total (R$); nulo se não há cotação", example = "750.0000", nullable = true)
        BigDecimal lucroNaoRealizado,
        @Schema(description = "Lucro não realizado em % do custo; nulo se não há cotação", example = "14.2857", nullable = true)
        BigDecimal lucroNaoRealizadoPercentual,
        @Schema(description = "Lucro (ou prejuízo) já realizado com vendas (R$)", example = "500.0000")
        BigDecimal lucroRealizado,
        @Schema(description = "true quando o preço atual veio da última cotação salva, não de uma consulta nova", example = "false")
        boolean cotacaoDesatualizada) {
}
