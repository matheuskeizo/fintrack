package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Front servido pela própria API: abre sem login, arquivos com o tipo certo e o resto da API continua protegido. */
class FrontEndIT extends IntegracaoBase {

    @Test
    void deveAbrirAPaginaInicialSemLogin() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());

        MvcResult resultado = mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(resultado.getResponse().getContentType()).contains("text/html");
        String html = resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("FinTrack").contains("não constituem recomendação de investimento");
    }

    @Test
    void deveServirScriptsEEstilosComOTipoCerto() throws Exception {
        assertThat(tipoDe("/js/app.js")).contains("javascript");
        assertThat(tipoDe("/css/estilo.css")).contains("text/css");
        assertThat(tipoDe("/favicon.svg")).contains("image/svg+xml");
    }

    @Test
    void deveImpedirQueOBrowserAdivinheOTipoDoArquivo() throws Exception {
        mvc.perform(get("/js/app.js"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void naoDeveExporArquivosQueNaoSaoDoFront() throws Exception {
        mvc.perform(get("/application.yml")).andExpect(status().isUnauthorized());
        mvc.perform(get("/db/migration/V1__criar_tabelas_ativo_e_cotacao.sql")).andExpect(status().isUnauthorized());
    }

    @Test
    void deveContinuarExigindoTokenNaApi() throws Exception {
        mvc.perform(get("/carteira"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        mvc.perform(get("/alertas"))
                .andExpect(status().isUnauthorized());
    }

    private String tipoDe(String caminho) throws Exception {
        return mvc.perform(get(caminho))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentType();
    }
}
