package com.matheus.fintrack.cotacao.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

class SimboloCotacaoTest {

    @ParameterizedTest
    @ValueSource(strings = {"dolar", "DOLAR", "usd-brl", " USD-BRL "})
    void deveResolverOApelidoDoDolar(String informado) {
        assertThat(SimboloCotacao.de(informado)).isEqualTo(SimboloCotacao.DOLAR);
    }

    @Test
    void deveClassificarAcao() {
        assertThat(SimboloCotacao.de("petr4")).isEqualTo(new SimboloCotacao("PETR4", TipoAtivo.ACAO));
    }

    @Test
    void deveClassificarFii() {
        assertThat(SimboloCotacao.de("hglg11")).isEqualTo(new SimboloCotacao("HGLG11", TipoAtivo.FII));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"XYZ", "USD-EUR", "PETR4;DROP"})
    void deveRejeitarSimboloInvalido(String informado) {
        assertThatThrownBy(() -> SimboloCotacao.de(informado))
                .isInstanceOf(TickerInvalidoException.class);
    }
}
