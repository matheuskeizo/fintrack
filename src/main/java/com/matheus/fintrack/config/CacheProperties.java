package com.matheus.fintrack.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.cache")
public record CacheProperties(Duration ttlAcaoPregao, Duration ttlAcaoForaPregao, Duration ttlMoeda) {
}
