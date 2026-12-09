package com.matheus.fintrack.shared.excecao;

public class AtivoNaoEncontradoException extends RuntimeException {

    public AtivoNaoEncontradoException(String simbolo) {
        super("Nenhuma cotação encontrada para '%s'.".formatted(simbolo));
    }
}
