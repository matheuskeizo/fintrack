package com.matheus.fintrack.carteira.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.USUARIO_ID;
import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.venda;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.ExtratoResponse;
import com.matheus.fintrack.carteira.dto.LinhaDoExtratoResponse;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

@ExtendWith(MockitoExtension.class)
class ExtratoServiceTest {

    @Mock
    private TransacaoRepository repositorio;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo vale3 = CotacaoFixtures.ativo("VALE3", TipoAtivo.ACAO);
    private ExtratoService service;

    @BeforeEach
    void configurar() {
        service = new ExtratoService(repositorio);
        // lenient: os testes de validação falham antes de consultar o repositório.
        // Na ordem em que foram registradas (id crescente). Lucro da venda: 50 x 45 - 4,90 - 50 x 35,05 = 492,60.
        lenient().when(repositorio.findByUsuarioIdOrderByIdAsc(USUARIO_ID)).thenReturn(List.of(
                comId(1, compra(petr4, 100, "30.00", "5.00", "2026-11-01")),
                comId(2, compra(petr4, 100, "40.00", "5.00", "2026-11-02")),
                comId(3, venda(petr4, 50, "45.00", "4.90", "2026-11-03")),
                comId(4, compra(vale3, 10, "60.00", "2026-11-03"))));
    }

