package com.matheus.fintrack.shared.excecao;

public class LimiteDeAlertasException extends RuntimeException {

    public LimiteDeAlertasException(int limite) {
        super("Você já tem %d alertas ativos, que é o limite. Remova algum para criar outro.".formatted(limite));
    }
}
