package com.matheus.fintrack.cotacao.provider.awesomeapi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AwesomeApiMoedaDto(String name, String bid, String pctChange, String timestamp) {
}
