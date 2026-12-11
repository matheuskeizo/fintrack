package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.shared.Fuso;

class CalendarioB3Test {

    private final CalendarioB3 calendario = new CalendarioB3(
            LocalTime.of(10, 0), LocalTime.of(18, 30), Set.of(LocalDate.of(2026, 11, 20)));

    @Test
    void deveAceitarDiaUtilDentroDaJanela() {
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 19, 14, 0))).isTrue();
    }

    @Test
    void deveIncluirOsLimitesDaJanela() {
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 19, 10, 0))).isTrue();
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 19, 18, 30))).isTrue();
    }

    @Test
    void deveRejeitarForaDaJanela() {
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 19, 9, 59))).isFalse();
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 19, 18, 31))).isFalse();
    }

    @Test
    void deveRejeitarFimDeSemana() {
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 21, 14, 0))).isFalse();
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 22, 14, 0))).isFalse();
    }

    @Test
    void deveRejeitarFeriado() {
        assertThat(calendario.emJanelaDeColeta(em(2026, 11, 20, 14, 0))).isFalse();
    }

    @Test
    void deveIdentificarDiasDePregao() {
        assertThat(calendario.diaDePregao(LocalDate.of(2026, 11, 23))).isTrue();
        assertThat(calendario.diaDePregao(LocalDate.of(2026, 11, 20))).isFalse();
        assertThat(calendario.diaDePregao(LocalDate.of(2026, 11, 22))).isFalse();
    }

    @Test
    void deveInterpretarOHorarioNoFusoDeSaoPaulo() {
        assertThat(calendario.emJanelaDeColeta(Instant.parse("2026-11-19T13:00:00Z"))).isTrue();
        assertThat(calendario.emJanelaDeColeta(Instant.parse("2026-11-19T12:59:00Z"))).isFalse();
    }

    private static Instant em(int ano, int mes, int dia, int hora, int minuto) {
        return ZonedDateTime.of(ano, mes, dia, hora, minuto, 0, 0, Fuso.SAO_PAULO).toInstant();
    }
}
