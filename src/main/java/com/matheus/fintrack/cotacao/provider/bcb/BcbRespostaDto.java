package com.matheus.fintrack.cotacao.provider.bcb;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BcbRespostaDto(List<Boletim> value) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Boletim(BigDecimal cotacaoCompra, BigDecimal cotacaoVenda, String dataHoraCotacao) {
    }
}
