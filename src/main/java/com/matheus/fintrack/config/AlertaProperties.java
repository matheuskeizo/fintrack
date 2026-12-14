package com.matheus.fintrack.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.alertas")
public record AlertaProperties(int maxPorUsuario, Duration idadeMaximaDaCotacao, String remetente) {
}
