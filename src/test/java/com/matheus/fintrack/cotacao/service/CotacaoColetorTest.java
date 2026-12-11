package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.service.AtivoService;
import com.matheus.fintrack.config.ResilienciaProperties;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.cotacao.provider.CotacaoProvider;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

@ExtendWith(MockitoExtension.class)
class CotacaoColetorTest {

    private static final Instant AGORA = Instant.parse("2026-11-19T18:00:00Z");
    private static final Instant COTADO_EM = Instant.parse("2026-11-19T17:55:00Z");

    @Mock
    private CotacaoProvider primeiroProvider;

    @Mock
    private CotacaoProvider segundoProvider;

    @Mock
    private AtivoService ativoService;

    @Mock
    private CotacaoRepository cotacaoRepository;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo dolar = CotacaoFixtures.ativo("USD-BRL", TipoAtivo.MOEDA);

    @BeforeEach
    void configurar() {
        lenient().when(primeiroProvider.nome()).thenReturn("primeiro");
        lenient().when(segundoProvider.nome()).thenReturn("segundo");
    }

    @Test
    void deveBuscarEPersistirCotacaoNova() {
        CotacaoExterna externa = CotacaoFixtures.externa("Petrobras", "38.52", COTADO_EM, "brapi");
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("PETR4")).thenReturn(externa);
        when(ativoService.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO)).thenReturn(petr4);
        when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "brapi")).thenReturn(Optional.empty());
        when(cotacaoRepository.saveAndFlush(any(Cotacao.class))).thenAnswer(chamada -> chamada.getArgument(0));

        Cotacao resultado = coletor(1).coletar("PETR4", TipoAtivo.ACAO);

        ArgumentCaptor<Cotacao> salva = ArgumentCaptor.forClass(Cotacao.class);
        verify(cotacaoRepository).saveAndFlush(salva.capture());
        assertThat(resultado).isSameAs(salva.getValue());
        assertThat(salva.getValue().getAtivo()).isSameAs(petr4);
        assertThat(salva.getValue().getCotadoEm()).isEqualTo(COTADO_EM);
        assertThat(salva.getValue().getColetadoEm()).isEqualTo(AGORA);
        assertThat(salva.getValue().getFonte()).isEqualTo("brapi");
    }

    @Test
    void naoDeveDuplicarCotacaoJaSalvaComMesmoHorarioEFonte() {
        CotacaoExterna externa = CotacaoFixtures.externa("Petrobras", "38.52", COTADO_EM, "brapi");
        Cotacao existente = CotacaoFixtures.cotacao(petr4, "38.52", COTADO_EM, "brapi");
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("PETR4")).thenReturn(externa);
        when(ativoService.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO)).thenReturn(petr4);
        when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "brapi"))
                .thenReturn(Optional.of(existente));

        Cotacao resultado = coletor(1).coletar("PETR4", TipoAtivo.ACAO);

        assertThat(resultado).isSameAs(existente);
        verify(cotacaoRepository, never()).saveAndFlush(any());
    }

    @Test
    void deveAproveitarACotacaoDoConcorrenteQuandoOIndiceUnicoRejeitaAInsercao() {
        CotacaoExterna externa = CotacaoFixtures.externa("Petrobras", "38.52", COTADO_EM, "brapi");
        Cotacao doConcorrente = CotacaoFixtures.cotacao(petr4, "38.52", COTADO_EM, "brapi");
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("PETR4")).thenReturn(externa);
        when(ativoService.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO)).thenReturn(petr4);
        when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "brapi"))
                .thenReturn(Optional.empty(), Optional.of(doConcorrente));
        when(cotacaoRepository.saveAndFlush(any(Cotacao.class)))
                .thenThrow(new DataIntegrityViolationException("uk_cotacao_ativo_cotado_em_fonte"));

        Cotacao resultado = coletor(1).coletar("PETR4", TipoAtivo.ACAO);

        assertThat(resultado).isSameAs(doConcorrente);
    }

    @Test
    void devePropagarOErroQuandoAViolacaoNaoEraDeDuplicidade() {
        CotacaoExterna externa = CotacaoFixtures.externa("Petrobras", "38.52", COTADO_EM, "brapi");
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("PETR4")).thenReturn(externa);
        when(ativoService.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO)).thenReturn(petr4);
        when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "brapi"))
                .thenReturn(Optional.empty());
        when(cotacaoRepository.saveAndFlush(any(Cotacao.class)))
                .thenThrow(new DataIntegrityViolationException("outra violação"));

        assertThatThrownBy(() -> coletor(1).coletar("PETR4", TipoAtivo.ACAO))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deveUsarOProximoProvedorQuandoOPrimeiroFalha() {
        CotacaoExterna externa = CotacaoFixtures.externa("Dólar", "5.7276", COTADO_EM, "segundo");
        prepararDolarNoSegundoProvedor(externa);
        when(primeiroProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        when(primeiroProvider.buscar("USD-BRL")).thenThrow(new ProviderIndisponivelException("fora do ar"));

        Cotacao resultado = coletor(1).coletar("USD-BRL", TipoAtivo.MOEDA);

        assertThat(resultado.getFonte()).isEqualTo("segundo");
    }

    @Test
    void deveIgnorarProvedorQueNaoSuportaOTipo() {
        CotacaoExterna externa = CotacaoFixtures.externa("Dólar", "5.7276", COTADO_EM, "segundo");
        prepararDolarNoSegundoProvedor(externa);
        when(primeiroProvider.suporta(TipoAtivo.MOEDA)).thenReturn(false);

        coletor(1).coletar("USD-BRL", TipoAtivo.MOEDA);

        verify(primeiroProvider, never()).buscar(any());
    }

    @Test
    void deveFalharComAUltimaFalhaQuandoTodosOsProvedoresFalham() {
        when(primeiroProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        when(primeiroProvider.buscar("USD-BRL")).thenThrow(new ProviderIndisponivelException("falha 1"));
        when(segundoProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        when(segundoProvider.buscar("USD-BRL")).thenThrow(new ProviderIndisponivelException("falha 2"));

        assertThatThrownBy(() -> coletor(1).coletar("USD-BRL", TipoAtivo.MOEDA))
                .isInstanceOf(ProviderIndisponivelException.class)
                .hasMessage("falha 2");

        verifyNoInteractions(ativoService, cotacaoRepository);
    }

    @Test
    void deveFalharQuandoNenhumProvedorSuportaOTipo() {
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(false);
        when(segundoProvider.suporta(TipoAtivo.ACAO)).thenReturn(false);

        assertThatThrownBy(() -> coletor(1).coletar("PETR4", TipoAtivo.ACAO))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void devePropagarAtivoNaoEncontradoSemTentarOutroProvedorNemPersistir() {
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("XXXX3")).thenThrow(new AtivoNaoEncontradoException("XXXX3"));

        assertThatThrownBy(() -> coletor(1).coletar("XXXX3", TipoAtivo.ACAO))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verify(segundoProvider, never()).buscar(any());
        verifyNoInteractions(ativoService, cotacaoRepository);
    }

    @Test
    void deveRepetirFalhaTransitoriaAntesDeDesistirDoProvedor() {
        CotacaoExterna externa = CotacaoFixtures.externa("Petrobras", "38.52", COTADO_EM, "brapi");
        when(primeiroProvider.suporta(TipoAtivo.ACAO)).thenReturn(true);
        when(primeiroProvider.buscar("PETR4"))
                .thenThrow(new FalhaTransitoriaException("instável", null))
                .thenReturn(externa);
        when(ativoService.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO)).thenReturn(petr4);
        when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "brapi")).thenReturn(Optional.empty());
        when(cotacaoRepository.saveAndFlush(any(Cotacao.class))).thenAnswer(chamada -> chamada.getArgument(0));

        coletor(3).coletar("PETR4", TipoAtivo.ACAO);

        verify(primeiroProvider, times(2)).buscar("PETR4");
        verify(segundoProvider, never()).buscar(any());
    }

    @Test
    void devePularProvedorComDisjuntorAbertoSemChamalo() {
        CotacaoExterna externa = CotacaoFixtures.externa("Dólar", "5.7276", COTADO_EM, "segundo");
        prepararDolarNoSegundoProvedor(externa);
        when(primeiroProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        when(primeiroProvider.buscar("USD-BRL")).thenThrow(new ProviderIndisponivelException("fora do ar"));
        CotacaoColetor coletor = coletor(1);

        coletor.coletar("USD-BRL", TipoAtivo.MOEDA);
        coletor.coletar("USD-BRL", TipoAtivo.MOEDA);
        Cotacao terceira = coletor.coletar("USD-BRL", TipoAtivo.MOEDA);

        assertThat(terceira.getFonte()).isEqualTo("segundo");
        verify(primeiroProvider, times(2)).buscar("USD-BRL");
        verify(segundoProvider, times(3)).buscar("USD-BRL");
    }

    @Test
    void deveRegistrarCausaDoDisjuntorAbertoQuandoNaoHaOutroProvedor() {
        when(primeiroProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        when(segundoProvider.suporta(TipoAtivo.MOEDA)).thenReturn(false);
        when(primeiroProvider.buscar("USD-BRL")).thenThrow(new ProviderIndisponivelException("fora do ar"));
        CotacaoColetor coletor = coletor(1);

        for (int tentativa = 0; tentativa < 2; tentativa++) {
            assertThatThrownBy(() -> coletor.coletar("USD-BRL", TipoAtivo.MOEDA))
                    .isInstanceOf(ProviderIndisponivelException.class);
        }

        assertThatThrownBy(() -> coletor.coletar("USD-BRL", TipoAtivo.MOEDA))
                .isInstanceOf(ProviderIndisponivelException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
    }

    private void prepararDolarNoSegundoProvedor(CotacaoExterna externa) {
        lenient().when(segundoProvider.suporta(TipoAtivo.MOEDA)).thenReturn(true);
        lenient().when(segundoProvider.buscar("USD-BRL")).thenReturn(externa);
        lenient().when(ativoService.obterOuCriar("USD-BRL", "Dólar", TipoAtivo.MOEDA)).thenReturn(dolar);
        lenient().when(cotacaoRepository.findByAtivoIdAndCotadoEmAndFonte(1L, COTADO_EM, "segundo"))
                .thenReturn(Optional.empty());
        lenient().when(cotacaoRepository.saveAndFlush(any(Cotacao.class)))
                .thenAnswer(chamada -> chamada.getArgument(0));
    }

    private CotacaoColetor coletor(int tentativas) {
        ExecutorResiliente executor = new ExecutorResiliente(new ResilienciaProperties(
                new ResilienciaProperties.Tentativas(tentativas, Duration.ofMillis(1)),
                new ResilienciaProperties.Disjuntor(50f, 2, 2, Duration.ofSeconds(60))));
        return new CotacaoColetor(
                List.of(primeiroProvider, segundoProvider),
                executor,
                ativoService,
                cotacaoRepository,
                Clock.fixed(AGORA, ZoneOffset.UTC));
    }
}
