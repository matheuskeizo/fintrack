package com.matheus.fintrack.cotacao.provider.awesomeapi;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.cotacao.provider.CotacaoProvider;
import com.matheus.fintrack.cotacao.provider.TradutorDeFalhasHttp;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@Component
@Order(1)
public class AwesomeApiCotacaoProvider implements CotacaoProvider {

    private static final String NOME = "awesomeapi";
    private static final ParameterizedTypeReference<Map<String, AwesomeApiMoedaDto>> TIPO_RESPOSTA =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public AwesomeApiCotacaoProvider(@Qualifier("awesomeApiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public boolean suporta(TipoAtivo tipo) {
        return tipo == TipoAtivo.MOEDA;
    }

    @Override
    public CotacaoExterna buscar(String simbolo) {
        Map<String, AwesomeApiMoedaDto> resposta = consultar(simbolo);
        AwesomeApiMoedaDto moeda = resposta == null ? null : resposta.get(chaveDe(simbolo));
        if (moeda == null) {
            throw new AtivoNaoEncontradoException(simbolo);
        }
        return converter(moeda, simbolo);
    }

    private Map<String, AwesomeApiMoedaDto> consultar(String simbolo) {
        try {
            return restClient.get()
                    .uri("/json/last/{par}", simbolo)
                    .retrieve()
                    .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (requisicao, resposta) -> {
                        throw new AtivoNaoEncontradoException(simbolo);
                    })
                    .body(TIPO_RESPOSTA);
        } catch (RestClientException e) {
            throw TradutorDeFalhasHttp.traduzir(NOME, e);
        }
    }

    private CotacaoExterna converter(AwesomeApiMoedaDto moeda, String simbolo) {
        if (moeda.bid() == null || moeda.timestamp() == null) {
            throw new ProviderIndisponivelException("Resposta da %s incompleta para %s".formatted(NOME, simbolo));
        }
        try {
            return new CotacaoExterna(
                    moeda.name() == null ? simbolo : moeda.name(),
                    new BigDecimal(moeda.bid()),
                    moeda.pctChange() == null ? null : new BigDecimal(moeda.pctChange()),
                    null,
                    Instant.ofEpochSecond(Long.parseLong(moeda.timestamp())),
                    NOME);
        } catch (NumberFormatException e) {
            throw new ProviderIndisponivelException("Valores em formato inesperado na " + NOME, e);
        }
    }

    private String chaveDe(String simbolo) {
        return simbolo.replace("-", "");
    }
}
