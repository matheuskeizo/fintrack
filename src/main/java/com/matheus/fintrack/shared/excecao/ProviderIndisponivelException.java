package com.matheus.fintrack.shared.excecao;

public class ProviderIndisponivelException extends RuntimeException {

    public ProviderIndisponivelException(String mensagem) {
        super(mensagem);
    }

    public ProviderIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
