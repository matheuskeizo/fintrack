package com.matheus.fintrack.cotacao.service;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.mapper.CotacaoMapper;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@Service
public class CotacaoService {

    private static final Logger log = LoggerFactory.getLogger(CotacaoService.class);

    private final CotacaoColetor coletor;
    private final CotacaoCache cache;
    private final CotacaoRepository cotacaoRepository;
    private final CotacaoMapper mapper;
    private final ApplicationEventPublisher publicador;

    public CotacaoService(
            CotacaoColetor coletor,
            CotacaoCache cache,
            CotacaoRepository cotacaoRepository,
            CotacaoMapper mapper,
            ApplicationEventPublisher publicador) {
        this.coletor = coletor;
        this.cache = cache;
        this.cotacaoRepository = cotacaoRepository;
        this.mapper = mapper;
        this.publicador = publicador;
    }

    public CotacaoResponse buscarAtual(String simboloInformado) {
        SimboloCotacao simbolo = SimboloCotacao.de(simboloInformado);
        return consultar(simbolo.valor(), simbolo.tipo());
    }

    public CotacaoResponse buscarDolar() {
        return consultar(SimboloCotacao.DOLAR.valor(), SimboloCotacao.DOLAR.tipo());
    }

    public CotacaoResponse coletar(String simbolo, TipoAtivo tipo) {
        Cotacao cotacao = coletor.coletar(simbolo, tipo);
        CotacaoResponse resposta = mapper.paraResponse(cotacao);
        cache.guardar(resposta);
        publicador.publishEvent(new CotacaoAtualizadaEvent(resposta));
        return resposta;
    }

    private CotacaoResponse consultar(String simbolo, TipoAtivo tipo) {
        Optional<CotacaoResponse> emCache = cache.buscar(simbolo);
        if (emCache.isPresent()) {
            return emCache.get();
        }
        try {
            return coletar(simbolo, tipo);
        } catch (ProviderIndisponivelException e) {
            return ultimaSalva(simbolo).orElseThrow(() -> e);
        }
    }

    private Optional<CotacaoResponse> ultimaSalva(String simbolo) {
        Optional<CotacaoResponse> ultima = cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc(simbolo)
                .map(mapper::paraResponse)
                .map(CotacaoResponse::comoDesatualizada);
        ultima.ifPresent(cotacao -> log.warn(
                "Provedores indisponíveis para {}; devolvendo a última cotação salva ({})",
                simbolo, cotacao.cotadoEm()));
        return ultima;
    }
}
