package com.matheus.fintrack.shared.excecao;

public class TransacaoNaoEncontradaException extends RuntimeException {

    public TransacaoNaoEncontradaException(Long id) {
        super("Transação %d não encontrada.".formatted(id));
    }
}
