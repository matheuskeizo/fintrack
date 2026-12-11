package com.matheus.fintrack.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fintrack.seguranca.jwt")
public record JwtProperties(String segredo, Duration expiracao, String emissor) {

    private static final int TAMANHO_MINIMO_DO_SEGREDO_EM_BYTES = 32;

    public SecretKey chave() {
        if (segredo == null || segredo.getBytes(StandardCharsets.UTF_8).length < TAMANHO_MINIMO_DO_SEGREDO_EM_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET deve ter pelo menos %d caracteres. Gere um com: openssl rand -base64 48"
                            .formatted(TAMANHO_MINIMO_DO_SEGREDO_EM_BYTES));
        }
        return new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
