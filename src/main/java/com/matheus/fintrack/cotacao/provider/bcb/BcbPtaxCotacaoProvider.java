package com.matheus.fintrack.cotacao.provider.bcb;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.cotacao.provider.CotacaoProvider;
import com.matheus.fintrack.cotacao.provider.TradutorDeFalhasHttp;
import com.matheus.fintrack.shared.Fuso;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@Component
@Order(2)
public class BcbPtaxCotacaoProvider implements CotacaoProvider {

    private static final String NOME = "bcb-ptax";
    private static final String PAR_SUPORTADO = "USD-BRL";
    private static final String NOME_DO_ATIVO = "Dólar Americano/Real Brasileiro (PTAX)";
    private static final int DIAS_DE_BUSCA = 7;
    private static final DateTimeFormatter FORMATO_PARAMETRO = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.ROOT);
    private static final DateTimeFormatter FORMATO_HORARIO = new DateTimeFormatterBuilder()
            .append(DateTimeFormatter.ISO_LOCAL_DATE)
            .appendLiteral(' ')
            .append(DateTimeFormatter.ISO_LOCAL_TIME)
            .toFormatter(Locale.ROOT);

    private final RestClient restClient;
    private final Clock relogio;

    public BcbPtaxCotacaoProvider(@Qualifier("bcbRestClient") RestClient restClient, Clock relogio) {
        this.restClient = restClient;
        this.relogio = relogio;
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
        if (!PAR_SUPORTADO.equals(simbolo)) {
            throw new AtivoNaoEncontradoException(simbolo);
        }
        BcbRespostaDto.Boletim boletim = ultimoBoletim(consultar());
        return new CotacaoExterna(
                NOME_DO_ATIVO,
                boletim.cotacaoCompra(),
                null,
                null,
                converterHorario(boletim.dataHoraCotacao()),
                NOME);
    }

    private BcbRespostaDto consultar() {
        try {
            return restClient.get()
                    .uri(montarCaminho())
                    .retrieve()
                    .body(BcbRespostaDto.class);
        } catch (RestClientException e) {
            throw TradutorDeFalhasHttp.traduzir(NOME, e);
        }
    }

    private String montarCaminho() {
        LocalDate fim = LocalDate.now(relogio.withZone(Fuso.SAO_PAULO));
        LocalDate inicio = fim.minusDays(DIAS_DE_BUSCA);
        return "/olinda/servico/PTAX/versao/v1/odata/"
                + "CotacaoDolarPeriodo(dataInicial=@dataInicial,dataFinalCotacao=@dataFinalCotacao)"
                + "?@dataInicial='" + FORMATO_PARAMETRO.format(inicio) + "'"
                + "&@dataFinalCotacao='" + FORMATO_PARAMETRO.format(fim) + "'"
                + "&$top=1&$orderby=dataHoraCotacao desc&$format=json";
    }

    private BcbRespostaDto.Boletim ultimoBoletim(BcbRespostaDto resposta) {
        if (resposta == null || resposta.value() == null || resposta.value().isEmpty()) {
            throw new ProviderIndisponivelException("Resposta do %s sem boletins PTAX".formatted(NOME));
        }
        BcbRespostaDto.Boletim boletim = resposta.value().getFirst();
        if (boletim.cotacaoCompra() == null || boletim.dataHoraCotacao() == null) {
            throw new ProviderIndisponivelException("Resposta do %s incompleta".formatted(NOME));
        }
        return boletim;
    }

    private Instant converterHorario(String horario) {
        try {
            return LocalDateTime.parse(horario, FORMATO_HORARIO).atZone(Fuso.SAO_PAULO).toInstant();
        } catch (DateTimeParseException e) {
            throw new ProviderIndisponivelException("Horário do boletim em formato inesperado no " + NOME, e);
        }
    }
}
