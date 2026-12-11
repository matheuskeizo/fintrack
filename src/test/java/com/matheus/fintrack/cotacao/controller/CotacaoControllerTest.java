package com.matheus.fintrack.cotacao.controller;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.dto.VariacaoResponse;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.cotacao.service.HistoricoService;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.HistoricoInsuficienteException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;
import com.matheus.fintrack.shared.excecao.TratadorGlobalDeExcecoes;

@ExtendWith(MockitoExtension.class)
class CotacaoControllerTest {

    @Mock
    private CotacaoService service;

    @Mock
    private HistoricoService historicoService;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CotacaoController(service, historicoService))
                .setControllerAdvice(new TratadorGlobalDeExcecoes())
                .build();
    }

    @Test
    void deveRetornarCotacaoAtualDoTicker() throws Exception {
        when(service.buscarAtual("PETR4")).thenReturn(resposta("PETR4", TipoAtivo.ACAO, "38.5200"));

        mockMvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.tipo").value("ACAO"))
                .andExpect(jsonPath("$.preco").value(38.52))
                .andExpect(jsonPath("$.fonte").value("brapi"))
                .andExpect(jsonPath("$.desatualizada").value(false));
    }

    @Test
    void deveSinalizarQuandoACotacaoVemDoFallbackDesatualizado() throws Exception {
        when(service.buscarAtual("PETR4")).thenReturn(resposta("PETR4", TipoAtivo.ACAO, "38.5200").comoDesatualizada());

        mockMvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desatualizada").value(true));
    }

    @Test
    void deveRotearDolarParaOEndpointProprioENaoParaOTicker() throws Exception {
        when(service.buscarDolar()).thenReturn(resposta("USD-BRL", TipoAtivo.MOEDA, "5.7276"));

        mockMvc.perform(get("/cotacoes/dolar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("USD-BRL"))
                .andExpect(jsonPath("$.tipo").value("MOEDA"));

        verify(service, never()).buscarAtual(anyString());
    }

    @Test
    void deveRetornar400QuandoTickerEInvalido() throws Exception {
        when(service.buscarAtual("XYZ")).thenThrow(new TickerInvalidoException("XYZ"));

        mockMvc.perform(get("/cotacoes/XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.codigo").value("TICKER_INVALIDO"));
    }

    @Test
    void deveRetornar404QuandoAtivoNaoExiste() throws Exception {
        when(service.buscarAtual("XXXX3")).thenThrow(new AtivoNaoEncontradoException("XXXX3"));

        mockMvc.perform(get("/cotacoes/XXXX3"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));
    }

    @Test
    void deveRetornar503QuandoProvedorEstaIndisponivel() throws Exception {
        when(service.buscarDolar()).thenThrow(new ProviderIndisponivelException("fora do ar"));

        mockMvc.perform(get("/cotacoes/dolar"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.codigo").value("PROVEDOR_INDISPONIVEL"));
    }

    @Test
    void deveRetornar500SemVazarDetalhesQuandoOcorreErroInesperado() throws Exception {
        when(service.buscarAtual("PETR4")).thenThrow(new IllegalStateException("detalhe interno secreto"));

        mockMvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERRO_INTERNO"))
                .andExpect(jsonPath("$.detail").value("Ocorreu um erro inesperado. Tente novamente mais tarde."));
    }

    @Test
    void deveRepassarFiltrosEPaginacaoDoHistorico() throws Exception {
        when(historicoService.historico("PETR4", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 19), 1, 5))
                .thenReturn(new PaginaResponse<>(
                        List.of(resposta("PETR4", TipoAtivo.ACAO, "38.5200")), 1, 5, 6, 2));

        mockMvc.perform(get("/cotacoes/PETR4/historico")
                        .param("de", "2026-11-01")
                        .param("ate", "2026-11-19")
                        .param("pagina", "1")
                        .param("tamanho", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.tamanho").value(5))
                .andExpect(jsonPath("$.totalElementos").value(6))
                .andExpect(jsonPath("$.totalPaginas").value(2));
    }

    @Test
    void deveUsarPaginaZeroETamanho20ComoPadraoDoHistorico() throws Exception {
        when(historicoService.historico("PETR4", null, null, 0, 20))
                .thenReturn(new PaginaResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/cotacoes/PETR4/historico"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo").isEmpty())
                .andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void deveRotearHistoricoDoDolarPeloApelido() throws Exception {
        when(historicoService.historico("dolar", null, null, 0, 20))
                .thenReturn(new PaginaResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/cotacoes/dolar/historico"))
                .andExpect(status().isOk());

        verify(historicoService).historico("dolar", null, null, 0, 20);
    }

    @Test
    void deveRetornar400QuandoADataDoHistoricoTemFormatoInvalido() throws Exception {
        mockMvc.perform(get("/cotacoes/PETR4/historico").param("de", "19/11/2026"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(historicoService);
    }

    @Test
    void deveRetornar400QuandoATamanhoDaPaginaNaoENumerico() throws Exception {
        mockMvc.perform(get("/cotacoes/PETR4/historico").param("tamanho", "muitos"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(historicoService);
    }

    @Test
    void deveRetornar400ComCodigoQuandoOServicoRejeitaOParametro() throws Exception {
        when(historicoService.historico(anyString(), isNull(), isNull(), anyInt(), anyInt()))
                .thenThrow(new ParametroInvalidoException("O parâmetro 'tamanho' deve estar entre 1 e 100."));

        mockMvc.perform(get("/cotacoes/PETR4/historico").param("tamanho", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveRetornar404NoHistoricoDeAtivoDesconhecido() throws Exception {
        when(historicoService.historico("VALE3", null, null, 0, 20))
                .thenThrow(new AtivoNaoEncontradoException("VALE3"));

        mockMvc.perform(get("/cotacoes/VALE3/historico"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATIVO_NAO_ENCONTRADO"));
    }

    @Test
    void deveCalcularVariacaoComPeriodoPadraoDe7Dias() throws Exception {
        when(historicoService.variacao("PETR4", "7d")).thenReturn(variacao("PETR4", "7d", true));

        mockMvc.perform(get("/cotacoes/PETR4/variacao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.periodo").value("7d"))
                .andExpect(jsonPath("$.precoInicial").value(35.0))
                .andExpect(jsonPath("$.precoFinal").value(38.52))
                .andExpect(jsonPath("$.variacaoAbsoluta").value(3.52))
                .andExpect(jsonPath("$.variacaoPercentual").value(10.0571))
                .andExpect(jsonPath("$.periodoCompleto").value(true));
    }

    @Test
    void deveRepassarOPeriodoInformadoNaVariacao() throws Exception {
        when(historicoService.variacao("PETR4", "2m")).thenReturn(variacao("PETR4", "2m", false));

        mockMvc.perform(get("/cotacoes/PETR4/variacao").param("periodo", "2m"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo").value("2m"))
                .andExpect(jsonPath("$.periodoCompleto").value(false));
    }

    @Test
    void deveRetornar400QuandoOPeriodoDaVariacaoEInvalido() throws Exception {
        when(historicoService.variacao("PETR4", "abc"))
                .thenThrow(new ParametroInvalidoException("Período inválido: 'abc'."));

        mockMvc.perform(get("/cotacoes/PETR4/variacao").param("periodo", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveRetornar422QuandoNaoHaHistoricoSuficienteParaAVariacao() throws Exception {
        when(historicoService.variacao("PETR4", "7d")).thenThrow(new HistoricoInsuficienteException("PETR4"));

        mockMvc.perform(get("/cotacoes/PETR4/variacao"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.codigo").value("HISTORICO_INSUFICIENTE"));
    }

    private CotacaoResponse resposta(String ticker, TipoAtivo tipo, String preco) {
        return new CotacaoResponse(
                ticker,
                "Nome de teste",
                tipo,
                new BigDecimal(preco),
                new BigDecimal("1.2345"),
                1_000L,
                Instant.parse("2026-11-19T17:55:00Z"),
                Instant.parse("2026-11-19T18:00:00Z"),
                "brapi",
                false);
    }

    private VariacaoResponse variacao(String ticker, String periodo, boolean completo) {
        return new VariacaoResponse(
                ticker,
                periodo,
                new BigDecimal("35.0000"),
                new BigDecimal("38.5200"),
                new BigDecimal("3.5200"),
                new BigDecimal("10.0571"),
                Instant.parse("2026-11-12T17:00:00Z"),
                Instant.parse("2026-11-19T17:55:00Z"),
                completo);
    }
}
