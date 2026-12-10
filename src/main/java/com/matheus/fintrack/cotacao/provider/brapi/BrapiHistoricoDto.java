package com.matheus.fintrack.cotacao.provider.brapi;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// date vem como Object de propósito: a brapi manda timestamp Unix ou texto ISO
@JsonIgnoreProperties(ignoreUnknown = true)
public record BrapiHistoricoDto(List<Resultado> results) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Resultado(Dados data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dados(List<Ponto> historicalDataPrice) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Ponto(Object date, BigDecimal close, BigDecimal volume) {
    }
}
