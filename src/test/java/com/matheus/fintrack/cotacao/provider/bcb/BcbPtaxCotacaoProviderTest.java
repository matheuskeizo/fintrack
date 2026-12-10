package com.matheus.fintrack.cotacao.provider.bcb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

class BcbPtaxCotacaoProviderTest {

    private static final Instant AGORA = Instant.parse("2026-11-19T18:00:00Z");

    private static final String RESPOSTA_PTAX = """
            {
              "@odata.context": "https://was-p.bcb.gov.br/olinda/servico/PTAX/versao/v1/odata/$metadata#_CotacaoDolarPeriodo",
              "value": [
                {
                  "cotacaoCompra": 5.7276,
                  "cotacaoVenda": 5.7282,
                  "dataHoraCotacao": "2026-11-19 13:08:34.521"
                }
              ]
            }
            """;

    private MockRestServiceServer servidor;
    private BcbPtaxCotacaoProvider provider;

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://olinda.bcb.gov.br");
        servidor = MockRestServiceServer.bindTo(builder).build();
        provider = new BcbPtaxCotacaoProvider(builder.build(), Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveConsultarOsUltimos7DiasEConverterOUltimoBoletimPtax() {
        servidor.expect(consultaPtax())
                .andRespond(withSuccess(RESPOSTA_PTAX, MediaType.APPLICATION_JSON));

        CotacaoExterna cotacao = provider.buscar("USD-BRL");

        assertThat(cotacao.nome()).isEqualTo("Dólar Americano/Real Brasileiro (PTAX)");
        assertThat(cotacao.preco()).isEqualTo(new BigDecimal("5.7276"));
        assertThat(cotacao.variacaoPercentual()).isNull();
        assertThat(cotacao.volume()).isNull();
        assertThat(cotacao.cotadoEm()).isEqualTo(Instant.parse("2026-11-19T16:08:34.521Z"));
        assertThat(cotacao.fonte()).isEqualTo("bcb-ptax");
        servidor.verify();
    }

    @Test
    void deveRecusarSimboloQueNaoSejaODolar() {
        assertThatThrownBy(() -> provider.buscar("EUR-BRL"))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        servidor.verify();
    }

    @Test
    void deveLancarProviderIndisponivelQuandoNaoHaBoletins() {
        servidor.expect(consultaPtax())
                .andRespond(withSuccess("{\"value\": []}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class)
                .isNotInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoBoletimVemIncompleto() {
        String resposta = RESPOSTA_PTAX.replace("\"cotacaoCompra\": 5.7276,", "");
        servidor.expect(consultaPtax())
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveLancarProviderIndisponivelQuandoHorarioTemFormatoInesperado() {
        String resposta = RESPOSTA_PTAX.replace("2026-11-19 13:08:34.521", "19/11/2026 13h");
        servidor.expect(consultaPtax())
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class);
    }

    @Test
    void deveClassificarErro5xxComoFalhaTransitoria() {
        servidor.expect(consultaPtax())
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveClassificarFalhaDeConexaoComoFalhaTransitoria() {
        servidor.expect(consultaPtax())
                .andRespond(withException(new IOException("tempo esgotado")));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void naoDeveClassificarErro4xxComoFalhaTransitoria() {
        servidor.expect(consultaPtax())
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> provider.buscar("USD-BRL"))
                .isInstanceOf(ProviderIndisponivelException.class)
                .isNotInstanceOf(FalhaTransitoriaException.class);
    }

    @Test
    void deveSuportarSomenteMoedas() {
        assertThat(provider.nome()).isEqualTo("bcb-ptax");
        assertThat(provider.suporta(TipoAtivo.MOEDA)).isTrue();
        assertThat(provider.suporta(TipoAtivo.ACAO)).isFalse();
        assertThat(provider.suporta(TipoAtivo.FII)).isFalse();
    }

    private RequestMatcher consultaPtax() {
        return requisicao -> {
            method(HttpMethod.GET).match(requisicao);
            URI uri = requisicao.getURI();
            assertThat(uri.getHost()).isEqualTo("olinda.bcb.gov.br");
            assertThat(uri.getPath()).isEqualTo(
                    "/olinda/servico/PTAX/versao/v1/odata/"
                            + "CotacaoDolarPeriodo(dataInicial=@dataInicial,dataFinalCotacao=@dataFinalCotacao)");
            assertThat(uri.getQuery())
                    .contains("@dataInicial='11/12/2026'")
                    .contains("@dataFinalCotacao='11/19/2026'")
                    .contains("$top=1")
                    .contains("$orderby=dataHoraCotacao desc")
                    .contains("$format=json");
        };
    }
}
