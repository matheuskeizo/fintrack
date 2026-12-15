package com.matheus.fintrack.painel.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.shared.EscalaMonetaria;

public record EstatisticasDaSerie(
        BigDecimal minima,
        BigDecimal maxima,
        BigDecimal variacaoSemana,
        BigDecimal variacaoPeriodo,
        Long volumeMedio,
        int pregoes) {

    private static final int PREGOES_DA_SEMANA = 5;
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    // espera a série em ordem cronológica
    public static EstatisticasDaSerie calcular(List<FechamentoDiario> serie) {
        if (serie == null || serie.isEmpty()) {
            return new EstatisticasDaSerie(null, null, null, null, null, 0);
        }
        Comparator<FechamentoDiario> porPreco = Comparator.comparing(FechamentoDiario::fechamento);
        BigDecimal minima = serie.stream().min(porPreco).orElseThrow().fechamento();
        BigDecimal maxima = serie.stream().max(porPreco).orElseThrow().fechamento();

        BigDecimal ultimo = serie.getLast().fechamento();
        BigDecimal variacaoPeriodo = serie.size() >= 2 ? variacao(serie.getFirst().fechamento(), ultimo) : null;
        BigDecimal variacaoSemana = serie.size() > PREGOES_DA_SEMANA
                ? variacao(serie.get(serie.size() - 1 - PREGOES_DA_SEMANA).fechamento(), ultimo)
                : null;

        return new EstatisticasDaSerie(
                EscalaMonetaria.preco(minima),
                EscalaMonetaria.preco(maxima),
                variacaoSemana,
                variacaoPeriodo,
                volumeMedio(serie),
                serie.size());
    }

    private static BigDecimal variacao(BigDecimal base, BigDecimal fim) {
        if (base.signum() <= 0) {
            return null;
        }
        return fim.subtract(base).multiply(CEM)
                .divide(base, EscalaMonetaria.CASAS_PERCENTUAL, EscalaMonetaria.ARREDONDAMENTO);
    }

    private static Long volumeMedio(List<FechamentoDiario> serie) {
        List<Long> volumes = serie.stream().map(FechamentoDiario::volume).filter(volume -> volume != null).toList();
        if (volumes.isEmpty()) {
            return null;
        }
        BigDecimal soma = volumes.stream().map(BigDecimal::valueOf).reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.divide(BigDecimal.valueOf(volumes.size()), 0, RoundingMode.HALF_UP).longValue();
    }
}
