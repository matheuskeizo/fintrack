package com.matheus.fintrack.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.coleta")
public record ColetaProperties(
        String janelaInicio,
        String janelaFim,
        Duration intervaloEntreRequisicoes,
        int maxAtivosPorCiclo,
        List<String> feriados) {

    public ColetaProperties {
        feriados = feriados == null ? List.of() : List.copyOf(feriados);
    }
}
