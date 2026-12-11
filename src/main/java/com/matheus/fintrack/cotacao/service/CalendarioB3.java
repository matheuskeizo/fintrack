package com.matheus.fintrack.cotacao.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Set;

import com.matheus.fintrack.shared.Fuso;

public class CalendarioB3 {

    private final LocalTime inicioDaJanela;
    private final LocalTime fimDaJanela;
    private final Set<LocalDate> feriados;

    public CalendarioB3(LocalTime inicioDaJanela, LocalTime fimDaJanela, Set<LocalDate> feriados) {
        this.inicioDaJanela = inicioDaJanela;
        this.fimDaJanela = fimDaJanela;
        this.feriados = Set.copyOf(feriados);
    }

    public boolean emJanelaDeColeta(Instant instante) {
        ZonedDateTime local = instante.atZone(Fuso.SAO_PAULO);
        LocalTime hora = local.toLocalTime();
        return diaDePregao(local.toLocalDate())
                && !hora.isBefore(inicioDaJanela)
                && !hora.isAfter(fimDaJanela);
    }

    public boolean diaDePregao(LocalDate data) {
        DayOfWeek diaDaSemana = data.getDayOfWeek();
        boolean fimDeSemana = diaDaSemana == DayOfWeek.SATURDAY || diaDaSemana == DayOfWeek.SUNDAY;
        return !fimDeSemana && !feriados.contains(data);
    }
}
