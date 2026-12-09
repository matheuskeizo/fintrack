package com.matheus.fintrack.shared.excecao;

public class HistoricoInsuficienteException extends RuntimeException {

    public HistoricoInsuficienteException(String simbolo) {
        super("Ainda não há cotações suficientes de '%s' para calcular a variação.".formatted(simbolo));
    }
}
