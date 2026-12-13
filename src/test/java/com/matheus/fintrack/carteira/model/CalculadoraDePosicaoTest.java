package com.matheus.fintrack.carteira.model;

import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.venda;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.shared.excecao.VendaAcimaDaPosicaoException;

class CalculadoraDePosicaoTest {

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);

    @Test
    void deveRetornarPosicaoZeradaSemTransacoes() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of());

        assertThat(resultado.quantidade()).isZero();
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveUsarOPrecoDaCompraComoPrecoMedioQuandoHaUmaSo() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "38.52", "2026-03-01")));

        assertThat(resultado.quantidade()).isEqualTo(100);
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("38.5200"));
    }

    @Test
    void deveCalcularPrecoMedioPonderadoDeVariasCompras() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                compra(petr4, 100, "12.00", "2026-03-02")));

        assertThat(resultado.quantidade()).isEqualTo(200);
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("11.0000"));
    }

    @Test
    void deveArredondarOPrecoMedioParaQuatroCasasComHalfUp() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 3, "10.00", "2026-03-01"),
                compra(petr4, 4, "10.33", "2026-03-02")));

        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("10.1886"));
    }

    @Test
    void naoDeveAlterarOPrecoMedioNumaVendaParcial() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                compra(petr4, 100, "12.00", "2026-03-02"),
                venda(petr4, 50, "13.00", "2026-03-03")));

        assertThat(resultado.quantidade()).isEqualTo(150);
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("11.0000"));
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("100.0000"));
    }

    @Test
    void deveRegistrarPrejuizoRealizadoNegativo() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                venda(petr4, 40, "8.00", "2026-03-02")));

        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("-80.0000"));
    }

    @Test
    void deveZerarOPrecoMedioNaVendaTotalEMantereOLucroRealizado() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                venda(petr4, 100, "12.00", "2026-03-02")));

        assertThat(resultado.quantidade()).isZero();
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("200.0000"));
    }

    @Test
    void deveRecomecarOPrecoMedioDoZeroAposVendaTotal() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                venda(petr4, 100, "12.00", "2026-03-02"),
                compra(petr4, 50, "20.00", "2026-03-03")));

        assertThat(resultado.quantidade()).isEqualTo(50);
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("200.0000"));
    }

    @Test
    void deveCalcularLucroRealizadoComPrecoMedioFracionado() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 3, "10.00", "2026-03-01"),
                compra(petr4, 4, "10.33", "2026-03-02"),
                venda(petr4, 2, "11.00", "2026-03-03")));

        assertThat(resultado.quantidade()).isEqualTo(5);
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("1.6229"));
        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("10.1886"));
    }

    @Test
    void deveRecusarVendaMaiorQueAPosicao() {
        List<Transacao> transacoes = List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                venda(petr4, 101, "12.00", "2026-03-02"));

        assertThatThrownBy(() -> CalculadoraDePosicao.calcular(transacoes))
                .isInstanceOf(VendaAcimaDaPosicaoException.class)
                .hasMessageContaining("PETR4")
                .hasMessageContaining("02/03/2026")
                .hasMessageContaining("100");
    }

    @Test
    void deveRecusarVendaSemNenhumaCompra() {
        List<Transacao> transacoes = List.of(venda(petr4, 1, "12.00", "2026-03-02"));

        assertThatThrownBy(() -> CalculadoraDePosicao.calcular(transacoes))
                .isInstanceOf(VendaAcimaDaPosicaoException.class);
    }

    @Test
    void deveOrdenarPorDataIndependenteDaOrdemDeRegistro() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                venda(petr4, 50, "13.00", "2026-03-10"),
                compra(petr4, 100, "10.00", "2026-03-01")));

        assertThat(resultado.quantidade()).isEqualTo(50);
        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("150.0000"));
    }

    @Test
    void deveConsiderarComprasAntesDasVendasNoMesmoDia() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                venda(petr4, 50, "13.00", "2026-03-01"),
                compra(petr4, 100, "10.00", "2026-03-01")));

        assertThat(resultado.quantidade()).isEqualTo(50);
    }

    @Test
    void deveRecusarCompraRetroativaQueInvalidaUmaVendaPosterior() {
        List<Transacao> transacoes = List.of(
                compra(petr4, 100, "10.00", "2026-01-10"),
                venda(petr4, 100, "12.00", "2026-02-10"),
                venda(petr4, 60, "11.00", "2026-01-20"));

        assertThatThrownBy(() -> CalculadoraDePosicao.calcular(transacoes))
                .isInstanceOf(VendaAcimaDaPosicaoException.class)
                .hasMessageContaining("10/02/2026");
    }

    @Test
    void deveIncluirAsTaxasDasComprasNoPrecoMedio() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "10.00", "2026-03-01")));

        assertThat(resultado.precoMedio()).isEqualTo(new BigDecimal("10.1000"));
    }

    @Test
    void deveDescontarAsTaxasDaVendaDoLucroRealizado() {
        ResultadoPosicao resultado = CalculadoraDePosicao.calcular(List.of(
                compra(petr4, 100, "10.00", "2026-03-01"),
                venda(petr4, 100, "12.00", "20.00", "2026-03-02")));

        assertThat(resultado.lucroRealizado()).isEqualTo(new BigDecimal("180.0000"));
    }

    @Test
    void deveDetalharCadaVendaComCustoRecebidoELucro() {
        ApuracaoDoAtivo apuracao = CalculadoraDePosicao.apurar(List.of(
                compra(petr4, 100, "30.00", "5.00", "2026-11-01"),
                compra(petr4, 100, "40.00", "5.00", "2026-11-02"),
                venda(petr4, 50, "45.00", "4.90", "2026-11-03")));

        assertThat(apuracao.vendas()).hasSize(1);
        VendaApurada venda = apuracao.vendas().get(0);
        assertThat(venda.precoMedioPago()).isEqualTo(new BigDecimal("35.0500"));
        assertThat(venda.custoDaVenda()).isEqualTo(new BigDecimal("1752.5000"));
        assertThat(venda.valorBruto()).isEqualTo(new BigDecimal("2250.0000"));
        assertThat(venda.valorLiquido()).isEqualTo(new BigDecimal("2245.1000"));
        assertThat(venda.lucro()).isEqualTo(new BigDecimal("492.6000"));
        assertThat(apuracao.posicao().quantidade()).isEqualTo(150);
        assertThat(apuracao.posicao().precoMedio()).isEqualTo(new BigDecimal("35.0500"));
        assertThat(apuracao.posicao().lucroRealizado()).isEqualTo(new BigDecimal("492.6000"));
    }

    @Test
    void deveFecharOCustoAtribuidoAsVendasComOTotalCompradoSemResto() {
        ApuracaoDoAtivo apuracao = CalculadoraDePosicao.apurar(List.of(
                compra(petr4, 3, "10.01", "0.01", "2026-01-01"),
                venda(petr4, 1, "11.00", "2026-01-02"),
                venda(petr4, 1, "11.00", "2026-01-03"),
                venda(petr4, 1, "11.00", "2026-01-04")));

        BigDecimal custoDasVendas = apuracao.vendas().stream()
                .map(VendaApurada::custoDaVenda)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(custoDasVendas).isEqualTo(new BigDecimal("30.0400"));
        assertThat(apuracao.posicao().quantidade()).isZero();
        assertThat(apuracao.posicao().precoMedio()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveManterOLucroDaVendaIgualAoLiquidoMenosOCusto() {
        ApuracaoDoAtivo apuracao = CalculadoraDePosicao.apurar(List.of(
                compra(petr4, 3, "10.00", "0.10", "2026-03-01"),
                compra(petr4, 4, "10.33", "0.07", "2026-03-02"),
                venda(petr4, 2, "11.00", "0.03", "2026-03-03")));

        VendaApurada venda = apuracao.vendas().get(0);

        assertThat(venda.lucro()).isEqualTo(venda.valorLiquido().subtract(venda.custoDaVenda()));
        assertThat(apuracao.posicao().lucroRealizado()).isEqualTo(venda.lucro());
    }
}
