package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.matheus.fintrack.alerta.service.AvaliadorDeAlertas;

class AlertaApiIT extends IntegracaoBase {

    @Autowired
    private AvaliadorDeAlertas avaliador;

    @Test
    void deveDispararOAlertaEnviarEmailERegistrarOPrecoNoDisparo() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String email = emailUnico();
        String token = cadastrarEEntrar(email);

        criar(token, "PETR4", "ACIMA", "38.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.condicao").value("ACIMA"))
                .andExpect(jsonPath("$.ativa").value(true));

        assertThat(avaliador.avaliar()).isEqualTo(1);

        mvc.perform(get("/alertas").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].ativa").value(false))
                .andExpect(jsonPath("$.conteudo[0].precoNoDisparo").value(40.0))
                .andExpect(jsonPath("$.conteudo[0].disparadoEm").exists());

        String mensagens = mensagensDoMailpit();
        assertThat(mensagens)
                .contains(email)
                .contains("FinTrack: PETR4 atingiu ou passou de R$ 38,00");
    }

    @Test
    void naoDeveDispararDeNovoNemReenviarOEmailDeUmAlertaJaDisparado() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String email = emailUnico();
        String token = cadastrarEEntrar(email);
        criar(token, "PETR4", "ACIMA", "38.00").andExpect(status().isCreated());

        assertThat(avaliador.avaliar()).isEqualTo(1);
        assertThat(avaliador.avaliar()).isZero();

        assertThat(ocorrencias(mensagensDoMailpit(), email)).isEqualTo(1);
    }

    @Test
    void deveManterOAlertaAtivoEnquantoACondicaoNaoForSatisfeita() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String email = emailUnico();
        String token = cadastrarEEntrar(email);
        criar(token, "PETR4", "ACIMA", "50.00").andExpect(status().isCreated());

        assertThat(avaliador.avaliar()).isZero();

        mvc.perform(get("/alertas").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.conteudo[0].ativa").value(true))
                .andExpect(jsonPath("$.conteudo[0].disparadoEm").doesNotExist());
        assertThat(mensagensDoMailpit()).doesNotContain(email);
    }

    @Test
    void deveDispararAlertaDeQuedaQuandoOPrecoFicaAbaixoDoAlvo() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String email = emailUnico();
        String token = cadastrarEEntrar(email);
        criar(token, "PETR4", "ABAIXO", "45.00").andExpect(status().isCreated());

        assertThat(avaliador.avaliar()).isEqualTo(1);

        assertThat(mensagensDoMailpit())
                .contains(email)
                .contains("FinTrack: PETR4 atingiu ou ficou abaixo de R$ 45,00");
    }

    @Test
    void deveImpedirQueUmUsuarioRemovaOAlertaDeOutro() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String tokenDaAna = cadastrarEEntrar(emailUnico());
        String tokenDoBruno = cadastrarEEntrar(emailUnico());
        String corpo = criar(tokenDaAna, "PETR4", "ACIMA", "50.00")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(corpo, "$.id");

        mvc.perform(delete("/alertas/" + id).header(HttpHeaders.AUTHORIZATION, bearer(tokenDoBruno)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ALERTA_NAO_ENCONTRADO"));
        assertThat(contar("SELECT count(*) FROM alerta")).isEqualTo(1);

        mvc.perform(delete("/alertas/" + id).header(HttpHeaders.AUTHORIZATION, bearer(tokenDaAna)))
                .andExpect(status().isNoContent());
        assertThat(contar("SELECT count(*) FROM alerta")).isZero();
    }

    @Test
    void deveRecusarAlertaParaTickerQueNaoExiste() throws Exception {
        PROVEDORES.brapiNaoConhece("ABCD3");
        String token = cadastrarEEntrar(emailUnico());

        criar(token, "ABCD3", "ACIMA", "10.00")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));

        assertThat(contar("SELECT count(*) FROM alerta")).isZero();
    }

    private ResultActions criar(String token, String ticker, String condicao, String valorAlvo) throws Exception {
        return mvc.perform(post("/alertas")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticker":"%s","condicao":"%s","valorAlvo":%s}
                        """.formatted(ticker, condicao, valorAlvo)));
    }

    private static int ocorrencias(String texto, String trecho) {
        return texto.split(Pattern.quote(trecho), -1).length - 1;
    }
}
