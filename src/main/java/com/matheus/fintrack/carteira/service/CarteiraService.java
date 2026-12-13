package com.matheus.fintrack.carteira.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.carteira.dto.PosicaoResponse;
import com.matheus.fintrack.carteira.dto.ResumoResponse;
import com.matheus.fintrack.carteira.dto.ValoresDaCarteira;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.repository.PosicaoCarteiraRepository;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Paginacao;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@Service
public class CarteiraService {

    private static final Logger log = LoggerFactory.getLogger(CarteiraService.class);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final PosicaoCarteiraRepository repository;
    private final CotacaoService cotacaoService;

    public CarteiraService(PosicaoCarteiraRepository repository, CotacaoService cotacaoService) {
        this.repository = repository;
        this.cotacaoService = cotacaoService;
    }

    public PaginaResponse<PosicaoResponse> listar(Long usuarioId, int pagina, int tamanho) {
        Page<PosicaoCarteira> posicoes = repository.findByUsuarioIdAndQuantidadeGreaterThan(
                usuarioId, 0, Paginacao.solicitar(pagina, tamanho, Sort.by("ativo.ticker")));
        return PaginaResponse.de(posicoes.map(this::valorizar));
    }

    public ResumoResponse resumo(Long usuarioId) {
        List<PosicaoCarteira> posicoes = repository.findByUsuarioId(usuarioId);
        List<PosicaoResponse> abertas = posicoes.stream()
                .filter(posicao -> posicao.getQuantidade() > 0)
                .map(this::valorizar)
                .toList();
        List<PosicaoResponse> valorizadas = abertas.stream()
                .filter(posicao -> posicao.precoAtual() != null)
                .toList();

        BigDecimal investido = somar(valorizadas, PosicaoResponse::custoTotal);
        BigDecimal valorAtual = somar(valorizadas, PosicaoResponse::valorAtual);
        BigDecimal lucroNaoRealizado = valorAtual.subtract(investido);
        BigDecimal lucroRealizado = somar(posicoes, PosicaoCarteira::getLucroRealizado);
        ValoresDaCarteira emReais = new ValoresDaCarteira(
                investido,
                valorAtual,
                lucroNaoRealizado,
                percentual(lucroNaoRealizado, investido),
                lucroRealizado,
                lucroNaoRealizado.add(lucroRealizado));

        Optional<CotacaoResponse> dolar = cotacaoDolar();
        boolean desatualizada = valorizadas.stream().anyMatch(PosicaoResponse::cotacaoDesatualizada)
                || dolar.map(CotacaoResponse::desatualizada).orElse(false);
        return new ResumoResponse(
                abertas.size(),
                abertas.size() - valorizadas.size(),
                desatualizada,
                emReais,
                dolar.map(CotacaoResponse::preco).orElse(null),
                dolar.map(cotacao -> emReais.emDolares(cotacao.preco())).orElse(null));
    }

    private PosicaoResponse valorizar(PosicaoCarteira posicao) {
        var ativo = posicao.getAtivo();
        BigDecimal custoTotal = EscalaMonetaria.preco(
                posicao.getPrecoMedio().multiply(BigDecimal.valueOf(posicao.getQuantidade())));
        Optional<CotacaoResponse> cotacao = cotacaoAtual(ativo.getTicker());
        if (cotacao.isEmpty()) {
            return new PosicaoResponse(ativo.getTicker(), ativo.getNome(), ativo.getTipo(), posicao.getQuantidade(),
                    posicao.getPrecoMedio(), custoTotal, null, null, null, null, posicao.getLucroRealizado(), false);
        }
        BigDecimal precoAtual = cotacao.get().preco();
        BigDecimal valorAtual = EscalaMonetaria.preco(
                precoAtual.multiply(BigDecimal.valueOf(posicao.getQuantidade())));
        BigDecimal lucro = valorAtual.subtract(custoTotal);
        return new PosicaoResponse(ativo.getTicker(), ativo.getNome(), ativo.getTipo(), posicao.getQuantidade(),
                posicao.getPrecoMedio(), custoTotal, precoAtual, valorAtual, lucro, percentual(lucro, custoTotal),
                posicao.getLucroRealizado(), cotacao.get().desatualizada());
    }

    private Optional<CotacaoResponse> cotacaoAtual(String ticker) {
        try {
            return Optional.of(cotacaoService.buscarAtual(ticker));
        } catch (ProviderIndisponivelException | AtivoNaoEncontradoException e) {
            log.warn("Sem cotação de {} ao valorizar a carteira: {}", ticker, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<CotacaoResponse> cotacaoDolar() {
        try {
            return Optional.of(cotacaoService.buscarDolar()).filter(cotacao -> cotacao.preco().signum() > 0);
        } catch (ProviderIndisponivelException e) {
            log.warn("Sem cotação do dólar ao montar o resumo da carteira: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static BigDecimal percentual(BigDecimal lucro, BigDecimal base) {
        if (base.signum() == 0) {
            return null;
        }
        return lucro.multiply(CEM).divide(base, EscalaMonetaria.CASAS_PERCENTUAL, EscalaMonetaria.ARREDONDAMENTO);
    }

    private static <T> BigDecimal somar(List<T> itens, Function<T, BigDecimal> valor) {
        return EscalaMonetaria.preco(itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
