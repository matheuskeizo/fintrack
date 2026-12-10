package com.matheus.fintrack.cotacao.provider.awesomeapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

class AwesomeApiCotacaoProviderTest {

    private static final String URL_DOLAR = "https://economia.awesomeapi.com.br/json/last/USD-BRL";

    private static final String RESPOSTA_DOLAR = """
            {
              "USDBRL": {
                "code": "USD",
                "codein": "BRL",
                "name": "Dólar Americano/Real Brasileiro",
                "high": "5.734",
                "low": "5.7279",
                "varBid": "-0.0054",
                "pctChange": "-0.09",
                "bid": "5.7276",
                "ask": "5.7282",
                "timestamp": "1618315045",
                "create_date": "2021-04-13 08:57:27"
              }
            }
            """;

    private MockRestServiceServer servidor;
    private AwesomeApiCotacaoProvider provider;

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://economia.awesomeapi.com.br");
        servidor = MockRestServiceServer.bindTo(builder).build();
        provider = new AwesomeApiCotacaoProvider(builder.build());
    }

    @Test
    void deveConverterRespostaDoDolar() {
        servidor.expect(requestTo(URL_DOLAR))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(RESPOSTA_DOLAR, MediaType.APPLICATION_JSON));

        CotacaoExterna cotacao = provider.buscar("USD-BRL");

        assertThat(cotacao.nome()).isEqualTo("Dólar Americano/Real Brasileiro");
        assertThat(cotacao.preco()).isEqualTo(new BigDecimal("5.7276"));
        assertThat(cotacao.variacaoPercentual()).isEqualTo(new BigDecimal("-0.0900"));
        assertThat(cotacao.volume()).isNull();
        assertThat(cotacao.cotadoEm()).isEqualTo(Instant.ofEpochSecond(1618315045L));
        assertThat(cotacao.fonte()).isEqualTo("awesomeapi");
        servidor.verify();
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoParNaoExiste() {
        servidor.expect(requestTo(URL_DOLAR))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"CoinNotExists\"}"));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoRespostaNaoTemOParPedido() {
        servidor.expect(requestTo(URL_DOLAR))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoApiFalha() {
        servidor.expect(requestTo(URL_DOLAR))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoPrecoNaoENumerico() {
        String resposta = RESPOSTA_DOLAR.replace("\"bid\": \"5.7276\"", "\"bid\": \"abc\"");
        servidor.expect(requestTo(URL_DOLAR))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoRespostaVemIncompleta() {
        String resposta = RESPOSTA_DOLAR.replace("\"timestamp\": \"1618315045\",", "");
        servidor.expect(requestTo(URL_DOLAR))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveSuportarSomenteMoedas() {
        assertThat(provider.suporta(TipoAtivo.MOEDA)).isTrue();
        assertThat(provider.suporta(TipoAtivo.ACAO)).isFalse();
        assertThat(provider.suporta(TipoAtivo.FII)).isFalse();
    }
}
