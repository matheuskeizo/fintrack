package com.matheus.fintrack.cotacao.provider.brapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

class BrapiSerieHistoricaProviderTest {

    private static final String URL_1_MES =
            "https://brapi.dev/api/v2/stocks/historical?symbols=PETR4&range=1mo&interval=1d&sortOrder=asc";

    private MockRestServiceServer servidor;
    private BrapiSerieHistoricaProvider provider;

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://brapi.dev")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer token-de-teste");
        servidor = MockRestServiceServer.bindTo(builder).build();
        provider = new BrapiSerieHistoricaProvider(builder.build());
    }

    private static long segundos(String instante) {
        return Instant.parse(instante).getEpochSecond();
    }

    private static String resposta(String... pontos) {
        return """
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","data":{
                  "usedInterval":"1d","usedRange":"1mo",
                  "historicalDataPrice":[%s]}}],"requestedAt":"2026-11-27T20:00:00Z","took":9}
                """.formatted(String.join(",", pontos));
    }

    private static String ponto(Object data, String fechamento, String volume) {
        String dataJson = data instanceof String ? "\"" + data + "\"" : String.valueOf(data);
        return """
                {"date":%s,"open":1.0,"high":2.0,"low":0.5,"close":%s,"adjustedClose":%s,"volume":%s,"campoNovo":"ignorado"}
                """.formatted(dataJson, fechamento, fechamento, volume);
    }

    @Test
    void deveConverterOsFechamentosEEnviarOTokenNoCabecalho() {
        servidor.expect(requestTo(URL_1_MES))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-de-teste"))
                .andRespond(withSuccess(resposta(
                        ponto(segundos("2026-11-24T13:00:00Z"), "38.5", "1000"),
                        ponto(segundos("2026-11-25T13:00:00Z"), "39.25", "2000")), MediaType.APPLICATION_JSON));

        List<FechamentoDiario> serie = provider.buscarFechamentos("PETR4", 30);

        assertThat(serie).containsExactly(
                new FechamentoDiario(LocalDate.parse("2026-11-24"), new BigDecimal("38.5000"), 1000L),
                new FechamentoDiario(LocalDate.parse("2026-11-25"), new BigDecimal("39.2500"), 2000L));
        servidor.verify();
    }

    @Test
    void deveEntenderDataEmSegundosMilissegundosTextoNumericoEIso() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess(resposta(
                        ponto(segundos("2026-11-20T03:00:00Z"), "10", "1"),
                        ponto(Instant.parse("2026-11-21T13:00:00Z").toEpochMilli(), "11", "1"),
                        ponto(String.valueOf(segundos("2026-11-22T13:00:00Z")), "12", "1"),
                        ponto("2026-11-23", "13", "1"),
                        ponto("2026-11-24T10:00:00-03:00", "14", "1"),
                        ponto("2026-11-25T13:00:00.000Z", "15", "1")), MediaType.APPLICATION_JSON));

        List<FechamentoDiario> serie = provider.buscarFechamentos("PETR4", 30);

        assertThat(serie).extracting(FechamentoDiario::data).containsExactly(
                LocalDate.parse("2026-11-20"), LocalDate.parse("2026-11-21"), LocalDate.parse("2026-11-22"),
                LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-24"), LocalDate.parse("2026-11-25"));
    }

    @Test
    void deveDescartarPontosSemFechamentoOuComDataIlegivelEResolverDatasRepetidas() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess(resposta(
                        ponto("2026-11-23", "null", "100"),
                        ponto("2026-11-24", "0", "100"),
                        ponto("nao-e-uma-data", "20", "100"),
                        ponto("2026-11-25", "30", "100"),
                        ponto("2026-11-25", "31", "null"),
                        ponto("2026-11-26", "32", "100")), MediaType.APPLICATION_JSON));

        List<FechamentoDiario> serie = provider.buscarFechamentos("PETR4", 30);

        assertThat(serie).containsExactly(
                new FechamentoDiario(LocalDate.parse("2026-11-25"), new BigDecimal("31.0000"), null),
                new FechamentoDiario(LocalDate.parse("2026-11-26"), new BigDecimal("32.0000"), 100L));
    }

    @Test
    void deveEntregarEmOrdemCronologicaMesmoSeOProvedorMandarDesordenado() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess(resposta(
                        ponto("2026-11-26", "3", "1"),
                        ponto("2026-11-24", "1", "1"),
                        ponto("2026-11-25", "2", "1")), MediaType.APPLICATION_JSON));

        assertThat(provider.buscarFechamentos("PETR4", 30)).extracting(FechamentoDiario::fechamento)
                .containsExactly(new BigDecimal("1.0000"), new BigDecimal("2.0000"), new BigDecimal("3.0000"));
    }

    @Test
    void deveCortarOQueFicaForaDoPeriodoPedido() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess(resposta(
                        ponto("2026-10-20", "10", "1"),
                        ponto("2026-10-25", "11", "1"),
                        ponto("2026-10-26", "12", "1"),
                        ponto("2026-11-24", "13", "1")), MediaType.APPLICATION_JSON));

        // último dia = 24/11; 30 dias para trás = 25/10, que fica de fora (só entra o que é depois dele)
        assertThat(provider.buscarFechamentos("PETR4", 30)).extracting(FechamentoDiario::data)
                .containsExactly(LocalDate.parse("2026-10-26"), LocalDate.parse("2026-11-24"));
    }

    @Test
    void deveEscolherOMenorIntervaloDaBrapiQueCobreOPeriodo() {
        assertThat(BrapiSerieHistoricaProvider.faixaPara(1)).isEqualTo("7d");
        assertThat(BrapiSerieHistoricaProvider.faixaPara(7)).isEqualTo("7d");
        assertThat(BrapiSerieHistoricaProvider.faixaPara(8)).isEqualTo("1mo");
        assertThat(BrapiSerieHistoricaProvider.faixaPara(31)).isEqualTo("1mo");
        assertThat(BrapiSerieHistoricaProvider.faixaPara(32)).isEqualTo("3mo");
        assertThat(BrapiSerieHistoricaProvider.faixaPara(93)).isEqualTo("3mo");
    }

    @Test
    void devePedirTresMesesQuandoOPeriodoPassaDeUmMes() {
        servidor.expect(requestTo(
                        "https://brapi.dev/api/v2/stocks/historical?symbols=PETR4&range=3mo&interval=1d&sortOrder=asc"))
                .andRespond(withSuccess(resposta(ponto("2026-11-24", "13", "1")), MediaType.APPLICATION_JSON));

        assertThat(provider.buscarFechamentos("PETR4", 60)).hasSize(1);
        servidor.verify();
    }

    @Test
    void deveRecusarPeriodoForaDoQueOPlanoGratuitoEntrega() {
        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 94)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoApiRetorna404() {
        servidor.expect(requestTo(URL_1_MES)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoAListaDeResultadosVemVazia() {
        servidor.expect(requestTo(URL_1_MES)).andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoNaoHaFechamentoValido() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess(resposta(ponto("2026-11-24", "null", "1")), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoARespostaNaoTemHistorico() {
        servidor.expect(requestTo(URL_1_MES))
                .andRespond(withSuccess("{\"results\":[{\"data\":{}}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void naoDeveTratarPlanoSemAcessoComoFalhaTransitoria() {
        servidor.expect(requestTo(URL_1_MES)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(ProviderIndisponivelException.class)
                .isNotInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveClassificarErro5xxComoFalhaTransitoria() {
        servidor.expect(requestTo(URL_1_MES)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> provider.buscarFechamentos("PETR4", 30))
                .isInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveUsarUmNomeProprioParaOsDisjuntoresDaSerieEDaCotacaoNaoSeAfetarem() {
        assertThat(provider.nome()).isEqualTo("brapi-historico");
    }
}
