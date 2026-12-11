package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.mapper.CotacaoMapperImpl;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

@ExtendWith(MockitoExtension.class)
class CotacaoServiceTest {

    private static final Instant COTADO_EM = Instant.parse("2026-11-19T17:55:00Z");

    @Mock
    private CotacaoColetor coletor;

    @Mock
    private CotacaoCache cache;

    @Mock
    private CotacaoRepository cotacaoRepository;

    @Mock
    private ApplicationEventPublisher publicador;

    private CotacaoService service;

    @BeforeEach
    void configurar() {
        service = new CotacaoService(coletor, cache, cotacaoRepository, new CotacaoMapperImpl(), publicador);
    }

    @Test
    void deveResponderDoCacheSemColetarNada() {
        CotacaoResponse emCache = resposta("PETR4", TipoAtivo.ACAO, "38.5200");
        when(cache.buscar("PETR4")).thenReturn(Optional.of(emCache));

        CotacaoResponse resposta = service.buscarAtual("PETR4");

        assertThat(resposta).isSameAs(emCache);
        verifyNoInteractions(coletor, cotacaoRepository, publicador);
    }

    @Test
    void devePublicarUmEventoQuandoColetaUmaCotacaoNova() {
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        when(coletor.coletar("PETR4", TipoAtivo.ACAO))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "38.52", COTADO_EM, "brapi"));

        CotacaoResponse coletada = service.coletar("PETR4", TipoAtivo.ACAO);

        ArgumentCaptor<CotacaoAtualizadaEvent> evento = ArgumentCaptor.forClass(CotacaoAtualizadaEvent.class);
        verify(publicador).publishEvent(evento.capture());
        assertThat(evento.getValue().cotacao()).isEqualTo(coletada);
    }

    @Test
    void naoDevePublicarEventoQuandoOsProvedoresFalhamEUsaAUltimaSalva() {
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        when(cache.buscar("PETR4")).thenReturn(Optional.empty());
        when(coletor.coletar("PETR4", TipoAtivo.ACAO)).thenThrow(new ProviderIndisponivelException("fora do ar"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(CotacaoFixtures.cotacao(ativo, "38.52", COTADO_EM, "brapi")));

        CotacaoResponse resposta = service.buscarAtual("PETR4");

        assertThat(resposta.desatualizada()).isTrue();
        verifyNoInteractions(publicador);
    }

    @Test
    void deveColetarMapearEGuardarNoCacheQuandoNaoHaEntrada() {
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        when(cache.buscar("PETR4")).thenReturn(Optional.empty());
        when(coletor.coletar("PETR4", TipoAtivo.ACAO))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "38.52", COTADO_EM, "brapi"));

        CotacaoResponse resposta = service.buscarAtual(" petr4 ");

        assertThat(resposta.ticker()).isEqualTo("PETR4");
        assertThat(resposta.tipo()).isEqualTo(TipoAtivo.ACAO);
        assertThat(resposta.preco()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(resposta.fonte()).isEqualTo("brapi");
        assertThat(resposta.desatualizada()).isFalse();
        verify(cache).guardar(resposta);
    }

    @Test
    void deveClassificarTickerTerminadoEm11ComoFii() {
        Ativo ativo = CotacaoFixtures.ativo("HGLG11", TipoAtivo.FII);
        when(cache.buscar("HGLG11")).thenReturn(Optional.empty());
        when(coletor.coletar("HGLG11", TipoAtivo.FII))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "160.10", COTADO_EM, "brapi"));

        CotacaoResponse resposta = service.buscarAtual("hglg11");

        assertThat(resposta.tipo()).isEqualTo(TipoAtivo.FII);
    }

    @Test
    void deveBuscarODolarPeloParDeMoedas() {
        Ativo ativo = CotacaoFixtures.ativo("USD-BRL", TipoAtivo.MOEDA);
        when(cache.buscar("USD-BRL")).thenReturn(Optional.empty());
        when(coletor.coletar("USD-BRL", TipoAtivo.MOEDA))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "5.7276", COTADO_EM, "awesomeapi"));

        CotacaoResponse resposta = service.buscarDolar();

        assertThat(resposta.ticker()).isEqualTo("USD-BRL");
        assertThat(resposta.tipo()).isEqualTo(TipoAtivo.MOEDA);
        assertThat(resposta.preco()).isEqualTo(new BigDecimal("5.7276"));
    }

    @Test
    void deveAceitarOApelidoDolarComoTicker() {
        Ativo ativo = CotacaoFixtures.ativo("USD-BRL", TipoAtivo.MOEDA);
        when(cache.buscar("USD-BRL")).thenReturn(Optional.empty());
        when(coletor.coletar("USD-BRL", TipoAtivo.MOEDA))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "5.7276", COTADO_EM, "awesomeapi"));

        assertThat(service.buscarAtual("dolar").ticker()).isEqualTo("USD-BRL");
    }

    @Test
    void deveRejeitarTickerInvalidoSemConsultarNada() {
        assertThatThrownBy(() -> service.buscarAtual("PETR"))
                .isInstanceOf(TickerInvalidoException.class);

        verifyNoInteractions(coletor, cache, cotacaoRepository);
    }

    @Test
    void deveDevolverAUltimaCotacaoSalvaComoDesatualizadaQuandoOsProvedoresFalham() {
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        when(cache.buscar("PETR4")).thenReturn(Optional.empty());
        when(coletor.coletar("PETR4", TipoAtivo.ACAO)).thenThrow(new ProviderIndisponivelException("fora do ar"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(CotacaoFixtures.cotacao(ativo, "38.52", COTADO_EM, "brapi")));

        CotacaoResponse resposta = service.buscarAtual("PETR4");

        assertThat(resposta.desatualizada()).isTrue();
        assertThat(resposta.preco()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(resposta.cotadoEm()).isEqualTo(COTADO_EM);
        verify(cache, never()).guardar(any());
    }

    @Test
    void devePropagarAFalhaQuandoNaoHaNadaSalvoParaServirDeFallback() {
        when(cache.buscar("PETR4")).thenReturn(Optional.empty());
        when(coletor.coletar("PETR4", TipoAtivo.ACAO)).thenThrow(new ProviderIndisponivelException("fora do ar"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.buscarAtual("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class)
                .hasMessage("fora do ar");
    }

    @Test
    void naoDeveUsarFallbackQuandoOAtivoNaoExiste() {
        when(cache.buscar("XXXX3")).thenReturn(Optional.empty());
        when(coletor.coletar("XXXX3", TipoAtivo.ACAO)).thenThrow(new AtivoNaoEncontradoException("XXXX3"));

        assertThatThrownBy(() -> service.buscarAtual("XXXX3"))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verifyNoInteractions(cotacaoRepository);
        verify(cache, never()).guardar(any());
    }

    @Test
    void deveForcarColetaEAquecerOCacheSemLerDele() {
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        when(coletor.coletar("PETR4", TipoAtivo.ACAO))
                .thenReturn(CotacaoFixtures.cotacao(ativo, "38.52", COTADO_EM, "brapi"));

        CotacaoResponse resposta = service.coletar("PETR4", TipoAtivo.ACAO);

        ArgumentCaptor<CotacaoResponse> guardada = ArgumentCaptor.forClass(CotacaoResponse.class);
        verify(cache).guardar(guardada.capture());
        assertThat(guardada.getValue()).isEqualTo(resposta);
        verify(cache, never()).buscar(any());
    }

    private CotacaoResponse resposta(String ticker, TipoAtivo tipo, String preco) {
        Instant coletadoEm = COTADO_EM.plusSeconds(300);
        return new CotacaoResponse(ticker, "Nome de teste", tipo, new BigDecimal(preco),
                new BigDecimal("1.2345"), 1_000L, COTADO_EM, coletadoEm, "brapi", false);
    }
}
