package com.matheus.fintrack.shared.excecao;

public class TickerInvalidoException extends RuntimeException {

    public TickerInvalidoException(String ticker) {
        super("Ticker inválido: '%s'. Use o formato da B3, por exemplo PETR4 ou HGLG11.".formatted(ticker));
    }
}
