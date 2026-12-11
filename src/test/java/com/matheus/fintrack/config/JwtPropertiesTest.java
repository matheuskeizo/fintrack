package com.matheus.fintrack.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    @Test
    void deveCriarChaveHmacComSegredoDe32Bytes() {
        JwtProperties propriedades = new JwtProperties("x".repeat(32), Duration.ofHours(1), "fintrack");

        assertThat(propriedades.chave().getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(propriedades.chave().getEncoded()).hasSize(32);
    }

    @Test
    void deveRecusarSegredoCurtoComMensagemQueExplicaComoGerarOutro() {
        JwtProperties propriedades = new JwtProperties("troque-por-um-segredo-forte", Duration.ofHours(1), "fintrack");

        assertThatThrownBy(propriedades::chave)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32")
                .hasMessageContaining("openssl rand -base64 48");
    }

    @Test
    void deveRecusarSegredoAusente() {
        JwtProperties propriedades = new JwtProperties(null, Duration.ofHours(1), "fintrack");

        assertThatThrownBy(propriedades::chave).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void deveContarBytesEmVezDeCaracteres() {
        JwtProperties propriedades = new JwtProperties("é".repeat(16), Duration.ofHours(1), "fintrack");

        assertThat(propriedades.chave().getEncoded()).hasSize(32);
    }
}
