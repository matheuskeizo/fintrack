package com.matheus.fintrack.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.resiliencia")
public record ResilienciaProperties(Tentativas tentativas, Disjuntor disjuntor) {

    public record Tentativas(int maximo, Duration esperaInicial) {
    }

    public record Disjuntor(float taxaFalha, int tamanhoJanela, int chamadasMinimas, Duration esperaAberto) {
    }
}
