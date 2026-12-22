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
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TransacaoNaoEncontradaException;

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
        recalcular(posicao);
        posicaoRepository.save(posicao);
        return new RegistroDeTransacao(transacao, posicao);
    }

    @Transactional
    public RegistroDeTransacao corrigir(
            Long usuarioId,
            Long transacaoId,
            String ticker,
            TipoTransacao tipo,
            long quantidade,
            BigDecimal preco,
            BigDecimal taxas,
            LocalDate data) {
        PosicaoCarteira posicao = travarPosicaoDa(transacaoId, usuarioId);
        Transacao transacao = buscarTransacao(transacaoId, usuarioId);
        if (!transacao.getAtivo().getTicker().equals(ticker)) {
            throw new ParametroInvalidoException(
                    "Não dá para trocar o ativo de uma transação. Exclua esta e registre outra.");
        }
        transacao.corrigir(tipo, quantidade, preco, taxas, data);
        recalcular(posicao);
        return new RegistroDeTransacao(transacao, posicao);
    }

    @Transactional
    public void excluir(Long usuarioId, Long transacaoId) {
        PosicaoCarteira posicao = travarPosicaoDa(transacaoId, usuarioId);
        transacaoRepository.delete(buscarTransacao(transacaoId, usuarioId));
        recalcular(posicao);
    }

    private PosicaoCarteira travarPosicaoDa(Long transacaoId, Long usuarioId) {
        return posicaoRepository.buscarDaTransacaoParaAtualizar(usuarioId, transacaoId)
                .orElseThrow(() -> new TransacaoNaoEncontradaException(transacaoId));
    }

    // só depois da trava: outra requisição pode ter excluído a transação enquanto esta esperava
    private Transacao buscarTransacao(Long transacaoId, Long usuarioId) {
        return transacaoRepository.findByIdAndUsuarioId(transacaoId, usuarioId)
                .orElseThrow(() -> new TransacaoNaoEncontradaException(transacaoId));
    }

    private void recalcular(PosicaoCarteira posicao) {
        posicao.atualizar(CalculadoraDePosicao.calcular(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(
                posicao.getUsuarioId(), posicao.getAtivo().getId())));
    }
}
