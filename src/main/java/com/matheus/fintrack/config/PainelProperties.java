package com.matheus.fintrack.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.painel")
public record PainelProperties(
        List<String> ativosIniciais,
        int maxAtivos,
        int diasDaSerie,
        Duration ttlSerie,
        int maxConexoes) {

    public PainelProperties {
        ativosIniciais = ativosIniciais == null ? List.of() : List.copyOf(ativosIniciais);
        if (maxAtivos < 1) {
            throw new IllegalArgumentException("fintrack.painel.max-ativos deve ser pelo menos 1.");
        }
        if (diasDaSerie < 1 || diasDaSerie > 93) {
            throw new IllegalArgumentException("fintrack.painel.dias-da-serie deve ficar entre 1 e 93.");
        }
        if (ttlSerie == null || ttlSerie.isZero() || ttlSerie.isNegative()) {
            throw new IllegalArgumentException("fintrack.painel.ttl-serie deve ser maior que zero.");
        }
        if (maxConexoes < 1) {
            throw new IllegalArgumentException("fintrack.painel.max-conexoes deve ser pelo menos 1.");
        }
    }
}
