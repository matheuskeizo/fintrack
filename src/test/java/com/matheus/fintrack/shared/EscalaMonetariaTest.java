package com.matheus.fintrack.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class EscalaMonetariaTest {

    @Test
    void deveCompletarCasasDecimaisDoPreco() {
        BigDecimal resultado = EscalaMonetaria.preco(new BigDecimal("38.5"));

        assertThat(resultado).isEqualTo(new BigDecimal("38.5000"));
        assertThat(resultado.scale()).isEqualTo(EscalaMonetaria.CASAS_PRECO);
    }

    @Test
    void deveArredondarParaCimaNaMetade() {
        assertThat(EscalaMonetaria.preco(new BigDecimal("5.72765"))).isEqualTo(new BigDecimal("5.7277"));
    }

    @Test
    void deveArredondarParaBaixoAbaixoDaMetade() {
        assertThat(EscalaMonetaria.preco(new BigDecimal("5.72764"))).isEqualTo(new BigDecimal("5.7276"));
    }

    @Test
    void deveAjustarPercentualNegativo() {
        assertThat(EscalaMonetaria.percentual(new BigDecimal("-0.09"))).isEqualTo(new BigDecimal("-0.0900"));
    }

    @Test
    void devePreservarNulo() {
        assertThat(EscalaMonetaria.preco(null)).isNull();
        assertThat(EscalaMonetaria.percentual(null)).isNull();
    }
}
