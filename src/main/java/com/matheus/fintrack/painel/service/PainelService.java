package com.matheus.fintrack.painel.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.config.PainelProperties;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.provider.SerieHistoricaProvider;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.cotacao.service.ExecutorResiliente;
import com.matheus.fintrack.painel.dto.CartaoDoPainelResponse;
import com.matheus.fintrack.painel.dto.EstatisticasResponse;
import com.matheus.fintrack.painel.dto.PainelResponse;
import com.matheus.fintrack.painel.dto.PontoDaSerieResponse;
import com.matheus.fintrack.painel.model.EstatisticasDaSerie;
import com.matheus.fintrack.painel.model.SerieDoPainel;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Fuso;

@Service
public class PainelService {

    public static final String AVISO = "Cotações com atraso de cerca de 30 minutos (plano gratuito da brapi). "
            + "Não são dados em tempo real da B3.";

    static final String ORIGEM_PROVEDOR = "brapi";
    static final String ORIGEM_COLETADA = "coletado";

    private static final Logger log = LoggerFactory.getLogger(PainelService.class);
    private static final List<TipoAtivo> TIPOS_DA_B3 = List.of(TipoAtivo.ACAO, TipoAtivo.FII);
    private static final int LIMITE_DE_COTACOES_GUARDADAS = 2000;

    private final CotacaoService cotacaoService;
    private final CotacaoRepository cotacaoRepository;
    private final AtivoRepository ativoRepository;
    private final SerieHistoricaProvider provedorDaSerie;
    private final ExecutorResiliente executor;
    private final SerieCache serieCache;
    private final PainelProperties propriedades;
    private final Clock relogio;

    public PainelService(
            CotacaoService cotacaoService,
            CotacaoRepository cotacaoRepository,
            AtivoRepository ativoRepository,
            SerieHistoricaProvider provedorDaSerie,
            ExecutorResiliente executor,
            SerieCache serieCache,
            PainelProperties propriedades,
            Clock relogio) {
        this.cotacaoService = cotacaoService;
        this.cotacaoRepository = cotacaoRepository;
        this.ativoRepository = ativoRepository;
        this.provedorDaSerie = provedorDaSerie;
        this.executor = executor;
        this.serieCache = serieCache;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    public PainelResponse montar() {
        List<CartaoDoPainelResponse> cartoes = new ArrayList<>();
        for (String ticker : definirTickers()) {
            try {
                cartoes.add(montarCartao(ticker));
            } catch (RuntimeException e) {
                // um ativo com problema não pode derrubar o painel inteiro
                log.warn("Painel: {} ficou de fora: {}", ticker, e.getMessage());
            }
        }
        return new PainelResponse(relogio.instant(), AVISO, cartoes);
    }

    List<String> definirTickers() {
        Map<String, Boolean> tickers = new LinkedHashMap<>();
        for (String informado : propriedades.ativosIniciais()) {
            try {
                SimboloCotacao simbolo = SimboloCotacao.de(informado);
                if (simbolo.tipo() != TipoAtivo.MOEDA) {
                    tickers.put(simbolo.valor(), Boolean.TRUE);
                }
            } catch (RuntimeException e) {
                log.warn("Painel: ativo inicial '{}' ignorado: {}", informado, e.getMessage());
            }
        }
        if (tickers.size() < propriedades.maxAtivos()) {
            ativoRepository.findByTipoIn(TIPOS_DA_B3, PageRequest.of(0, propriedades.maxAtivos(), Sort.by("id")))
                    .forEach(ativo -> tickers.putIfAbsent(ativo.getTicker(), Boolean.TRUE));
        }
        return tickers.keySet().stream().limit(propriedades.maxAtivos()).toList();
    }

    private CartaoDoPainelResponse montarCartao(String ticker) {
        CotacaoResponse cotacao = cotacaoService.buscarAtual(ticker);
        SerieObtida historico = obterHistorico(ticker);

        LocalDate diaDaCotacao = cotacao.cotadoEm().atZone(Fuso.SAO_PAULO).toLocalDate();
        List<FechamentoDiario> serie = SerieDoPainel.compor(historico.fechamentos(), diaDaCotacao, cotacao.preco());
        EstatisticasDaSerie estatisticas = EstatisticasDaSerie.calcular(serie);

        return new CartaoDoPainelResponse(
                cotacao.ticker(),
                cotacao.nome(),
                cotacao.tipo(),
                cotacao.preco(),
                cotacao.variacaoPercentual(),
                cotacao.volume(),
                cotacao.cotadoEm(),
                cotacao.desatualizada(),
                historico.origem(),
                new EstatisticasResponse(
                        estatisticas.minima(),
                        estatisticas.maxima(),
                        estatisticas.variacaoSemana(),
                        estatisticas.variacaoPeriodo(),
                        estatisticas.volumeMedio(),
                        estatisticas.pregoes()),
                serie.stream().map(ponto -> new PontoDaSerieResponse(ponto.data(), ponto.fechamento())).toList());
    }

    private SerieObtida obterHistorico(String ticker) {
        int dias = propriedades.diasDaSerie();
        Optional<List<FechamentoDiario>> emCache = serieCache.buscar(ticker, dias);
        if (emCache.isPresent()) {
            return new SerieObtida(emCache.get(), ORIGEM_PROVEDOR);
        }
        try {
            List<FechamentoDiario> fechamentos =
                    executor.executar(provedorDaSerie.nome(), () -> provedorDaSerie.buscarFechamentos(ticker, dias));
            serieCache.guardar(ticker, dias, fechamentos);
            return new SerieObtida(fechamentos, ORIGEM_PROVEDOR);
        } catch (RuntimeException e) {
            log.warn("Painel: sem histórico do provedor para {} ({}); usando as cotações já coletadas", ticker, e.getMessage());
            return new SerieObtida(serieColetada(ticker, dias), ORIGEM_COLETADA);
        }
    }

    // reserva: a última cotação de cada dia entre as que já temos salvas
    private List<FechamentoDiario> serieColetada(String ticker, int dias) {
        LocalDate hoje = LocalDate.now(relogio.withZone(Fuso.SAO_PAULO));
        Instant inicio = hoje.minusDays(dias).atStartOfDay(Fuso.SAO_PAULO).toInstant();
        Instant fim = hoje.plusDays(1).atStartOfDay(Fuso.SAO_PAULO).toInstant();
        PageRequest pagina = PageRequest.of(0, LIMITE_DE_COTACOES_GUARDADAS, Sort.by(Sort.Direction.DESC, "cotadoEm"));

        Map<LocalDate, FechamentoDiario> ultimaDoDia = new LinkedHashMap<>();
        for (Cotacao cotacao : cotacaoRepository.buscarHistorico(ticker, inicio, fim, pagina)) {
            LocalDate dia = cotacao.getCotadoEm().atZone(Fuso.SAO_PAULO).toLocalDate();
            // vem da mais recente para a mais antiga: a primeira de cada dia é a última do dia
            ultimaDoDia.putIfAbsent(dia, new FechamentoDiario(dia, EscalaMonetaria.preco(cotacao.getPreco()), cotacao.getVolume()));
        }
        List<FechamentoDiario> serie = new ArrayList<>(ultimaDoDia.values());
        serie.sort((a, b) -> a.data().compareTo(b.data()));
        return serie;
    }

    private record SerieObtida(List<FechamentoDiario> fechamentos, String origem) {
    }
}
