package com.matheus.fintrack.cotacao.provider.brapi;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import org.springframework.beans.factory.annotation.Qualifier;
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
public class BrapiCotacaoProvider implements CotacaoProvider {

    private static final String NOME = "brapi";

    private final RestClient restClient;

    public BrapiCotacaoProvider(@Qualifier("brapiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public boolean suporta(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO || tipo == TipoAtivo.FII;
    }

    @Override
    public CotacaoExterna buscar(String simbolo) {
        BrapiRespostaDto.Dados dados = extrairDados(consultar(simbolo), simbolo);
        return new CotacaoExterna(
                nomeDe(dados, simbolo),
                dados.regularMarketPrice(),
                dados.regularMarketChangePercent(),
                dados.regularMarketVolume(),
                converterHorario(dados.regularMarketTime()),
                NOME);
    }

    private BrapiRespostaDto consultar(String simbolo) {
        try {
            return restClient.get()
                    .uri("/api/v2/stocks/quote?symbols={simbolo}", simbolo)
                    .retrieve()
                    .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (requisicao, resposta) -> {
                        throw new AtivoNaoEncontradoException(simbolo);
                    })
                    .body(BrapiRespostaDto.class);
        } catch (RestClientException e) {
            throw TradutorDeFalhasHttp.traduzir(NOME, e);
        }
    }

    private BrapiRespostaDto.Dados extrairDados(BrapiRespostaDto resposta, String simbolo) {
        if (resposta == null || resposta.results() == null || resposta.results().isEmpty()) {
            throw new AtivoNaoEncontradoException(simbolo);
        }
        BrapiRespostaDto.Dados dados = resposta.results().getFirst().data();
        if (dados == null || dados.regularMarketPrice() == null) {
            throw new ProviderIndisponivelException("Resposta da %s sem preço para %s".formatted(NOME, simbolo));
        }
        return dados;
    }

    private String nomeDe(BrapiRespostaDto.Dados dados, String simbolo) {
        if (temTexto(dados.longName())) {
            return dados.longName();
        }
        if (temTexto(dados.shortName())) {
            return dados.shortName();
        }
        return simbolo;
    }

    private Instant converterHorario(String horario) {
        if (horario == null) {
            throw new ProviderIndisponivelException("Resposta da %s sem horário da cotação".formatted(NOME));
        }
        try {
            return OffsetDateTime.parse(horario).toInstant();
        } catch (DateTimeParseException e) {
            throw new ProviderIndisponivelException("Horário da cotação em formato inesperado na " + NOME, e);
        }
    }

    private boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
