package com.matheus.fintrack.carteira.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class ValoresDaCarteiraTest {

    private final ValoresDaCarteira emReais = new ValoresDaCarteira(
            new BigDecimal("1000.0000"),
            new BigDecimal("1100.0000"),
            new BigDecimal("100.0000"),
            new BigDecimal("10.0000"),
            new BigDecimal("50.0000"),
            new BigDecimal("150.0000"));

    @Test
    void deveConverterParaDolaresComQuatroCasasEArredondamentoHalfUp() {
        ValoresDaCarteira emDolares = emReais.emDolares(new BigDecimal("5.3000"));

        assertThat(emDolares.totalInvestido()).isEqualTo(new BigDecimal("188.6792"));
        assertThat(emDolares.valorAtual()).isEqualTo(new BigDecimal("207.5472"));
        assertThat(emDolares.lucroNaoRealizado()).isEqualTo(new BigDecimal("18.8679"));
        assertThat(emDolares.lucroRealizado()).isEqualTo(new BigDecimal("9.4340"));
        assertThat(emDolares.lucroTotal()).isEqualTo(new BigDecimal("28.3019"));
    }

    @Test
    void deveManterOPercentualInalteradoPoisNaoDependeDaMoeda() {
        assertThat(emReais.emDolares(new BigDecimal("5.3000")).lucroNaoRealizadoPercentual())
                .isEqualTo(new BigDecimal("10.0000"));
    }

    @Test
    void deveConverterPrejuizoParaValorNegativo() {
        ValoresDaCarteira prejuizo = new ValoresDaCarteira(
                new BigDecimal("1000.0000"),
                new BigDecimal("900.0000"),
                new BigDecimal("-100.0000"),
                new BigDecimal("-10.0000"),
                new BigDecimal("0.0000"),
                new BigDecimal("-100.0000"));

        assertThat(prejuizo.emDolares(new BigDecimal("5.0000")).lucroNaoRealizado())
                .isEqualTo(new BigDecimal("-20.0000"));
    }

    @Test
    void devePreservarPercentualNuloQuandoNaoHaInvestimento() {
        ValoresDaCarteira vazia = new ValoresDaCarteira(
                new BigDecimal("0.0000"), new BigDecimal("0.0000"), new BigDecimal("0.0000"),
                null, new BigDecimal("0.0000"), new BigDecimal("0.0000"));

        assertThat(vazia.emDolares(new BigDecimal("5.0000")).lucroNaoRealizadoPercentual()).isNull();
    }
}
