package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import com.matheus.fintrack.shared.Fuso;

/**
 * Falhas dos provedores externos. Contexto Spring só desta classe, com disjuntor quase desligado, pra
 * não contaminar os outros testes nem depender da ordem de execução.
 */
@SpringBootTest(properties = {
        "fintrack.resiliencia.disjuntor.tamanho-janela=100",
        "fintrack.resiliencia.disjuntor.chamadas-minimas=100"
})
class ResilienciaIT extends IntegracaoBase {

    @Test
    void deveRepetirEUsarOBcbQuandoAAwesomeApiEstaForaDoAr() throws Exception {
        PROVEDORES.awesomeApiFalha();
        PROVEDORES.bcbRetorna("5.4000", LocalDateTime.now(Fuso.SAO_PAULO));

        mvc.perform(get("/cotacoes/dolar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("USD-BRL"))
                .andExpect(jsonPath("$.preco").value(5.4))
                .andExpect(jsonPath("$.fonte").value("bcb-ptax"))
                .andExpect(jsonPath("$.desatualizada").value(false));

        // 3 tentativas na AwesomeAPI (padrão do projeto) antes de ir pro BCB
        assertThat(PROVEDORES.chamadasAAwesomeApi()).isEqualTo(3);
    }

    @Test
    void deveDevolverAUltimaCotacaoSalvaComoDesatualizadaQuandoOProvedorCai() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        mvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desatualizada").value(false));

        limparCache();
        PROVEDORES.brapiFalha();

        mvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(40.0))
                .andExpect(jsonPath("$.desatualizada").value(true));
    }

    @Test
    void deveRetornar503QuandoOProvedorCaiESemNenhumaCotacaoSalva() throws Exception {
        PROVEDORES.brapiFalha();

        mvc.perform(get("/cotacoes/VALE3"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("PROVEDOR_INDISPONIVEL"));
    }

    @Test
    void deveRetornar503QuandoOsDoisProvedoresDoDolarFalham() throws Exception {
        PROVEDORES.awesomeApiFalha();
        PROVEDORES.bcbFalha();

        mvc.perform(get("/cotacoes/dolar"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("PROVEDOR_INDISPONIVEL"));
    }
}
