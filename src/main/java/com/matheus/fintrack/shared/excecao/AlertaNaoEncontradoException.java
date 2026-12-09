package com.matheus.fintrack.shared.excecao;

public class AlertaNaoEncontradoException extends RuntimeException {

    public AlertaNaoEncontradoException(Long id) {
        super("Alerta %d não encontrado.".formatted(id));
    }
}
