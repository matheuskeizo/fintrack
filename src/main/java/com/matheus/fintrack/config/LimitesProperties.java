package com.matheus.fintrack.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.limites")
public record LimitesProperties(int autenticacaoPorMinuto, int cotacoesPorMinuto) {

    public LimitesProperties {
        if (autenticacaoPorMinuto < 1 || cotacoesPorMinuto < 1) {
            throw new IllegalArgumentException("Os limites em fintrack.limites devem ser pelo menos 1.");
        }
    }
}
