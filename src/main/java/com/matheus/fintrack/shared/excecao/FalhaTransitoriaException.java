package com.matheus.fintrack.shared.excecao;

public class FalhaTransitoriaException extends ProviderIndisponivelException {

    public FalhaTransitoriaException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
