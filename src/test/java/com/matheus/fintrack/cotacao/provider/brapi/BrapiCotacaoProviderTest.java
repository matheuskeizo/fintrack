package com.matheus.fintrack.cotacao.provider.brapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

class BrapiCotacaoProviderTest {

    private static final String URL_PETR4 = "https://brapi.dev/api/v2/stocks/quote?symbols=PETR4";

    private static final String RESPOSTA_PETR4 = """
            {
              "results": [
                {
                  "requestedSymbol": "PETR4",
                  "symbol": "PETR4",
                  "changed": false,
                  "data": {
                    "shortName": "PETROBRAS PN",
                    "longName": "Petroleo Brasileiro S.A. - Petrobras",
                    "currency": "BRL",
                    "regularMarketPrice": 38.52,
                    "regularMarketChangePercent": 1.2345,
                    "regularMarketVolume": 25000000,
                    "regularMarketTime": "2026-11-19T17:55:00.000Z",
                    "campoNovoQueNaoConhecemos": "deve ser ignorado"
                  }
                }
              ],
              "requestedAt": "2026-11-19T18:00:00.000Z",
              "took": 12
            }
            """;

    private MockRestServiceServer servidor;
    private BrapiCotacaoProvider provider;

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://brapi.dev")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer token-de-teste");
        servidor = MockRestServiceServer.bindTo(builder).build();
        provider = new BrapiCotacaoProvider(builder.build());
    }

    @Test
    void deveConverterRespostaEEnviarTokenNoHeader() {
        servidor.expect(requestTo(URL_PETR4))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-de-teste"))
                .andRespond(withSuccess(RESPOSTA_PETR4, MediaType.APPLICATION_JSON));

        CotacaoExterna cotacao = provider.buscar("PETR4");

        assertThat(cotacao.nome()).isEqualTo("Petroleo Brasileiro S.A. - Petrobras");
        assertThat(cotacao.preco()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(cotacao.variacaoPercentual()).isEqualTo(new BigDecimal("1.2345"));
        assertThat(cotacao.volume()).isEqualTo(25_000_000L);
        assertThat(cotacao.cotadoEm()).isEqualTo(Instant.parse("2026-11-19T17:55:00Z"));
        assertThat(cotacao.fonte()).isEqualTo("brapi");
        servidor.verify();
    }

    @Test
    void deveUsarNomeCurtoQuandoNomeLongoNaoVem() {
        String resposta = RESPOSTA_PETR4.replace("\"longName\": \"Petroleo Brasileiro S.A. - Petrobras\",", "");
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThat(provider.buscar("PETR4").nome()).isEqualTo("PETROBRAS PN");
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoApiRetorna404() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":true,\"message\":\"nao encontrado\",\"code\":\"NOT_FOUND\"}"));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarAtivoNaoEncontradoQuandoListaDeResultadosVemVazia() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withSuccess("{\"results\": []}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(AtivoNaoEncontradoException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoApiFalha() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveClassificarErro5xxComoFalhaTransitoria() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveClassificarFalhaDeConexaoComoFalhaTransitoria() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withException(new IOException("tempo esgotado")));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void naoDeveClassificarTokenInvalidoComoFalhaTransitoria() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class)
                .isNotInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoLimiteDeRequisicoesEExcedido() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoTokenEInvalido() {
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoRespostaNaoTemPreco() {
        String resposta = RESPOSTA_PETR4.replace("\"regularMarketPrice\": 38.52,", "");
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoHorarioTemFormatoInesperado() {
        String resposta = RESPOSTA_PETR4.replace("2026-11-19T17:55:00.000Z", "ontem as cinco");
        servidor.expect(requestTo(URL_PETR4))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("PETR4"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveSuportarAcoesEFiisMasNaoMoedas() {
        assertThat(provider.suporta(TipoAtivo.ACAO)).isTrue();
        assertThat(provider.suporta(TipoAtivo.FII)).isTrue();
        assertThat(provider.suporta(TipoAtivo.MOEDA)).isFalse();
    }
}
