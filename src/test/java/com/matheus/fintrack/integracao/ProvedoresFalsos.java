package com.matheus.fintrack.integracao;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.stream.Collectors;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;

/** Um WireMock só imitando brapi, AwesomeAPI e BCB (caminhos diferentes, não colidem). Os testes nunca acessam a internet. */
final class ProvedoresFalsos {

    static final String TOKEN_DA_BRAPI = "token-de-teste";

    private static final String CAMINHO_BRAPI = "/api/v2/stocks/quote";
    private static final String CAMINHO_BRAPI_HISTORICO = "/api/v2/stocks/historical";
    private static final String CAMINHO_AWESOME_API = "/json/last/USD-BRL";
    private static final String CAMINHO_BCB = "/olinda/servico/PTAX/.*";
    private static final DateTimeFormatter FORMATO_DO_BCB = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final WireMockServer servidor = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    void iniciar() {
        servidor.start();
    }

    String urlBase() {
        return "http://localhost:" + servidor.port();
    }

    void limpar() {
        servidor.resetAll();
    }

    // no WireMock o stub mais novo tem prioridade, então um stub novo "vence" o anterior
    void brapiRetorna(String ticker, String preco, Instant cotadoEm) {
        String corpo = """
                {"results":[{"data":{
                  "symbol":"%s",
                  "shortName":"%s SHORT",
                  "longName":"%s LONG",
                  "regularMarketPrice":%s,
                  "regularMarketChangePercent":1.25,
                  "regularMarketVolume":1234567,
                  "regularMarketTime":"%s"}}]}
                """.formatted(ticker, ticker, ticker, preco, cotadoEm.truncatedTo(ChronoUnit.SECONDS));
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_BRAPI))
                .withQueryParam("symbols", equalTo(ticker))
                .withHeader("Authorization", equalTo("Bearer " + TOKEN_DA_BRAPI))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(corpo)));
    }

    void brapiNaoConhece(String ticker) {
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_BRAPI))
                .withQueryParam("symbols", equalTo(ticker))
                .willReturn(aResponse().withStatus(404)));
    }

    void brapiFalha() {
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_BRAPI))
                .willReturn(aResponse().withStatus(503)));
    }

    int chamadasAoBrapi() {
        return servidor.findAll(getRequestedFor(urlPathEqualTo(CAMINHO_BRAPI))).size();
    }

    record Barra(LocalDate data, String fechamento, long volume) {
    }

    static Barra barra(LocalDate data, String fechamento, long volume) {
        return new Barra(data, fechamento, volume);
    }

    // a data vai como segundos Unix (15:00 UTC, mesmo dia em Brasília e em UTC), com campos que o projeto ignora
    void brapiHistoricoRetorna(String ticker, Barra... barras) {
        String pontos = Arrays.stream(barras)
                .map(barra -> """
                        {"date":%d,"open":%s,"high":%s,"low":%s,"close":%s,"volume":%d,"adjustedClose":%s}"""
                        .formatted(barra.data().atTime(15, 0).toEpochSecond(ZoneOffset.UTC),
                                barra.fechamento(), barra.fechamento(), barra.fechamento(), barra.fechamento(),
                                barra.volume(), barra.fechamento()))
                .collect(Collectors.joining(","));
        String corpo = """
                {"results":[{"data":{"symbol":"%s","historicalDataPrice":[%s]}}]}
                """.formatted(ticker, pontos);
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_BRAPI_HISTORICO))
                .withQueryParam("symbols", equalTo(ticker))
                .withHeader("Authorization", equalTo("Bearer " + TOKEN_DA_BRAPI))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(corpo)));
    }

    void brapiHistoricoFalha() {
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_BRAPI_HISTORICO))
                .willReturn(aResponse().withStatus(503)));
    }

    int chamadasAoHistoricoDaBrapi() {
        return servidor.findAll(getRequestedFor(urlPathEqualTo(CAMINHO_BRAPI_HISTORICO))).size();
    }

    void awesomeApiRetornaDolar(String bid, Instant cotadoEm) {
        String corpo = """
                {"USDBRL":{
                  "code":"USD","codein":"BRL","name":"Dolar Americano/Real Brasileiro",
                  "pctChange":"0.15","bid":"%s","ask":"%s","timestamp":"%d"}}
                """.formatted(bid, bid, cotadoEm.getEpochSecond());
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_AWESOME_API))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(corpo)));
    }

    void awesomeApiFalha() {
        servidor.stubFor(get(urlPathEqualTo(CAMINHO_AWESOME_API))
                .willReturn(aResponse().withStatus(503)));
    }

    int chamadasAAwesomeApi() {
        return servidor.findAll(getRequestedFor(urlPathEqualTo(CAMINHO_AWESOME_API))).size();
    }

    void bcbRetorna(String compra, LocalDateTime cotadoEmHorarioDeSaoPaulo) {
        String corpo = """
                {"@odata.context":"teste","value":[{
                  "cotacaoCompra":%s,"cotacaoVenda":%s,"dataHoraCotacao":"%s"}]}
                """.formatted(compra, compra, FORMATO_DO_BCB.format(cotadoEmHorarioDeSaoPaulo));
        servidor.stubFor(get(urlPathMatching(CAMINHO_BCB))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(corpo)));
    }

    void bcbFalha() {
        servidor.stubFor(get(urlPathMatching(CAMINHO_BCB))
                .willReturn(aResponse().withStatus(503)));
    }
}
