package com.matheus.fintrack.cotacao.service;

import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.ativo.service.AtivoService;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;

@Service
public class ResolvedorDeAtivo {

    private final AtivoRepository ativoRepository;
    private final AtivoService ativoService;
    private final CotacaoService cotacaoService;

    public ResolvedorDeAtivo(
            AtivoRepository ativoRepository, AtivoService ativoService, CotacaoService cotacaoService) {
        this.ativoRepository = ativoRepository;
        this.ativoService = ativoService;
        this.cotacaoService = cotacaoService;
    }

    public Ativo resolver(SimboloCotacao simbolo) {
        return ativoRepository.findByTicker(simbolo.valor()).orElseGet(() -> {
            CotacaoResponse cotacao = cotacaoService.buscarAtual(simbolo.valor());
            return ativoService.obterOuCriar(cotacao.ticker(), cotacao.nome(), cotacao.tipo());
        });
    }
}
