package com.matheus.fintrack.cotacao.provider;

import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

public final class TradutorDeFalhasHttp {

    private TradutorDeFalhasHttp() {
    }

    public static ProviderIndisponivelException traduzir(String provedor, RestClientException erro) {
        String mensagem = "Falha ao consultar a " + provedor;
        if (erro instanceof ResourceAccessException || erro instanceof HttpServerErrorException) {
            return new FalhaTransitoriaException(mensagem, erro);
        }
        return new ProviderIndisponivelException(mensagem, erro);
    }
}
