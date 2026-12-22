package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

/** Confere que o Swagger documenta todos os endpoints (endpoint novo entra na lista abaixo). */
class OpenApiIT extends IntegracaoBase {

    private record Endpoint(String caminho, String metodo, String tag, boolean protegido) {
    }

    private static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint("/auth/register", "post", "Autenticação", false),
            new Endpoint("/auth/login", "post", "Autenticação", false),
            new Endpoint("/cotacoes/dolar", "get", "Cotações", false),
            new Endpoint("/cotacoes/painel", "get", "Cotações", false),
            new Endpoint("/cotacoes/{ticker}", "get", "Cotações", false),
            new Endpoint("/cotacoes/{ticker}/historico", "get", "Cotações", false),
            new Endpoint("/cotacoes/{ticker}/variacao", "get", "Cotações", false),
            new Endpoint("/carteira/transacoes", "post", "Carteira", true),
            new Endpoint("/carteira/transacoes", "get", "Carteira", true),
            new Endpoint("/carteira/transacoes/{id}", "put", "Carteira", true),
            new Endpoint("/carteira/transacoes/{id}", "delete", "Carteira", true),
            new Endpoint("/carteira/impostos", "get", "Carteira", true),
            new Endpoint("/carteira", "get", "Carteira", true),
            new Endpoint("/carteira/resumo", "get", "Carteira", true),
            new Endpoint("/alertas", "post", "Alertas", true),
            new Endpoint("/alertas", "get", "Alertas", true),
            new Endpoint("/alertas/{id}", "delete", "Alertas", true));

    @Test
    void deveDocumentarCadaEndpointComResumoETag() throws Exception {
        String docs = documentacao();

        for (Endpoint endpoint : ENDPOINTS) {
            String base = "$.paths['" + endpoint.caminho() + "']." + endpoint.metodo();
            String rotulo = endpoint.metodo().toUpperCase() + " " + endpoint.caminho();

            String resumo = JsonPath.read(docs, base + ".summary");
            String tag = JsonPath.read(docs, base + ".tags[0]");

            assertThat(resumo).as("resumo de " + rotulo).isNotBlank();
            assertThat(tag).as("tag de " + rotulo).isEqualTo(endpoint.tag());
        }
    }

    @Test
    void naoDeveExistirEndpointSemDocumentacaoNemDocumentacaoSemEndpoint() throws Exception {
        List<?> operacoes = JsonPath.read(documentacao(), "$.paths.*.*.operationId");

        assertThat(operacoes).hasSize(ENDPOINTS.size());
    }

    @Test
    void deveExigirOTokenSomenteNosEndpointsProtegidos() throws Exception {
        String docs = documentacao();

        for (Endpoint endpoint : ENDPOINTS.stream().filter(Endpoint::protegido).toList()) {
            Object exigencia = JsonPath.read(docs,
                    "$.paths['" + endpoint.caminho() + "']." + endpoint.metodo() + ".security[0]['bearer-jwt']");
            assertThat(exigencia).as("segurança de " + endpoint.metodo() + " " + endpoint.caminho()).isNotNull();
        }

        String esquema = JsonPath.read(docs, "$.components.securitySchemes['bearer-jwt'].scheme");
        assertThat(esquema).isEqualTo("bearer");
    }

    @Test
    void deveDocumentarOFormatoDeErroENosEndpointsQueFalham() throws Exception {
        String docs = documentacao();

        Object codigo = JsonPath.read(docs, "$.components.schemas.ProblemaResponse.properties.codigo");
        assertThat(codigo).isNotNull();

        Object erroDeVenda = JsonPath.read(docs,
                "$.paths['/carteira/transacoes'].post.responses['422'].content['application/problem+json']");
        assertThat(erroDeVenda).isNotNull();

        Object erroDeLogin = JsonPath.read(docs,
                "$.paths['/auth/login'].post.responses['401'].content['application/problem+json']");
        assertThat(erroDeLogin).isNotNull();
    }

    @Test
    void deveDescreverOsCamposDosDtosComExemplos() throws Exception {
        String docs = documentacao();

        String exemplo = JsonPath.read(docs, "$.components.schemas.CotacaoResponse.properties.ticker.example");
        String descricao = JsonPath.read(docs, "$.components.schemas.AlertaRequest.properties.valorAlvo.description");

        assertThat(exemplo).isEqualTo("PETR4");
        assertThat(descricao).isNotBlank();
    }

    @Test
    void deveApresentarTituloEAvisoEducacional() throws Exception {
        String docs = documentacao();

        String titulo = JsonPath.read(docs, "$.info.title");
        String descricao = JsonPath.read(docs, "$.info.description");

        assertThat(titulo).isEqualTo("FinTrack API");
        assertThat(descricao).contains("não constituem recomendação de investimento");
    }

    private String documentacao() throws Exception {
        return mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
