package com.matheus.fintrack.alerta.controller;

import static org.hamcrest.Matchers.hasItems;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.matheus.fintrack.alerta.dto.AlertaRequest;
import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.alerta.service.AlertaService;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AlertaNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.LimiteDeAlertasException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TratadorGlobalDeExcecoes;

@ExtendWith(MockitoExtension.class)
class AlertaControllerTest {

    private static final Long USUARIO_ID = 7L;
    private static final Principal USUARIO = () -> "7";
    private static final String ALERTA_VALIDO = "{\"ticker\":\"PETR4\",\"condicao\":\"ACIMA\",\"valorAlvo\":40.00}";

    @Mock
    private AlertaService service;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AlertaController(service))
                .setControllerAdvice(new TratadorGlobalDeExcecoes())
                .build();
    }

    @Test
    void deveCriarOAlertaDoUsuarioAutenticado() throws Exception {
        when(service.criar(USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.00"))))
                .thenReturn(resposta(5L));

        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALERTA_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.condicao").value("ACIMA"))
                .andExpect(jsonPath("$.valorAlvo").value(40.0))
                .andExpect(jsonPath("$.ativa").value(true))
                .andExpect(jsonPath("$.criadoEm").exists())
                .andExpect(jsonPath("$.disparadoEm").doesNotExist());
    }

    @Test
    void deveListarOsCamposInvalidosDoAlerta() throws Exception {
        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticker\":\"\",\"valorAlvo\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros[*].campo", hasItems("ticker", "condicao", "valorAlvo")));

        verifyNoInteractions(service);
    }

    @Test
    void deveRecusarValorAlvoComMaisDeQuatroCasasDecimais() throws Exception {
        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALERTA_VALIDO.replace("40.00", "40.12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", hasItems("valorAlvo")));

        verifyNoInteractions(service);
    }

    @Test
    void deveRecusarCondicaoDesconhecida() throws Exception {
        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALERTA_VALIDO.replace("ACIMA", "IGUAL")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));

        verifyNoInteractions(service);
    }

    @Test
    void deveRetornar404QuandoOTickerNaoExiste() throws Exception {
        when(service.criar(USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.00"))))
                .thenThrow(new AtivoNaoEncontradoException("PETR4"));

        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALERTA_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));
    }

    @Test
    void deveRetornar422QuandoOLimiteDeAlertasFoiAtingido() throws Exception {
        when(service.criar(USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.00"))))
                .thenThrow(new LimiteDeAlertasException(20));

        mockMvc.perform(post("/alertas")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALERTA_VALIDO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("LIMITE_DE_ALERTAS_ATINGIDO"));
    }

    @Test
    void deveListarComPaginacaoPadrao() throws Exception {
        when(service.listar(USUARIO_ID, 0, 20)).thenReturn(new PaginaResponse<>(List.of(resposta(5L)), 0, 20, 1, 1));

        mockMvc.perform(get("/alertas").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].id").value(5))
                .andExpect(jsonPath("$.conteudo[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.totalElementos").value(1));
    }

    @Test
    void devePassarAPaginacaoInformadaParaOServico() throws Exception {
        when(service.listar(USUARIO_ID, 2, 5)).thenReturn(new PaginaResponse<>(List.of(), 2, 5, 0, 0));

        mockMvc.perform(get("/alertas").param("pagina", "2").param("tamanho", "5").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(2));

        verify(service).listar(USUARIO_ID, 2, 5);
    }

    @Test
    void deveRetornar400QuandoAPaginacaoEInvalida() throws Exception {
        when(service.listar(USUARIO_ID, 0, 101))
                .thenThrow(new ParametroInvalidoException("O parâmetro 'tamanho' deve estar entre 1 e 100."));

        mockMvc.perform(get("/alertas").param("tamanho", "101").principal(USUARIO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveRemoverERetornar204SemCorpo() throws Exception {
        mockMvc.perform(delete("/alertas/5").principal(USUARIO))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(service).remover(USUARIO_ID, 5L);
    }

    @Test
    void deveRetornar404AoRemoverAlertaInexistenteOuDeOutroUsuario() throws Exception {
        doThrow(new AlertaNaoEncontradoException(5L)).when(service).remover(USUARIO_ID, 5L);

        mockMvc.perform(delete("/alertas/5").principal(USUARIO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ALERTA_NAO_ENCONTRADO"));
    }

    @Test
    void deveRetornar400QuandoOIdNaoENumerico() throws Exception {
        mockMvc.perform(delete("/alertas/abc").principal(USUARIO))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    private AlertaResponse resposta(Long id) {
        return new AlertaResponse(
                id, "PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.0000"), true,
                Instant.parse("2026-11-24T17:00:00Z"), null, null);
    }
}
