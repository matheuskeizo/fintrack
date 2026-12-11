package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.dto.VariacaoResponse;
import com.matheus.fintrack.cotacao.mapper.CotacaoMapperImpl;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.HistoricoInsuficienteException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

@ExtendWith(MockitoExtension.class)
class HistoricoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-19T18:00:00Z");
    private static final Instant ATUAL_COTADO_EM = Instant.parse("2026-11-19T17:55:00Z");

    @Mock
    private CotacaoRepository cotacaoRepository;

    @Mock
    private AtivoRepository ativoRepository;

    private HistoricoService service;
    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);

    @BeforeEach
    void configurar() {
        service = new HistoricoService(
                cotacaoRepository, ativoRepository, new CotacaoMapperImpl(), Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveUsarOsUltimos30DiasQuandoNaoInformaPeriodo() {
        when(ativoRepository.existsByTicker("PETR4")).thenReturn(true);
        when(cotacaoRepository.buscarHistorico(any(), any(), any(), any())).thenReturn(Page.empty());

        service.historico("PETR4", null, null, 0, 20);

        ArgumentCaptor<Pageable> paginacao = ArgumentCaptor.forClass(Pageable.class);
        verify(cotacaoRepository).buscarHistorico(
                eq("PETR4"),
                eq(Instant.parse("2026-10-20T03:00:00Z")),
                eq(Instant.parse("2026-11-20T03:00:00Z")),
                paginacao.capture());
        assertThat(paginacao.getValue().getPageNumber()).isZero();
        assertThat(paginacao.getValue().getPageSize()).isEqualTo(20);
        assertThat(paginacao.getValue().getSort().getOrderFor("cotadoEm").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void deveIncluirOUltimoDiaInteiroNoIntervaloNoFusoDeSaoPaulo() {
        when(ativoRepository.existsByTicker("PETR4")).thenReturn(true);
        when(cotacaoRepository.buscarHistorico(any(), any(), any(), any())).thenReturn(Page.empty());

        service.historico("PETR4", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5), 0, 20);

        verify(cotacaoRepository).buscarHistorico(
                eq("PETR4"),
                eq(Instant.parse("2026-11-01T03:00:00Z")),
                eq(Instant.parse("2026-11-06T03:00:00Z")),
                any(Pageable.class));
    }

    @Test
    void deveDevolverPaginaComMetadadosEConteudoMapeado() {
        Cotacao primeira = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        Cotacao segunda = CotacaoFixtures.cotacao(petr4, "38.10", ATUAL_COTADO_EM.minusSeconds(1800), "brapi");
        Page<Cotacao> pagina = new PageImpl<>(List.of(primeira, segunda), PageRequest.of(1, 2), 5);
        when(ativoRepository.existsByTicker("PETR4")).thenReturn(true);
        when(cotacaoRepository.buscarHistorico(any(), any(), any(), any())).thenReturn(pagina);

        PaginaResponse<CotacaoResponse> resposta = service.historico("petr4", null, null, 1, 2);

        assertThat(resposta.conteudo()).extracting(CotacaoResponse::preco)
                .containsExactly(new BigDecimal("38.5200"), new BigDecimal("38.1000"));
        assertThat(resposta.pagina()).isEqualTo(1);
        assertThat(resposta.tamanho()).isEqualTo(2);
        assertThat(resposta.totalElementos()).isEqualTo(5);
        assertThat(resposta.totalPaginas()).isEqualTo(3);
    }

    @Test
    void deveConsultarOHistoricoDoDolarPeloApelido() {
        when(ativoRepository.existsByTicker("USD-BRL")).thenReturn(true);
        when(cotacaoRepository.buscarHistorico(any(), any(), any(), any())).thenReturn(Page.empty());

        service.historico("dolar", null, null, 0, 20);

        verify(cotacaoRepository).buscarHistorico(eq("USD-BRL"), any(), any(), any(Pageable.class));
    }

    @Test
    void deveAceitarIntervaloDeExatamente366Dias() {
        when(ativoRepository.existsByTicker("PETR4")).thenReturn(true);
        when(cotacaoRepository.buscarHistorico(any(), any(), any(), any())).thenReturn(Page.empty());

        PaginaResponse<CotacaoResponse> resposta =
                service.historico("PETR4", LocalDate.of(2025, 11, 18), LocalDate.of(2026, 11, 19), 0, 20);

        assertThat(resposta.conteudo()).isEmpty();
    }

    @Test
    void deveRejeitarIntervaloMaiorQue366Dias() {
        assertThatThrownBy(() -> service.historico(
                "PETR4", LocalDate.of(2025, 11, 17), LocalDate.of(2026, 11, 19), 0, 20))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }

    @Test
    void deveRejeitarDataInicialPosteriorAFinal() {
        assertThatThrownBy(() -> service.historico(
                "PETR4", LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1), 0, 20))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }

    @Test
    void deveRejeitarPaginaNegativa() {
        assertThatThrownBy(() -> service.historico("PETR4", null, null, -1, 20))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }

    @Test
    void deveRejeitarTamanhoForaDoLimite() {
        assertThatThrownBy(() -> service.historico("PETR4", null, null, 0, 0))
                .isInstanceOf(ParametroInvalidoException.class);
        assertThatThrownBy(() -> service.historico("PETR4", null, null, 0, 101))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }

    @Test
    void deveRejeitarTickerInvalido() {
        assertThatThrownBy(() -> service.historico("PETR", null, null, 0, 20))
                .isInstanceOf(TickerInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }

    @Test
    void deveRetornar404QuandoOAtivoNuncaFoiConsultado() {
        when(ativoRepository.existsByTicker("PETR4")).thenReturn(false);

        assertThatThrownBy(() -> service.historico("PETR4", null, null, 0, 20))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verify(cotacaoRepository, never()).buscarHistorico(any(), any(), any(), any());
    }

    @Test
    void deveCalcularVariacaoContraACotacaoDoInicioDoPeriodo() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        Cotacao inicial = CotacaoFixtures.cotacao(petr4, "35.00", Instant.parse("2026-11-12T17:00:00Z"), "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(
                "PETR4", Instant.parse("2026-11-12T17:55:00Z"))).thenReturn(Optional.of(inicial));

        VariacaoResponse variacao = service.variacao("PETR4", "7d");

        assertThat(variacao.ticker()).isEqualTo("PETR4");
        assertThat(variacao.periodo()).isEqualTo("7d");
        assertThat(variacao.precoInicial()).isEqualTo(new BigDecimal("35.0000"));
        assertThat(variacao.precoFinal()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(variacao.variacaoAbsoluta()).isEqualTo(new BigDecimal("3.5200"));
        assertThat(variacao.variacaoPercentual()).isEqualTo(new BigDecimal("10.0571"));
        assertThat(variacao.inicioEm()).isEqualTo(Instant.parse("2026-11-12T17:00:00Z"));
        assertThat(variacao.fimEm()).isEqualTo(ATUAL_COTADO_EM);
        assertThat(variacao.periodoCompleto()).isTrue();
    }

    @Test
    void deveCalcularVariacaoNegativa() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.00", ATUAL_COTADO_EM, "brapi");
        Cotacao inicial = CotacaoFixtures.cotacao(petr4, "40.00", Instant.parse("2026-11-12T17:00:00Z"), "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(any(), any()))
                .thenReturn(Optional.of(inicial));

        VariacaoResponse variacao = service.variacao("PETR4", "7d");

        assertThat(variacao.variacaoAbsoluta()).isEqualTo(new BigDecimal("-2.0000"));
        assertThat(variacao.variacaoPercentual()).isEqualTo(new BigDecimal("-5.0000"));
    }

    @Test
    void deveSomarMesesNoCalendarioEmVezDeContarDias() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        Cotacao inicial = CotacaoFixtures.cotacao(petr4, "35.00", Instant.parse("2026-10-19T17:00:00Z"), "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(
                "PETR4", Instant.parse("2026-10-19T17:55:00Z"))).thenReturn(Optional.of(inicial));

        VariacaoResponse variacao = service.variacao("PETR4", "1m");

        assertThat(variacao.periodo()).isEqualTo("1m");
        assertThat(variacao.periodoCompleto()).isTrue();
    }

    @Test
    void deveUsarACotacaoMaisAntigaDisponivelEMarcarPeriodoIncompleto() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        Cotacao maisAntiga = CotacaoFixtures.cotacao(petr4, "37.00", Instant.parse("2026-11-15T17:00:00Z"), "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmGreaterThanEqualOrderByCotadoEmAsc(
                "PETR4", Instant.parse("2026-11-12T17:55:00Z"))).thenReturn(Optional.of(maisAntiga));

        VariacaoResponse variacao = service.variacao("PETR4", "7d");

        assertThat(variacao.periodoCompleto()).isFalse();
        assertThat(variacao.precoInicial()).isEqualTo(new BigDecimal("37.0000"));
        assertThat(variacao.inicioEm()).isEqualTo(Instant.parse("2026-11-15T17:00:00Z"));
    }

    @Test
    void deveFalharQuandoSoExisteUmaCotacaoParaComparar() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmGreaterThanEqualOrderByCotadoEmAsc(any(), any()))
                .thenReturn(Optional.of(atual));

        assertThatThrownBy(() -> service.variacao("PETR4", "7d"))
                .isInstanceOf(HistoricoInsuficienteException.class);
    }

    @Test
    void deveFalharQuandoNaoHaNenhumaCotacaoNoPeriodo() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmGreaterThanEqualOrderByCotadoEmAsc(any(), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.variacao("PETR4", "7d"))
                .isInstanceOf(HistoricoInsuficienteException.class);
    }

    @Test
    void deveFalharQuandoOPrecoInicialEZeroParaNaoDividirPorZero() {
        Cotacao atual = CotacaoFixtures.cotacao(petr4, "38.52", ATUAL_COTADO_EM, "brapi");
        Cotacao inicial = CotacaoFixtures.cotacao(petr4, "0", Instant.parse("2026-11-12T17:00:00Z"), "brapi");
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(atual));
        when(cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(any(), any()))
                .thenReturn(Optional.of(inicial));

        assertThatThrownBy(() -> service.variacao("PETR4", "7d"))
                .isInstanceOf(HistoricoInsuficienteException.class);
    }

    @Test
    void deveRetornar404QuandoNaoHaCotacoesDoAtivo() {
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.variacao("PETR4", "7d"))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveRejeitarPeriodoInvalidoSemConsultarNada() {
        assertThatThrownBy(() -> service.variacao("PETR4", "abc"))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(cotacaoRepository, ativoRepository);
    }
}
