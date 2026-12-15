package com.matheus.fintrack.painel.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;

class SerieDoPainelTest {

    private static final LocalDate D1 = LocalDate.parse("2026-11-24");
    private static final LocalDate D2 = LocalDate.parse("2026-11-25");
    private static final LocalDate D3 = LocalDate.parse("2026-11-26");

    private static FechamentoDiario fechamento(LocalDate data, String preco, Long volume) {
        return new FechamentoDiario(data, new BigDecimal(preco), volume);
    }

    @Test
    void deveAcrescentarOPrecoAtualQuandoOHistoricoTerminaNoPregaoAnterior() {
        List<FechamentoDiario> historico = List.of(fechamento(D1, "10.0000", 100L), fechamento(D2, "11.0000", 200L));

        List<FechamentoDiario> serie = SerieDoPainel.compor(historico, D3, new BigDecimal("12.3"));

        assertThat(serie).containsExactly(
                fechamento(D1, "10.0000", 100L),
                fechamento(D2, "11.0000", 200L),
                fechamento(D3, "12.3000", null));
    }

    @Test
    void deveSubstituirOPontoDoMesmoDiaPeloPrecoAtualSemVolume() {
        List<FechamentoDiario> historico = List.of(fechamento(D1, "10.0000", 100L), fechamento(D2, "11.0000", 200L));

        List<FechamentoDiario> serie = SerieDoPainel.compor(historico, D2, new BigDecimal("11.5"));

        assertThat(serie).containsExactly(fechamento(D1, "10.0000", 100L), fechamento(D2, "11.5000", null));
    }

    @Test
    void deveCriarUmUnicoPontoQuandoNaoHaHistorico() {
        assertThat(SerieDoPainel.compor(List.of(), D1, new BigDecimal("9"))).containsExactly(fechamento(D1, "9.0000", null));
    }

    @Test
    void deveManterOHistoricoQuandoElePassouDoDiaDaCotacao() {
        List<FechamentoDiario> historico = List.of(fechamento(D1, "10.0000", 100L), fechamento(D3, "12.0000", 300L));

        assertThat(SerieDoPainel.compor(historico, D2, new BigDecimal("99"))).isEqualTo(historico);
    }
}
