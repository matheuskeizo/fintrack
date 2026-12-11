package com.matheus.fintrack.cotacao.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.dto.VariacaoResponse;
import com.matheus.fintrack.cotacao.mapper.CotacaoMapper;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.model.Periodo;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Fuso;
import com.matheus.fintrack.shared.Paginacao;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.HistoricoInsuficienteException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

@Service
public class HistoricoService {

    private static final int DIAS_MAXIMOS_DO_INTERVALO = 366;
    private static final int DIAS_DO_INTERVALO_PADRAO = 30;
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final CotacaoRepository cotacaoRepository;
    private final AtivoRepository ativoRepository;
    private final CotacaoMapper mapper;
    private final Clock relogio;

    public HistoricoService(
            CotacaoRepository cotacaoRepository,
            AtivoRepository ativoRepository,
            CotacaoMapper mapper,
            Clock relogio) {
        this.cotacaoRepository = cotacaoRepository;
        this.ativoRepository = ativoRepository;
        this.mapper = mapper;
        this.relogio = relogio;
    }

    public PaginaResponse<CotacaoResponse> historico(
            String simboloInformado, LocalDate de, LocalDate ate, int pagina, int tamanho) {
        String simbolo = SimboloCotacao.de(simboloInformado).valor();
        LocalDate fim = ate != null ? ate : LocalDate.now(relogio.withZone(Fuso.SAO_PAULO));
        LocalDate inicio = de != null ? de : fim.minusDays(DIAS_DO_INTERVALO_PADRAO);
        validar(inicio, fim, pagina, tamanho);
        exigirAtivoConhecido(simbolo);

        Instant inicioDoIntervalo = inicio.atStartOfDay(Fuso.SAO_PAULO).toInstant();
        Instant fimDoIntervalo = fim.plusDays(1).atStartOfDay(Fuso.SAO_PAULO).toInstant();
        PageRequest paginacao = PageRequest.of(pagina, tamanho, Sort.by(Sort.Direction.DESC, "cotadoEm"));
        Page<Cotacao> resultado = cotacaoRepository.buscarHistorico(
                simbolo, inicioDoIntervalo, fimDoIntervalo, paginacao);
        return PaginaResponse.de(resultado.map(mapper::paraResponse));
    }

    public VariacaoResponse variacao(String simboloInformado, String periodoInformado) {
        Periodo periodo = Periodo.de(periodoInformado);
        String simbolo = SimboloCotacao.de(simboloInformado).valor();
        Cotacao atual = cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc(simbolo)
                .orElseThrow(() -> new AtivoNaoEncontradoException(simbolo));

        Instant alvo = atual.getCotadoEm().atZone(Fuso.SAO_PAULO).minus(periodo.duracao()).toInstant();
        Optional<Cotacao> naDataAlvo =
                cotacaoRepository.findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(simbolo, alvo);
        boolean periodoCompleto = naDataAlvo.isPresent();
        Cotacao inicial = naDataAlvo
                .or(() -> cotacaoRepository
                        .findFirstByAtivoTickerAndCotadoEmGreaterThanEqualOrderByCotadoEmAsc(simbolo, alvo))
                .orElseThrow(() -> new HistoricoInsuficienteException(simbolo));

        if (inicial.getCotadoEm().equals(atual.getCotadoEm())) {
            throw new HistoricoInsuficienteException(simbolo);
        }
        return calcular(simbolo, periodo, inicial, atual, periodoCompleto);
    }

    private VariacaoResponse calcular(
            String simbolo, Periodo periodo, Cotacao inicial, Cotacao atual, boolean periodoCompleto) {
        BigDecimal precoInicial = inicial.getPreco();
        if (precoInicial.signum() == 0) {
            throw new HistoricoInsuficienteException(simbolo);
        }
        BigDecimal precoFinal = atual.getPreco();
        BigDecimal diferenca = precoFinal.subtract(precoInicial);
        BigDecimal percentual = diferenca.multiply(CEM)
                .divide(precoInicial, EscalaMonetaria.CASAS_PERCENTUAL, EscalaMonetaria.ARREDONDAMENTO);
        return new VariacaoResponse(
                simbolo,
                periodo.texto(),
                precoInicial,
                precoFinal,
                EscalaMonetaria.preco(diferenca),
                percentual,
                inicial.getCotadoEm(),
                atual.getCotadoEm(),
                periodoCompleto);
    }

    private void validar(LocalDate inicio, LocalDate fim, int pagina, int tamanho) {
        Paginacao.validar(pagina, tamanho);
        if (inicio.isAfter(fim)) {
            throw new ParametroInvalidoException("O parâmetro 'de' não pode ser posterior a 'ate'.");
        }
        if (ChronoUnit.DAYS.between(inicio, fim) > DIAS_MAXIMOS_DO_INTERVALO) {
            throw new ParametroInvalidoException(
                    "O intervalo entre 'de' e 'ate' pode ter no máximo %d dias.".formatted(DIAS_MAXIMOS_DO_INTERVALO));
        }
    }

    private void exigirAtivoConhecido(String simbolo) {
        if (!ativoRepository.existsByTicker(simbolo)) {
            throw new AtivoNaoEncontradoException(simbolo);
        }
    }
}
