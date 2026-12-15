package com.matheus.fintrack.painel.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.painel.dto.CartaoDoPainelResponse;
import com.matheus.fintrack.painel.dto.EstatisticasResponse;
import com.matheus.fintrack.painel.dto.PainelResponse;
import com.matheus.fintrack.painel.dto.PontoDaSerieResponse;
import com.matheus.fintrack.painel.service.PainelService;
import com.matheus.fintrack.shared.excecao.TratadorGlobalDeExcecoes;

@ExtendWith(MockitoExtension.class)
class PainelControllerTest {

    @Mock
    private PainelService service;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PainelController(service))
                .setControllerAdvice(new TratadorGlobalDeExcecoes())
                .build();
    }

    private static PainelResponse painel() {
        CartaoDoPainelResponse cartao = new CartaoDoPainelResponse(
                "PETR4", "PETROBRAS PN", TipoAtivo.ACAO, new BigDecimal("40.0000"), new BigDecimal("1.25"), 1234L,
                Instant.parse("2026-11-26T17:55:00Z"), false, "brapi",
                new EstatisticasResponse(new BigDecimal("38.0000"), new BigDecimal("40.0000"), null,
                        new BigDecimal("5.2632"), 2000L, 2),
                List.of(new PontoDaSerieResponse(LocalDate.parse("2026-11-25"), new BigDecimal("38.0000")),
                        new PontoDaSerieResponse(LocalDate.parse("2026-11-26"), new BigDecimal("40.0000"))));
        return new PainelResponse(Instant.parse("2026-11-27T15:00:00Z"), PainelService.AVISO, List.of(cartao));
    }

    @Test
    void deveDevolverOPainelEmJson() throws Exception {
        when(service.montar()).thenReturn(painel());

        mockMvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geradoEm").value("2026-11-27T15:00:00Z"))
                .andExpect(jsonPath("$.aviso").value(PainelService.AVISO))
                .andExpect(jsonPath("$.ativos.length()").value(1))
                .andExpect(jsonPath("$.ativos[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.ativos[0].tipo").value("ACAO"))
                .andExpect(jsonPath("$.ativos[0].preco").value(40.0))
                .andExpect(jsonPath("$.ativos[0].origemDaSerie").value("brapi"))
                .andExpect(jsonPath("$.ativos[0].estatisticas.variacaoPeriodo").value(5.2632))
                .andExpect(jsonPath("$.ativos[0].estatisticas.variacaoSemana").doesNotExist())
                .andExpect(jsonPath("$.ativos[0].estatisticas.pregoes").value(2))
                .andExpect(jsonPath("$.ativos[0].serie.length()").value(2))
                .andExpect(jsonPath("$.ativos[0].serie[1].data").value("2026-11-26"))
                .andExpect(jsonPath("$.ativos[0].serie[1].fechamento").value(40.0));
    }

    @Test
    void deveDevolverListaVaziaQuandoNenhumAtivoPodeSerMontado() throws Exception {
        when(service.montar()).thenReturn(new PainelResponse(Instant.parse("2026-11-27T15:00:00Z"), PainelService.AVISO, List.of()));

        mockMvc.perform(get("/cotacoes/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos.length()").value(0));
    }
}
