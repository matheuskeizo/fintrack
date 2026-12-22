package com.matheus.fintrack.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
        ColetaProperties.class,
        CacheProperties.class,
        ResilienciaProperties.class,
        JwtProperties.class,
        AlertaProperties.class,
        PainelProperties.class,
        LimitesProperties.class})
public class PropriedadesConfig {
}
