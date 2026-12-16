package com.matheus.fintrack.integracao;

import static com.matheus.fintrack.integracao.ProvedoresFalsos.barra;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Painel de ativos (GET /cotacoes/painel) contra Postgres, Redis e uma brapi falsa. Contexto próprio, com
 * disjuntor quase desligado, pra falha simulada do histórico não contaminar os outros testes.
 */
@SpringBootTest(properties = {
        "fintrack.painel.ativos-iniciais=PETR4,VALE3",
        "fintrack.resiliencia.disjuntor.tamanho-janela=100",
        "fintrack.resiliencia.disjuntor.chamadas-minimas=100"
})
class PainelApiIT extends IntegracaoBase {

    @Test
    void deveMontarOPainelComSerieDaBrapiEEstatisticasSemPrecisarDeToken() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        PROVEDORES.brapiHistoricoRetorna("PETR4",
                barra(hoje().minusDays(3), "38.00", 1000),
                barra(hoje().minusDays(2), "39.00", 2000),
                barra(hoje().minusDays(1), "40.00", 3000));
        PROVEDORES.brapiRetorna("VALE3", "60.00", agora());
        PROVEDORES.brapiHistoricoRetorna("VALE3",
                barra(hoje().minusDays(2), "58.00", 500),
                barra(hoje().minusDays(1), "59.00", 700));

        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aviso").value(containsString("30 minutos")))
                .andExpect(jsonPath("$.ativos.length()").value(2))
                .andExpect(jsonPath("$.ativos[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.ativos[0].tipo").value("ACAO"))
                .andExpect(jsonPath("$.ativos[0].preco").value(41.0))
                .andExpect(jsonPath("$.ativos[0].desatualizada").value(false))
                .andExpect(jsonPath("$.ativos[0].origemDaSerie").value("brapi"))
                .andExpect(jsonPath("$.ativos[0].serie.length()").value(4))
                .andExpect(jsonPath("$.ativos[0].serie[0].data").value(hoje().minusDays(3).toString()))
                .andExpect(jsonPath("$.ativos[0].serie[0].fechamento").value(38.0))
                .andExpect(jsonPath("$.ativos[0].serie[3].data").value(hoje().toString()))
                .andExpect(jsonPath("$.ativos[0].serie[3].fechamento").value(41.0))
                .andExpect(jsonPath("$.ativos[0].estatisticas.minima").value(38.0))
                .andExpect(jsonPath("$.ativos[0].estatisticas.maxima").value(41.0))
                .andExpect(jsonPath("$.ativos[0].estatisticas.variacaoPeriodo").value(7.8947))
                .andExpect(jsonPath("$.ativos[0].estatisticas.variacaoSemana").doesNotExist())
                .andExpect(jsonPath("$.ativos[0].estatisticas.volumeMedio").value(2000))
                .andExpect(jsonPath("$.ativos[0].estatisticas.pregoes").value(4))
                .andExpect(jsonPath("$.ativos[1].ticker").value("VALE3"))
                .andExpect(jsonPath("$.ativos[1].serie.length()").value(3))
                .andExpect(jsonPath("$.ativos[1].estatisticas.variacaoPeriodo").value(3.4483));
    }

    @Test
    void deveGuardarASerieNoRedisEChamarOHistoricoUmaVezPorAtivo() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        PROVEDORES.brapiHistoricoRetorna("PETR4", barra(hoje().minusDays(1), "40.00", 3000));
        PROVEDORES.brapiRetorna("VALE3", "60.00", agora());
        PROVEDORES.brapiHistoricoRetorna("VALE3", barra(hoje().minusDays(1), "59.00", 700));

        mvc.perform(get("/cotacoes/painel")).andExpect(status().isOk());
        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(2))
                .andExpect(jsonPath("$.ativos[0].serie.length()").value(2));

        assertThat(PROVEDORES.chamadasAoHistoricoDaBrapi()).isEqualTo(2);
        assertThat(PROVEDORES.chamadasAoBrapi()).isEqualTo(2);
        assertThat(redis.hasKey("fintrack:serie:PETR4:30")).isTrue();
        Long segundosParaExpirar = redis.getExpire("fintrack:serie:PETR4:30");
        assertThat(segundosParaExpirar).isBetween(1L, 12L * 60 * 60);
    }

    @Test
    void deveUsarAsCotacoesJaColetadasQuandoOHistoricoDaBrapiFalha() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        PROVEDORES.brapiNaoConhece("VALE3");
        PROVEDORES.brapiHistoricoFalha();
        mvc.perform(get("/cotacoes/PETR4")).andExpect(status().isOk());
        Instant ontem = agora().minus(1, ChronoUnit.DAYS);
        jdbc.update("INSERT INTO cotacao (ativo_id, preco, volume, cotado_em, coletado_em, fonte) "
                        + "SELECT id, ?, ?, ?, ?, 'brapi' FROM ativo WHERE ticker = ?",
                new BigDecimal("39.50"), 800L,
                OffsetDateTime.ofInstant(ontem, ZoneOffset.UTC), OffsetDateTime.ofInstant(ontem, ZoneOffset.UTC), "PETR4");

        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(1))
                .andExpect(jsonPath("$.ativos[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.ativos[0].origemDaSerie").value("coletado"))
                .andExpect(jsonPath("$.ativos[0].serie.length()").value(2))
                .andExpect(jsonPath("$.ativos[0].serie[0].fechamento").value(39.5))
                .andExpect(jsonPath("$.ativos[0].serie[1].fechamento").value(41.0))
                .andExpect(jsonPath("$.ativos[0].estatisticas.variacaoPeriodo").value(3.7975));

        assertThat(redis.hasKey("fintrack:serie:PETR4:30")).as("série da reserva não vai para o cache").isFalse();
    }

    @Test
    void deveDeixarDeForaOAtivoQueAProvedorNaoConhece() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        PROVEDORES.brapiHistoricoRetorna("PETR4", barra(hoje().minusDays(1), "40.00", 3000));
        PROVEDORES.brapiNaoConhece("VALE3");

        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(1))
                .andExpect(jsonPath("$.ativos[0].ticker").value("PETR4"));
    }

    @Test
    void deveDevolverListaVaziaSemErroQuandoNenhumAtivoEConhecido() throws Exception {
        PROVEDORES.brapiNaoConhece("PETR4");
        PROVEDORES.brapiNaoConhece("VALE3");

        // também prova que "/cotacoes/painel" não é capturado por "/cotacoes/{ticker}" (que responderia 400)
        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(0))
                .andExpect(jsonPath("$.aviso").isNotEmpty());
    }

    @Test
    void deveIncluirNoPainelOsAtivosQueJaForamConsultados() throws Exception {
        PROVEDORES.brapiRetorna("ITUB4", "35.00", agora());
        mvc.perform(get("/cotacoes/ITUB4")).andExpect(status().isOk());

        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        PROVEDORES.brapiHistoricoRetorna("PETR4", barra(hoje().minusDays(1), "40.00", 3000));
        PROVEDORES.brapiNaoConhece("VALE3");
        PROVEDORES.brapiHistoricoRetorna("ITUB4", barra(hoje().minusDays(1), "34.00", 900));

        mvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(2))
                .andExpect(jsonPath("$.ativos[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.ativos[1].ticker").value("ITUB4"))
                .andExpect(jsonPath("$.ativos[1].preco").value(35.0));
    }
}
