package com.matheus.fintrack.alerta.job;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.matheus.fintrack.alerta.service.AvaliadorDeAlertas;

@ExtendWith(MockitoExtension.class)
class AvaliacaoAgendadaTest {

    @Mock
    private AvaliadorDeAlertas avaliador;

    @Test
    void deveDelegarARodadaDeAvaliacaoAoAvaliador() {
        when(avaliador.avaliar()).thenReturn(2);

        assertThatCode(() -> new AvaliacaoAgendada(avaliador).avaliar()).doesNotThrowAnyException();

        verify(avaliador).avaliar();
    }

    @Test
    void devePropagarFalhasParaOAgendadorRegistrar() {
        when(avaliador.avaliar()).thenThrow(new IllegalStateException("banco fora do ar"));

        assertThatThrownBy(() -> new AvaliacaoAgendada(avaliador).avaliar())
                .isInstanceOf(IllegalStateException.class);
    }
}
