package com.matheus.fintrack.cotacao.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Period;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

class PeriodoTest {

    @ParameterizedTest
    @CsvSource({
            "7d,7d,P7D",
            "30D,30d,P30D",
            "' 2m ',2m,P2M",
            "1a,1a,P1Y",
            "365d,365d,P365D",
            "12m,12m,P12M",
            "5a,5a,P5Y"})
    void deveInterpretarPeriodoValido(String informado, String texto, String duracao) {
        Periodo periodo = Periodo.de(informado);

        assertThat(periodo.texto()).isEqualTo(texto);
        assertThat(periodo.duracao()).isEqualTo(Period.parse(duracao));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "7", "d", "0d", "07d", "366d", "13m", "6a", "7x", "-7d", "7 d", "1000d"})
    void deveRejeitarPeriodoInvalido(String informado) {
        assertThatThrownBy(() -> Periodo.de(informado))
                .isInstanceOf(ParametroInvalidoException.class);
    }
}
