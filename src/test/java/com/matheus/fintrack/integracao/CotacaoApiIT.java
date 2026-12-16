package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.service.CotacaoService;

class CotacaoApiIT extends IntegracaoBase {

    @Autowired
    private CotacaoService cotacaoService;

    @Test
    void deveConsultarAcaoNoProvedorGravarNoBancoEGuardarNoCache() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());

        mvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.tipo").value("ACAO"))
                .andExpect(jsonPath("$.preco").value(40.0))
                .andExpect(jsonPath("$.fonte").value("brapi"))
                .andExpect(jsonPath("$.desatualizada").value(false));

        assertThat(contar("SELECT count(*) FROM cotacao")).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM ativo WHERE ticker = 'PETR4' AND tipo = 'ACAO'")).isEqualTo(1);
        assertThat(redis.hasKey("fintrack:cotacao:PETR4")).isTrue();
    }

    @Test
    void deveEnviarOTokenDaBrapiNoCabecalhoDeAutorizacao() throws Exception {
        // o stub só responde 200 com "Authorization: Bearer token-de-teste"
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());

        mvc.perform(get("/cotacoes/PETR4")).andExpect(status().isOk());
    }

    @Test
    void deveAtenderASegundaConsultaPeloCacheSemChamarOProvedor() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());

        mvc.perform(get("/cotacoes/PETR4")).andExpect(status().isOk());
        mvc.perform(get("/cotacoes/petr4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(40.0));

        assertThat(PROVEDORES.chamadasAoBrapi()).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM cotacao")).isEqualTo(1);
    }

    @Test
    void deveRetornar404QuandoOProvedorNaoConheceOTicker() throws Exception {
        PROVEDORES.brapiNaoConhece("ABCD3");

        mvc.perform(get("/cotacoes/ABCD3"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));

        assertThat(contar("SELECT count(*) FROM ativo")).isZero();
    }

    @Test
    void deveRetornar400ParaTickerInvalido() throws Exception {
        mvc.perform(get("/cotacoes/XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("TICKER_INVALIDO"));

        assertThat(PROVEDORES.chamadasAoBrapi()).isZero();
    }

    @Test
    void deveConsultarODolarNaAwesomeApi() throws Exception {
        PROVEDORES.awesomeApiRetornaDolar("5.4321", agora());

        mvc.perform(get("/cotacoes/dolar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("USD-BRL"))
                .andExpect(jsonPath("$.tipo").value("MOEDA"))
                .andExpect(jsonPath("$.preco").value(5.4321))
                .andExpect(jsonPath("$.fonte").value("awesomeapi"));
    }

    @Test
    void deveCalcularVariacaoEHistoricoAPartirDasCotacoesSalvas() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "30.00", agora().minus(8, ChronoUnit.DAYS));
        cotacaoService.coletar("PETR4", TipoAtivo.ACAO);
        PROVEDORES.brapiRetorna("PETR4", "33.00", agora());
        cotacaoService.coletar("PETR4", TipoAtivo.ACAO);

        mvc.perform(get("/cotacoes/PETR4/variacao").param("periodo", "7d"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoInicial").value(30.0))
                .andExpect(jsonPath("$.precoFinal").value(33.0))
                .andExpect(jsonPath("$.variacaoAbsoluta").value(3.0))
                .andExpect(jsonPath("$.variacaoPercentual").value(10.0))
                .andExpect(jsonPath("$.periodoCompleto").value(true));

        mvc.perform(get("/cotacoes/PETR4/historico"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.conteudo[0].preco").value(33.0))
                .andExpect(jsonPath("$.conteudo[1].preco").value(30.0));
    }

    @Test
    void deveRetornar404NoHistoricoDeAtivoQueNuncaFoiConsultado() throws Exception {
        mvc.perform(get("/cotacoes/PETR4/historico"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));
    }
}
