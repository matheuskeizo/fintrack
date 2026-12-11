package com.matheus.fintrack.cotacao.service;

import java.time.Clock;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.service.AtivoService;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.cotacao.provider.CotacaoProvider;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@Component
public class CotacaoColetor {

    private static final Logger log = LoggerFactory.getLogger(CotacaoColetor.class);

    private final List<CotacaoProvider> provedores;
    private final ExecutorResiliente executor;
    private final AtivoService ativoService;
    private final CotacaoRepository repositorio;
    private final Clock relogio;

    public CotacaoColetor(
            List<CotacaoProvider> provedores,
            ExecutorResiliente executor,
            AtivoService ativoService,
            CotacaoRepository repositorio,
            Clock relogio) {
        this.provedores = provedores;
        this.executor = executor;
        this.ativoService = ativoService;
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    public Cotacao coletar(String simbolo, TipoAtivo tipo) {
        CotacaoExterna externa = consultarProvedores(simbolo, tipo);
        Ativo ativo = ativoService.obterOuCriar(simbolo, externa.nome(), tipo);
        return repositorio.findByAtivoIdAndCotadoEmAndFonte(ativo.getId(), externa.cotadoEm(), externa.fonte())
                .orElseGet(() -> inserir(ativo, externa));
    }

    private Cotacao inserir(Ativo ativo, CotacaoExterna externa) {
        try {
            return repositorio.saveAndFlush(new Cotacao(ativo, externa, relogio.instant()));
        } catch (DataIntegrityViolationException e) {
            return repositorio.findByAtivoIdAndCotadoEmAndFonte(ativo.getId(), externa.cotadoEm(), externa.fonte())
                    .orElseThrow(() -> e);
        }
    }

    private CotacaoExterna consultarProvedores(String simbolo, TipoAtivo tipo) {
        ProviderIndisponivelException ultimaFalha = null;
        for (CotacaoProvider provedor : provedores) {
            if (!provedor.suporta(tipo)) {
                continue;
            }
            try {
                return executor.executar(provedor.nome(), () -> provedor.buscar(simbolo));
            } catch (ProviderIndisponivelException e) {
                log.warn("Provedor {} falhou para {}: {}", provedor.nome(), simbolo, e.getMessage());
                ultimaFalha = e;
            }
        }
        if (ultimaFalha != null) {
            throw ultimaFalha;
        }
        throw new ProviderIndisponivelException("Nenhum provedor disponível para ativos do tipo " + tipo);
    }
}
