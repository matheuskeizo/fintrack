package com.matheus.fintrack.painel.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;

class EstatisticasDaSerieTest {

    private static final LocalDate INICIO = LocalDate.parse("2026-11-16");

    // fechamentos em dias seguidos a partir de 16/11, só pra ter datas diferentes
    private static List<FechamentoDiario> serie(String[] precos, Long[] volumes) {
        List<FechamentoDiario> lista = new ArrayList<>();
        for (int i = 0; i < precos.length; i++) {
            lista.add(new FechamentoDiario(INICIO.plusDays(i), new BigDecimal(precos[i]), volumes[i]));
        }
        return lista;
    }

    @Test
    void deveCalcularMinimaMaximaVariacoesEVolumeMedio() {
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie(
                new String[] {"10", "11", "12", "11", "13", "14", "15"},
                new Long[] {100L, 200L, 300L, 400L, 500L, 600L, null}));

        assertThat(estatisticas.minima()).isEqualTo(new BigDecimal("10.0000"));
        assertThat(estatisticas.maxima()).isEqualTo(new BigDecimal("15.0000"));
        assertThat(estatisticas.variacaoPeriodo()).isEqualTo(new BigDecimal("50.0000"));
        // 5 pregões antes do último (15) é o 2º ponto (11): (15 - 11) * 100 / 11 = 36,3636...
        assertThat(estatisticas.variacaoSemana()).isEqualTo(new BigDecimal("36.3636"));
        // o ponto sem volume (o "de hoje") fica fora da média
        assertThat(estatisticas.volumeMedio()).isEqualTo(350L);
        assertThat(estatisticas.pregoes()).isEqualTo(7);
    }

    @Test
    void deveMostrarQuedaComoPercentualNegativo() {
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie(
                new String[] {"20", "15"}, new Long[] {null, null}));

        assertThat(estatisticas.variacaoPeriodo()).isEqualTo(new BigDecimal("-25.0000"));
    }

    @Test
    void deveExigirSeisPontosParaAVariacaoDaSemana() {
        Long[] semVolume = {null, null, null, null, null, null};

        assertThat(EstatisticasDaSerie.calcular(serie(new String[] {"1", "2", "3", "4", "5"}, semVolume))
                .variacaoSemana()).isNull();
        assertThat(EstatisticasDaSerie.calcular(serie(new String[] {"10", "11", "12", "13", "14", "15"}, semVolume))
                .variacaoSemana()).isEqualTo(new BigDecimal("50.0000"));
    }

    @Test
    void deveDevolverSoMinimaEMaximaQuandoHaUmUnicoPonto() {
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie(new String[] {"12.5"}, new Long[] {10L}));

        assertThat(estatisticas.minima()).isEqualTo(new BigDecimal("12.5000"));
        assertThat(estatisticas.maxima()).isEqualTo(new BigDecimal("12.5000"));
        assertThat(estatisticas.variacaoPeriodo()).isNull();
        assertThat(estatisticas.variacaoSemana()).isNull();
        assertThat(estatisticas.volumeMedio()).isEqualTo(10L);
        assertThat(estatisticas.pregoes()).isEqualTo(1);
    }

    @Test
    void deveDevolverTudoNuloParaSerieVaziaOuNula() {
        assertThat(EstatisticasDaSerie.calcular(List.of()))
                .isEqualTo(new EstatisticasDaSerie(null, null, null, null, null, 0));
        assertThat(EstatisticasDaSerie.calcular(null))
                .isEqualTo(new EstatisticasDaSerie(null, null, null, null, null, 0));
    }

    @Test
    void naoDeveDividirPorZeroQuandoOPrimeiroPrecoEZero() {
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie(
                new String[] {"0", "5"}, new Long[] {null, null}));

        assertThat(estatisticas.variacaoPeriodo()).isNull();
        assertThat(estatisticas.maxima()).isEqualTo(new BigDecimal("5.0000"));
    }

    @Test
    void deveArredondarOVolumeMedioParaCima() {
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie(
                new String[] {"1", "1"}, new Long[] {1L, 2L}));

        assertThat(estatisticas.volumeMedio()).isEqualTo(2L);
    }

    @Test
    void deveDeixarOVolumeMedioNuloQuandoNenhumPontoTemVolume() {
        assertThat(EstatisticasDaSerie.calcular(serie(new String[] {"1", "2"}, new Long[] {null, null})).volumeMedio())
                .isNull();
    }
}
