package com.matheus.fintrack.cotacao.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.matheus.fintrack.ativo.model.TipoAtivo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Cotação de um ativo")
public record CotacaoResponse(
        @Schema(description = "Código do ativo. O dólar é USD-BRL", example = "PETR4")
        String ticker,
        @Schema(description = "Nome do ativo segundo o provedor", example = "PETROBRAS PN N2")
        String nome,
        @Schema(description = "Tipo do ativo")
        TipoAtivo tipo,
        @Schema(description = "Preço em reais (R$)", example = "38.52")
        BigDecimal preco,
        @Schema(description = "Variação percentual do dia informada pelo provedor; pode ser nula", example = "1.25", nullable = true)
        BigDecimal variacaoPercentual,
        @Schema(description = "Volume negociado no dia; nulo para o dólar, que não tem volume", example = "18234500", nullable = true)
        Long volume,
        @Schema(description = "Momento da cotação segundo o provedor (UTC)", example = "2026-11-24T17:07:00Z")
        Instant cotadoEm,
        @Schema(description = "Momento em que a FinTrack coletou a cotação (UTC)", example = "2026-11-24T17:08:12Z")
        Instant coletadoEm,
        @Schema(description = "Provedor que forneceu o preço (brapi, awesomeapi ou bcb-ptax)", example = "brapi")
        String fonte,
        @Schema(description = "true quando os provedores falharam e esta é a última cotação salva no banco", example = "false")
        boolean desatualizada) {

    public CotacaoResponse comoDesatualizada() {
        return new CotacaoResponse(
                ticker, nome, tipo, preco, variacaoPercentual, volume, cotadoEm, coletadoEm, fonte, true);
    }
}
