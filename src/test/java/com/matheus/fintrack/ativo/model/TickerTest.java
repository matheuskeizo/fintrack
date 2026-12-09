package com.matheus.fintrack.ativo.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

class TickerTest {

    @ParameterizedTest
    @CsvSource({"petr4,PETR4", "' vale3 ',VALE3", "B3SA3,B3SA3", "hglg11,HGLG11"})
    void deveNormalizarTickerValido(String informado, String esperado) {
        assertThat(new Ticker(informado).valor()).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PETR4", "VALE3", "B3SA3"})
    void deveClassificarComoAcao(String valor) {
        assertThat(new Ticker(valor).tipo()).isEqualTo(TipoAtivo.ACAO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"HGLG11", "MXRF11"})
    void deveClassificarComoFii(String valor) {
        assertThat(new Ticker(valor).tipo()).isEqualTo(TipoAtivo.FII);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "PETR", "PETR444", "12345", "PE TR4", "PETR4;DROP", "../etc"})
    void deveRejeitarTickerInvalido(String informado) {
        assertThatThrownBy(() -> new Ticker(informado))
                .isInstanceOf(TickerInvalidoException.class);
    }
}
