package com.matheus.fintrack.carteira.model;

import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.venda;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.CotacaoFixtures;

class ApuradorDeImpostoTest {

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo vale3 = CotacaoFixtures.ativo("VALE3", TipoAtivo.ACAO);
    private final Ativo hglg11 = CotacaoFixtures.ativo("HGLG11", TipoAtivo.FII);

    @Test
    void deveDevolverListaVaziaSemVendas() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(compra(petr4, 100, "10.00", "2026-01-05")));

        assertThat(meses).isEmpty();
    }

    @Test
    void deveCobrar15PorCentoDoLucroDasAcoesQuandoAsVendasPassamDe20Mil() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 1000, "20.00", "2026-01-05"),
                venda(petr4, 1000, "25.00", "2026-02-10")));

        assertThat(meses).hasSize(1);
        ImpostoDoMes fevereiro = meses.get(0);
        assertThat(fevereiro.mes()).isEqualTo(YearMonth.of(2026, 2));
        assertThat(fevereiro.acoes().totalVendas()).isEqualTo(new BigDecimal("25000.0000"));
        assertThat(fevereiro.acoes().lucro()).isEqualTo(new BigDecimal("5000.0000"));
        assertThat(fevereiro.acoes().isento()).isFalse();
        assertThat(fevereiro.acoes().aliquotaPercentual()).isEqualByComparingTo("15");
        assertThat(fevereiro.acoes().imposto()).isEqualTo(new BigDecimal("750.0000"));
        assertThat(fevereiro.fiis().imposto()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(fevereiro.impostoTotal()).isEqualTo(new BigDecimal("750.0000"));
    }

    @Test
    void deveIsentarOLucroQuandoAsVendasDasAcoesSaoDeAte20MilExatos() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 1000, "10.00", "2026-01-05"),
                venda(petr4, 1000, "20.00", "2026-02-10")));

        assertThat(meses.get(0).acoes().isento()).isTrue();
        assertThat(meses.get(0).acoes().lucro()).isEqualTo(new BigDecimal("10000.0000"));
        assertThat(meses.get(0).acoes().imposto()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void naoDeveIsentarQuandoAsVendasPassamDe20MilPorUmCentavo() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 1000, "10.00", "2026-01-05"),
                venda(petr4, 1000, "20.001", "2026-02-10")));

        assertThat(meses.get(0).acoes().isento()).isFalse();
        assertThat(meses.get(0).acoes().imposto()).isEqualTo(new BigDecimal("1500.1500"));
    }

    @Test
    void deveUsarOValorBrutoDasVendasParaAIsencaoEOLiquidoParaOLucro() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 100, "10.00", "10.00", "2026-01-05"),
                venda(petr4, 100, "20.00", "10.00", "2026-01-20")));

        assertThat(meses.get(0).acoes().totalVendas()).isEqualTo(new BigDecimal("2000.0000"));
        assertThat(meses.get(0).acoes().lucro()).isEqualTo(new BigDecimal("980.0000"));
    }

    @Test
    void deveGuardarOPrejuizoECompensarNoLucroTributavelSeguinte() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 1000, "30.00", "2026-01-05"),
                venda(petr4, 1000, "20.00", "2026-02-10"),
                compra(vale3, 1000, "10.00", "2026-02-11"),
                venda(vale3, 1000, "13.00", "2026-03-10"),
                compra(vale3, 2000, "10.00", "2026-03-11"),
                venda(vale3, 2000, "20.00", "2026-04-10")));

        assertThat(meses).hasSize(3);

        ImpostoDoMes fevereiro = meses.get(0);
        assertThat(fevereiro.acoes().lucro()).isEqualTo(new BigDecimal("-10000.0000"));
        assertThat(fevereiro.acoes().imposto()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(fevereiro.acoes().prejuizoAcumulado()).isEqualTo(new BigDecimal("10000.0000"));

        ImpostoDoMes marco = meses.get(1);
        assertThat(marco.acoes().isento()).isTrue();
        assertThat(marco.acoes().prejuizoCompensado()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(marco.acoes().prejuizoAcumulado()).isEqualTo(new BigDecimal("10000.0000"));

        ImpostoDoMes abril = meses.get(2);
        assertThat(abril.acoes().lucro()).isEqualTo(new BigDecimal("20000.0000"));
        assertThat(abril.acoes().prejuizoCompensado()).isEqualTo(new BigDecimal("10000.0000"));
        assertThat(abril.acoes().baseDeCalculo()).isEqualTo(new BigDecimal("10000.0000"));
        assertThat(abril.acoes().imposto()).isEqualTo(new BigDecimal("1500.0000"));
        assertThat(abril.acoes().prejuizoAcumulado()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveCobrar20PorCentoDosFiisSemIsencaoENaoCompensarPrejuizoDeAcoes() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 100, "30.00", "2026-01-05"),
                venda(petr4, 100, "20.00", "2026-01-20"),
                compra(hglg11, 10, "100.00", "2026-01-06"),
                venda(hglg11, 10, "110.00", "2026-01-21")));

        ImpostoDoMes janeiro = meses.get(0);
        assertThat(janeiro.fiis().isento()).isFalse();
        assertThat(janeiro.fiis().limiteDeIsencao()).isNull();
        assertThat(janeiro.fiis().aliquotaPercentual()).isEqualByComparingTo("20");
        assertThat(janeiro.fiis().lucro()).isEqualTo(new BigDecimal("100.0000"));
        assertThat(janeiro.fiis().prejuizoCompensado()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(janeiro.fiis().imposto()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(janeiro.acoes().prejuizoAcumulado()).isEqualTo(new BigDecimal("1000.0000"));
        assertThat(janeiro.impostoTotal()).isEqualTo(new BigDecimal("20.0000"));
    }

    @Test
    void deveSinalizarOAtivoCompradoEVendidoNoMesmoDia() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 100, "30.00", "2026-01-05"),
                venda(petr4, 100, "31.00", "2026-01-05"),
                compra(vale3, 100, "30.00", "2026-01-06"),
                venda(vale3, 100, "31.00", "2026-01-07")));

        assertThat(meses.get(0).possiveisDayTrades())
                .containsExactly(new PossivelDayTrade("PETR4", LocalDate.of(2026, 1, 5)));
    }

    @Test
    void deveListarOsMesesComVendaDoMaisAntigoParaOMaisRecente() {
        List<ImpostoDoMes> meses = ApuradorDeImposto.apurar(List.of(
                compra(petr4, 100, "10.00", "2025-11-05"),
                venda(petr4, 10, "11.00", "2026-02-10"),
                venda(petr4, 10, "11.00", "2025-12-10"),
                venda(petr4, 10, "11.00", "2026-02-20")));

        assertThat(meses).extracting(ImpostoDoMes::mes)
                .containsExactly(YearMonth.of(2025, 12), YearMonth.of(2026, 2));
    }
}
