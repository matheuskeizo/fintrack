package com.matheus.fintrack.shared.excecao;

public class LimiteDeRequisicoesException extends RuntimeException {

    public LimiteDeRequisicoesException(long segundosDeEspera) {
        super("Muitas requisições seguidas. Tente de novo em %d segundo(s).".formatted(segundosDeEspera));
    }
}
