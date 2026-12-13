package com.matheus.fintrack.carteira.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.carteira.model.CalculadoraDePosicao;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.model.RegistroDeTransacao;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.carteira.repository.PosicaoCarteiraRepository;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;

@Service
public class PosicaoService {

    private final TransacaoRepository transacaoRepository;
    private final PosicaoCarteiraRepository posicaoRepository;
    private final Clock relogio;

    public PosicaoService(
            TransacaoRepository transacaoRepository,
            PosicaoCarteiraRepository posicaoRepository,
            Clock relogio) {
        this.transacaoRepository = transacaoRepository;
        this.posicaoRepository = posicaoRepository;
        this.relogio = relogio;
    }

    @Transactional
    public RegistroDeTransacao registrar(
            Long usuarioId,
            Ativo ativo,
            TipoTransacao tipo,
            long quantidade,
            BigDecimal preco,
            BigDecimal taxas,
            LocalDate data) {
        PosicaoCarteira posicao = posicaoRepository.buscarParaAtualizar(usuarioId, ativo.getId())
                .orElseGet(() -> new PosicaoCarteira(usuarioId, ativo));
        Transacao transacao = transacaoRepository.save(
                new Transacao(usuarioId, ativo, tipo, quantidade, preco, taxas, data, relogio.instant()));
        posicao.atualizar(CalculadoraDePosicao.calcular(
                transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(usuarioId, ativo.getId())));
        posicaoRepository.save(posicao);
        return new RegistroDeTransacao(transacao, posicao);
    }
}
