package com.matheus.fintrack.painel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.config.PainelProperties;
import com.matheus.fintrack.config.ResilienciaProperties;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.cotacao.provider.SerieHistoricaProvider;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.cotacao.service.ExecutorResiliente;
import com.matheus.fintrack.painel.dto.CartaoDoPainelResponse;
import com.matheus.fintrack.painel.dto.PainelResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@ExtendWith(MockitoExtension.class)
class PainelServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-27T15:00:00Z");
    private static final Instant COTADO_EM = Instant.parse("2026-11-26T17:55:00Z");

    @Mock
    private CotacaoService cotacaoService;
    @Mock
    private CotacaoRepository cotacaoRepository;
    @Mock
    private AtivoRepository ativoRepository;
    @Mock
    private SerieHistoricaProvider provedorDaSerie;
    @Mock
    private SerieCache serieCache;

    private final ExecutorResiliente executor = new ExecutorResiliente(new ResilienciaProperties(
            new ResilienciaProperties.Tentativas(1, Duration.ofMillis(1)),
            new ResilienciaProperties.Disjuntor(50f, 10, 5, Duration.ofSeconds(60))));

    private PainelService service(List<String> iniciais, int maxAtivos) {
        return new PainelService(
                cotacaoService, cotacaoRepository, ativoRepository, provedorDaSerie, executor, serieCache,
                new PainelProperties(iniciais, maxAtivos, 30, Duration.ofHours(12), 100),
                Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @BeforeEach
    void nomeDoProvedor() {
        org.mockito.Mockito.lenient().when(provedorDaSerie.nome()).thenReturn("brapi-historico");
    }

    private static CotacaoResponse cotacao(String ticker, String preco, Instant cotadoEm) {
        return new CotacaoResponse(ticker, "Nome de " + ticker, TipoAtivo.ACAO, new BigDecimal(preco),
                new BigDecimal("1.25"), 1234L, cotadoEm, cotadoEm.plusSeconds(60), "brapi", false);
    }

    private static FechamentoDiario fechamento(String data, String preco, Long volume) {
        return new FechamentoDiario(LocalDate.parse(data), new BigDecimal(preco), volume);
    }

    @Test
    void deveMontarOCartaoComCotacaoSerieEEstatisticas() {
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", "40.0000", COTADO_EM));
        when(serieCache.buscar("PETR4", 30)).thenReturn(Optional.empty());
        List<FechamentoDiario> historico = List.of(
                fechamento("2026-11-24", "38.0000", 1000L), fechamento("2026-11-25", "39.0000", 3000L));
        when(provedorDaSerie.buscarFechamentos("PETR4", 30)).thenReturn(historico);

        PainelResponse painel = service(List.of("PETR4"), 1).montar();

        assertThat(painel.geradoEm()).isEqualTo(AGORA);
        assertThat(painel.aviso()).isEqualTo(PainelService.AVISO).contains("30 minutos");
        assertThat(painel.ativos()).hasSize(1);
        CartaoDoPainelResponse cartao = painel.ativos().getFirst();
        assertThat(cartao.ticker()).isEqualTo("PETR4");
        assertThat(cartao.preco()).isEqualTo(new BigDecimal("40.0000"));
        assertThat(cartao.variacaoPercentual()).isEqualTo(new BigDecimal("1.25"));
        assertThat(cartao.origemDaSerie()).isEqualTo("brapi");
        // o último ponto é o preço atual, no dia da cotação (em São Paulo)
        assertThat(cartao.serie()).extracting("data", "fechamento").containsExactly(
                tuple(LocalDate.parse("2026-11-24"), new BigDecimal("38.0000")),
                tuple(LocalDate.parse("2026-11-25"), new BigDecimal("39.0000")),
                tuple(LocalDate.parse("2026-11-26"), new BigDecimal("40.0000")));
        assertThat(cartao.estatisticas().minima()).isEqualTo(new BigDecimal("38.0000"));
        assertThat(cartao.estatisticas().maxima()).isEqualTo(new BigDecimal("40.0000"));
        assertThat(cartao.estatisticas().variacaoPeriodo()).isEqualTo(new BigDecimal("5.2632"));
        assertThat(cartao.estatisticas().variacaoSemana()).isNull();
        // o volume do dia de hoje (ponto sem volume) não entra na média
        assertThat(cartao.estatisticas().volumeMedio()).isEqualTo(2000L);
        assertThat(cartao.estatisticas().pregoes()).isEqualTo(3);
        verify(serieCache).guardar("PETR4", 30, historico);
    }

    @Test
    void deveUsarASerieDoCacheSemChamarOProvedor() {
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", "40.0000", COTADO_EM));
        when(serieCache.buscar("PETR4", 30)).thenReturn(Optional.of(List.of(fechamento("2026-11-25", "39.0000", 10L))));

        PainelResponse painel = service(List.of("PETR4"), 1).montar();

        assertThat(painel.ativos().getFirst().serie()).hasSize(2);
        verify(provedorDaSerie, never()).buscarFechamentos(anyString(), anyInt());
        verify(serieCache, never()).guardar(anyString(), anyInt(), any());
    }

    @Test
    void deveCairParaAsCotacoesJaColetadasQuandoOHistoricoDoProvedorFalha() {
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", "40.0000", COTADO_EM));
        when(serieCache.buscar("PETR4", 30)).thenReturn(Optional.empty());
        when(provedorDaSerie.buscarFechamentos("PETR4", 30)).thenThrow(new ProviderIndisponivelException("fora do ar"));
        Ativo ativo = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
        // da mais recente para a mais antiga, como o repositório devolve; duas cotações no dia 26
        Cotacao ultimaDe26 = CotacaoFixtures.cotacao(ativo, "40.00", Instant.parse("2026-11-26T20:55:00Z"), "brapi");
        Cotacao primeiraDe26 = CotacaoFixtures.cotacao(ativo, "39.50", Instant.parse("2026-11-26T13:00:00Z"), "brapi");
        Cotacao de25 = CotacaoFixtures.cotacao(ativo, "39.00", Instant.parse("2026-11-25T20:55:00Z"), "brapi");
        when(cotacaoRepository.buscarHistorico(eq("PETR4"), any(Instant.class), any(Instant.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ultimaDe26, primeiraDe26, de25)));

        CartaoDoPainelResponse cartao = service(List.of("PETR4"), 1).montar().ativos().getFirst();

        assertThat(cartao.origemDaSerie()).isEqualTo("coletado");
        assertThat(cartao.serie()).extracting("data", "fechamento").containsExactly(
                tuple(LocalDate.parse("2026-11-25"), new BigDecimal("39.0000")),
                tuple(LocalDate.parse("2026-11-26"), new BigDecimal("40.0000")));
        verify(serieCache, never()).guardar(anyString(), anyInt(), any());
    }

    @Test
    void deveDeixarDeForaOAtivoCujaCotacaoFalhaSemDerrubarOPainel() {
        when(cotacaoService.buscarAtual("PETR4")).thenThrow(new ProviderIndisponivelException("fora do ar"));
        when(cotacaoService.buscarAtual("VALE3")).thenReturn(cotacao("VALE3", "60.0000", COTADO_EM));
        when(serieCache.buscar("VALE3", 30)).thenReturn(Optional.of(List.of(fechamento("2026-11-25", "59.0000", 10L))));

        PainelResponse painel = service(List.of("PETR4", "VALE3"), 2).montar();

        assertThat(painel.ativos()).extracting(CartaoDoPainelResponse::ticker).containsExactly("VALE3");
    }

    @Test
    void deveDeixarDeForaOAtivoQueOProvedorNaoConhece() {
        when(cotacaoService.buscarAtual("PETR4")).thenThrow(new AtivoNaoEncontradoException("PETR4"));

        assertThat(service(List.of("PETR4"), 1).montar().ativos()).isEmpty();
    }

    @Test
    void deveListarOsIniciaisPrimeiroDepoisOsDoSistemaSemRepetirOuPassarDoLimite() {
        when(ativoRepository.findByTipoIn(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                CotacaoFixtures.ativo("VALE3", TipoAtivo.ACAO),
                CotacaoFixtures.ativo("ITUB4", TipoAtivo.ACAO),
                CotacaoFixtures.ativo("BBAS3", TipoAtivo.ACAO))));

        // "xx" não é ticker; "usd-brl" é o dólar, que não é ativo do painel
        List<String> tickers = service(List.of("petr4", "VALE3", "xx", "usd-brl"), 3).definirTickers();

        assertThat(tickers).containsExactly("PETR4", "VALE3", "ITUB4");
    }

    @Test
    void naoDeveConsultarOBancoQuandoOsIniciaisJaCompletamOLimite() {
        List<String> tickers = service(List.of("PETR4", "VALE3"), 2).definirTickers();

        assertThat(tickers).containsExactly("PETR4", "VALE3");
        verifyNoInteractions(ativoRepository);
    }
}
