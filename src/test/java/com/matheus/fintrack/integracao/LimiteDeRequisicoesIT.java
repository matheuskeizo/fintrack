package com.matheus.fintrack.integracao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@Import(LimiteDeRequisicoesIT.RelogioParado.class)
@TestPropertySource(properties = {
        "fintrack.limites.autenticacao-por-minuto=3",
        "fintrack.limites.cotacoes-por-minuto=2"})
class LimiteDeRequisicoesIT extends IntegracaoBase {

    // relógio parado: o teste não quebra se o minuto virar no meio
    @TestConfiguration
    static class RelogioParado {

        @Bean
        @Primary
        Clock relogioParado() {
            return Clock.fixed(Instant.now(), ZoneOffset.UTC);
        }
    }

    @Test
    void deveBarrarTentativasDeLoginEmSequenciaSoParaOMesmoEndereco() throws Exception {
        for (int tentativa = 0; tentativa < 3; tentativa++) {
            entrar("10.0.0.1").andExpect(status().isUnauthorized());
        }

        entrar("10.0.0.1")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.codigo").value("LIMITE_DE_REQUISICOES"));
        entrar("10.0.0.2").andExpect(status().isUnauthorized());
    }

    @Test
    void deveLimitarAConsultaPublicaDeCotacoesSemAfetarOLogin() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        for (int consulta = 0; consulta < 2; consulta++) {
            mvc.perform(get("/cotacoes/PETR4").with(de("10.0.0.1"))).andExpect(status().isOk());
        }

        mvc.perform(get("/cotacoes/PETR4").with(de("10.0.0.1"))).andExpect(status().isTooManyRequests());
        entrar("10.0.0.1").andExpect(status().isUnauthorized());
    }

    private ResultActions entrar(String endereco) throws Exception {
        return mvc.perform(post("/auth/login").with(de(endereco))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ninguem@teste.com\",\"senha\":\"senha-errada\"}"));
    }

    private static RequestPostProcessor de(String endereco) {
        return requisicao -> {
            requisicao.setRemoteAddr(endereco);
            return requisicao;
        };
    }
}
