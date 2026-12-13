package com.matheus.fintrack.carteira.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.TransacaoRequest;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.mapper.CarteiraMapper;
import com.matheus.fintrack.carteira.model.RegistroDeTransacao;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.service.ResolvedorDeAtivo;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Fuso;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

@Service
public class TransacaoService {

    private final ResolvedorDeAtivo resolvedorDeAtivo;
    private final PosicaoService posicaoService;
    private final CarteiraMapper mapper;
    private final Clock relogio;

    public TransacaoService(
            ResolvedorDeAtivo resolvedorDeAtivo,
            PosicaoService posicaoService,
            CarteiraMapper mapper,
            Clock relogio) {
        this.resolvedorDeAtivo = resolvedorDeAtivo;
        this.posicaoService = posicaoService;
        this.mapper = mapper;
        this.relogio = relogio;
    }

    public TransacaoResponse registrar(Long usuarioId, TransacaoRequest request) {
        SimboloCotacao simbolo = SimboloCotacao.de(request.ticker());
        if (simbolo.tipo() == TipoAtivo.MOEDA) {
            throw new ParametroInvalidoException("Transações aceitam apenas ações e FIIs.");
        }
        if (request.data().isAfter(LocalDate.now(relogio.withZone(Fuso.SAO_PAULO)))) {
            throw new ParametroInvalidoException("A data da transação não pode ser futura.");
        }
        Ativo ativo = resolvedorDeAtivo.resolver(simbolo);
        RegistroDeTransacao registro = registrarTentandoDeNovoEmConflito(usuarioId, ativo, request);
        return mapper.paraResponse(registro.transacao(), registro.posicao());
    }

    private RegistroDeTransacao registrarTentandoDeNovoEmConflito(
            Long usuarioId, Ativo ativo, TransacaoRequest request) {
        try {
            return registrarNaPosicao(usuarioId, ativo, request);
        } catch (DataIntegrityViolationException e) {
            // duas primeiras compras simultâneas do mesmo ativo disputam a criação da posição
            return registrarNaPosicao(usuarioId, ativo, request);
        }
    }

    private RegistroDeTransacao registrarNaPosicao(Long usuarioId, Ativo ativo, TransacaoRequest request) {
        return posicaoService.registrar(
                usuarioId,
                ativo,
                request.tipo(),
                request.quantidade(),
                EscalaMonetaria.preco(request.preco()),
                EscalaMonetaria.preco(request.taxas() == null ? BigDecimal.ZERO : request.taxas()),
                request.data());
    }
}
