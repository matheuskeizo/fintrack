package com.matheus.fintrack.cotacao.provider.brapi;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BrapiRespostaDto(List<Resultado> results) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Resultado(Dados data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dados(
            String shortName,
            String longName,
            BigDecimal regularMarketPrice,
            BigDecimal regularMarketChangePercent,
            Long regularMarketVolume,
            String regularMarketTime) {
    }
}
