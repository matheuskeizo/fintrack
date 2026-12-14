package com.matheus.fintrack.alerta.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CondicaoAlertaTest {

    private static final BigDecimal ALVO = new BigDecimal("40.0000");

    @Test
    void acimaDeveDispararQuandoOPrecoPassaDoAlvo() {
        assertThat(CondicaoAlerta.ACIMA.satisfeita(new BigDecimal("40.0001"), ALVO)).isTrue();
    }

    @Test
    void acimaDeveDispararQuandoOPrecoAtingeOAlvoExato() {
        assertThat(CondicaoAlerta.ACIMA.satisfeita(new BigDecimal("40.0000"), ALVO)).isTrue();
    }

    @Test
    void acimaNaoDeveDispararQuandoOPrecoEstaAbaixoDoAlvo() {
        assertThat(CondicaoAlerta.ACIMA.satisfeita(new BigDecimal("39.9999"), ALVO)).isFalse();
    }

    @Test
    void abaixoDeveDispararQuandoOPrecoCaiAbaixoDoAlvo() {
        assertThat(CondicaoAlerta.ABAIXO.satisfeita(new BigDecimal("39.9999"), ALVO)).isTrue();
    }

    @Test
    void abaixoDeveDispararQuandoOPrecoAtingeOAlvoExato() {
        assertThat(CondicaoAlerta.ABAIXO.satisfeita(new BigDecimal("40.0000"), ALVO)).isTrue();
    }

    @Test
    void abaixoNaoDeveDispararQuandoOPrecoEstaAcimaDoAlvo() {
        assertThat(CondicaoAlerta.ABAIXO.satisfeita(new BigDecimal("40.0001"), ALVO)).isFalse();
    }

    @Test
    void deveCompararPorValorIgnorandoAEscala() {
        assertThat(CondicaoAlerta.ACIMA.satisfeita(new BigDecimal("40"), ALVO)).isTrue();
        assertThat(CondicaoAlerta.ABAIXO.satisfeita(new BigDecimal("40.00"), ALVO)).isTrue();
    }
}