    @Test
    void deveListarDaMaisRecenteParaAMaisAntigaDesempatandoPeloRegistroMaisNovo() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, null, null, null, null, 0, 20);

        assertThat(extrato.transacoes().conteudo()).extracting(LinhaDoExtratoResponse::id)
                .containsExactly(4L, 3L, 2L, 1L);
        assertThat(extrato.transacoes().totalElementos()).isEqualTo(4);
        assertThat(extrato.transacoes().totalPaginas()).isEqualTo(1);
    }

    @Test
    void deveMostrarQuantoSePagouQuantoEntrouEOLucroDaVenda() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, null, TipoTransacao.VENDA, null, null, 0, 20);

        LinhaDoExtratoResponse linha = extrato.transacoes().conteudo().get(0);
        assertThat(linha.ticker()).isEqualTo("PETR4");
        assertThat(linha.tipo()).isEqualTo(TipoTransacao.VENDA);
        assertThat(linha.valorTotal()).isEqualTo(new BigDecimal("2245.1000"));
        assertThat(linha.venda().precoMedioPago()).isEqualTo(new BigDecimal("35.0500"));
        assertThat(linha.venda().custoDaVenda()).isEqualTo(new BigDecimal("1752.5000"));
        assertThat(linha.venda().valorRecebido()).isEqualTo(new BigDecimal("2245.1000"));
        assertThat(linha.venda().lucro()).isEqualTo(new BigDecimal("492.6000"));
        assertThat(linha.venda().lucroPercentual()).isEqualTo(new BigDecimal("28.1084"));
    }

    @Test
    void deveCalcularOValorTotalDaCompraComAsTaxas() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, "PETR4", TipoTransacao.COMPRA, null, null, 0, 20);

        LinhaDoExtratoResponse maisRecente = extrato.transacoes().conteudo().get(0);
        assertThat(maisRecente.id()).isEqualTo(2L);
        assertThat(maisRecente.valorTotal()).isEqualTo(new BigDecimal("4005.0000"));
        assertThat(maisRecente.taxas()).isEqualTo(new BigDecimal("5.0000"));
        assertThat(maisRecente.venda()).isNull();
    }

    @Test
    void deveSomarOsTotaisDeTodasAsTransacoesDoFiltroEmTodasAsPaginas() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, null, null, null, null, 0, 1);

        assertThat(extrato.transacoes().conteudo()).hasSize(1);
        assertThat(extrato.resumo().compras()).isEqualTo(3);
        assertThat(extrato.resumo().vendas()).isEqualTo(1);
        assertThat(extrato.resumo().totalComprado()).isEqualTo(new BigDecimal("7610.0000"));
        assertThat(extrato.resumo().totalVendido()).isEqualTo(new BigDecimal("2245.1000"));
        assertThat(extrato.resumo().custoDasVendas()).isEqualTo(new BigDecimal("1752.5000"));
        assertThat(extrato.resumo().lucroRealizado()).isEqualTo(new BigDecimal("492.6000"));
        assertThat(extrato.resumo().totalTaxas()).isEqualTo(new BigDecimal("14.9000"));
    }

    @Test
    void naoDeveMudarOLucroDaVendaQuandoOFiltroEscondeAsCompras() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, null, TipoTransacao.VENDA, null, null, 0, 20);

        assertThat(extrato.transacoes().totalElementos()).isEqualTo(1);
        assertThat(extrato.resumo().compras()).isZero();
        assertThat(extrato.resumo().lucroRealizado()).isEqualTo(new BigDecimal("492.6000"));
    }

    @Test
    void deveFiltrarPorTickerSemDiferenciarMaiusculas() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, "  vale3 ", null, null, null, 0, 20);

        assertThat(extrato.transacoes().conteudo()).extracting(LinhaDoExtratoResponse::ticker).containsExactly("VALE3");
    }

    @Test
    void deveFiltrarPorIntervaloDeDatasComLimitesInclusivos() {
        ExtratoResponse extrato = service.extrato(
                USUARIO_ID, null, null, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3), 0, 20);

        assertThat(extrato.transacoes().conteudo()).extracting(LinhaDoExtratoResponse::id).containsExactly(4L, 3L, 2L);
    }

    @Test
    void devePaginarEmMemoria() {
        ExtratoResponse segundaPagina = service.extrato(USUARIO_ID, null, null, null, null, 1, 3);

        assertThat(segundaPagina.transacoes().conteudo()).extracting(LinhaDoExtratoResponse::id).containsExactly(1L);
        assertThat(segundaPagina.transacoes().pagina()).isEqualTo(1);
        assertThat(segundaPagina.transacoes().tamanho()).isEqualTo(3);
        assertThat(segundaPagina.transacoes().totalElementos()).isEqualTo(4);
        assertThat(segundaPagina.transacoes().totalPaginas()).isEqualTo(2);
    }

    @Test
    void deveDevolverPaginaVaziaAlemDoFim() {
        ExtratoResponse alemDoFim = service.extrato(USUARIO_ID, null, null, null, null, 5, 20);

        assertThat(alemDoFim.transacoes().conteudo()).isEmpty();
        assertThat(alemDoFim.transacoes().totalElementos()).isEqualTo(4);
    }

    @Test
    void deveDevolverTotaisZeradosQuandoNadaPassaPeloFiltro() {
        ExtratoResponse extrato = service.extrato(USUARIO_ID, "ITUB4", null, null, null, 0, 20);

        assertThat(extrato.transacoes().conteudo()).isEmpty();
        assertThat(extrato.transacoes().totalPaginas()).isZero();
        assertThat(extrato.resumo().compras()).isZero();
        assertThat(extrato.resumo().vendas()).isZero();
        assertThat(extrato.resumo().lucroRealizado()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveRecusarDatasInvertidas() {
        assertThatThrownBy(() -> service.extrato(
                USUARIO_ID, null, null, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1), 0, 20))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("data inicial");
    }

    @Test
    void deveRecusarPaginacaoForaDosLimites() {
        assertThatThrownBy(() -> service.extrato(USUARIO_ID, null, null, null, null, 0, 101))
                .isInstanceOf(ParametroInvalidoException.class);
        assertThatThrownBy(() -> service.extrato(USUARIO_ID, null, null, null, null, -1, 20))
                .isInstanceOf(ParametroInvalidoException.class);
    }

    @Test
    void deveRecusarTickerComFormatoInvalido() {
        assertThatThrownBy(() -> service.extrato(USUARIO_ID, "XYZ", null, null, null, 0, 20))
                .isInstanceOf(TickerInvalidoException.class);
    }

    private static Transacao comId(long id, Transacao transacao) {
        ReflectionTestUtils.setField(transacao, "id", id);
        return transacao;
    }
}
