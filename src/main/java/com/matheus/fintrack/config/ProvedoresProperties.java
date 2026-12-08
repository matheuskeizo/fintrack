package com.matheus.fintrack.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.provedores")
public record ProvedoresProperties(Brapi brapi, AwesomeApi awesomeApi, Bcb bcb) {

    public record Brapi(String baseUrl, String token, Duration timeout) {
    }

    public record AwesomeApi(String baseUrl, Duration timeout) {
    }

    public record Bcb(String baseUrl, Duration timeout) {
    }
}
