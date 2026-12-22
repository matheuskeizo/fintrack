package com.matheus.fintrack.carteira.controller;

import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.math.BigDecimal;
import java.security.Principal;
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
import com.matheus.fintrack.carteira.dto.DetalheDaVendaResponse;
import com.matheus.fintrack.carteira.dto.ExtratoResponse;
import com.matheus.fintrack.carteira.dto.ImpostoAnualResponse;
import com.matheus.fintrack.carteira.dto.ImpostoMensalResponse;
import com.matheus.fintrack.carteira.dto.LinhaDoExtratoResponse;
import com.matheus.fintrack.carteira.dto.ModalidadeDoImpostoResponse;
import com.matheus.fintrack.carteira.dto.PosicaoAtualResponse;
import com.matheus.fintrack.carteira.dto.PossivelDayTradeResponse;
import com.matheus.fintrack.carteira.dto.PosicaoResponse;
import com.matheus.fintrack.carteira.dto.ResumoDoExtratoResponse;
import com.matheus.fintrack.carteira.dto.ResumoResponse;
import com.matheus.fintrack.carteira.dto.TransacaoRequest;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.dto.ValoresDaCarteira;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.service.CarteiraService;
import com.matheus.fintrack.carteira.service.ExtratoService;
import com.matheus.fintrack.carteira.service.ImpostoService;
import com.matheus.fintrack.carteira.service.TransacaoService;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TratadorGlobalDeExcecoes;
import com.matheus.fintrack.shared.excecao.VendaAcimaDaPosicaoException;
import com.matheus.fintrack.shared.excecao.TransacaoNaoEncontradaException;

@ExtendWith(MockitoExtension.class)
class CarteiraControllerTest {

    private static final Long USUARIO_ID = 7L;
    private static final Principal USUARIO = () -> "7";
    private static final String TRANSACAO_VALIDA =
            "{\"ticker\":\"PETR4\",\"tipo\":\"COMPRA\",\"quantidade\":100,\"preco\":38.52,\"taxas\":4.90,"
                    + "\"data\":\"2026-11-20\"}";

    @Mock
    private TransacaoService transacaoService;

    @Mock
    private CarteiraService carteiraService;

    @Mock
    private ExtratoService extratoService;

    @Mock
    private ImpostoService impostoService;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CarteiraController(transacaoService, carteiraService, extratoService, impostoService))
                .setControllerAdvice(new TratadorGlobalDeExcecoes())
                .build();
    }

    @Test
    void deveRegistrarATransacaoDoUsuarioAutenticado() throws Exception {
        TransacaoRequest esperado = new TransacaoRequest(
                "PETR4", TipoTransacao.COMPRA, 100L, new BigDecimal("38.52"), new BigDecimal("4.90"),
                LocalDate.of(2026, 11, 20));
        when(transacaoService.registrar(USUARIO_ID, esperado)).thenReturn(new TransacaoResponse(
                10L, "PETR4", TipoTransacao.COMPRA, 100, new BigDecimal("38.5200"), new BigDecimal("4.9000"),
                LocalDate.of(2026, 11, 20),
                new PosicaoAtualResponse(100, new BigDecimal("38.5200"), new BigDecimal("0.0000"))));

        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.tipo").value("COMPRA"))
                .andExpect(jsonPath("$.quantidade").value(100))
                .andExpect(jsonPath("$.preco").value(38.52))
                .andExpect(jsonPath("$.taxas").value(4.9))
                .andExpect(jsonPath("$.data").value("2026-11-20"))
                .andExpect(jsonPath("$.posicaoAposTransacao.quantidade").value(100))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(38.52))
                .andExpect(jsonPath("$.posicaoAposTransacao.lucroRealizado").value(0.0));
    }

    @Test
    void deveListarOsCamposInvalidosDaTransacao() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticker\":\"\",\"quantidade\":0,\"preco\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros[*].campo", hasItems("ticker", "tipo", "quantidade", "preco", "data")));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveRecusarPrecoComMaisDeQuatroCasasDecimais() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("38.52", "38.12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", hasItems("preco")));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveRecusarQuantidadeAcimaDoLimite() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("100,", "1000000001,")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", hasItems("quantidade")));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveRecusarTipoDeTransacaoDesconhecido() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("COMPRA", "TROCA")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveRecusarDataForaDoFormatoIso() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("2026-11-20", "20/11/2026")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveRetornar422QuandoAVendaExcedeAPosicao() throws Exception {
        when(transacaoService.registrar(eq(USUARIO_ID), any(TransacaoRequest.class)))
                .thenThrow(new VendaAcimaDaPosicaoException("PETR4", LocalDate.of(2026, 11, 20), 10, 100));

        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("COMPRA", "VENDA")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("VENDA_ACIMA_DA_POSICAO"));
    }

    @Test
    void deveListarAPosicoesComPaginacaoPadrao() throws Exception {
        when(carteiraService.listar(USUARIO_ID, 0, 20)).thenReturn(
                new PaginaResponse<>(List.of(posicaoResponse()), 0, 20, 1, 1));

        mockMvc.perform(get("/carteira").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.conteudo[0].quantidade").value(100))
                .andExpect(jsonPath("$.conteudo[0].custoTotal").value(1000.0))
                .andExpect(jsonPath("$.conteudo[0].lucroNaoRealizadoPercentual").value(20.0))
                .andExpect(jsonPath("$.conteudo[0].cotacaoDesatualizada").value(false))
                .andExpect(jsonPath("$.totalElementos").value(1));
    }

    @Test
    void devePassarAPaginacaoInformadaParaOServico() throws Exception {
        when(carteiraService.listar(USUARIO_ID, 2, 5)).thenReturn(new PaginaResponse<>(List.of(), 2, 5, 0, 0));

        mockMvc.perform(get("/carteira").param("pagina", "2").param("tamanho", "5").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(2))
                .andExpect(jsonPath("$.tamanho").value(5));

        verify(carteiraService).listar(USUARIO_ID, 2, 5);
    }

    @Test
    void deveRetornar400QuandoAPaginacaoEInvalida() throws Exception {
        when(carteiraService.listar(USUARIO_ID, 0, 101))
                .thenThrow(new ParametroInvalidoException("O parâmetro 'tamanho' deve estar entre 1 e 100."));

        mockMvc.perform(get("/carteira").param("tamanho", "101").principal(USUARIO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveRetornar400QuandoAPaginaNaoEUmNumero() throws Exception {
        mockMvc.perform(get("/carteira").param("pagina", "abc").principal(USUARIO))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(carteiraService);
    }

    @Test
    void deveRetornarOResumoDaCarteira() throws Exception {
        ValoresDaCarteira emReais = new ValoresDaCarteira(
                new BigDecimal("1000.0000"), new BigDecimal("1200.0000"), new BigDecimal("200.0000"),
                new BigDecimal("20.0000"), new BigDecimal("50.0000"), new BigDecimal("250.0000"));
        ValoresDaCarteira emDolares = emReais.emDolares(new BigDecimal("5.0000"));
        when(carteiraService.resumo(USUARIO_ID)).thenReturn(
                new ResumoResponse(1, 0, false, emReais, new BigDecimal("5.0000"), emDolares));

        mockMvc.perform(get("/carteira/resumo").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoesAbertas").value(1))
                .andExpect(jsonPath("$.posicoesSemCotacao").value(0))
                .andExpect(jsonPath("$.cotacoesDesatualizadas").value(false))
                .andExpect(jsonPath("$.emReais.totalInvestido").value(1000.0))
                .andExpect(jsonPath("$.emReais.lucroTotal").value(250.0))
                .andExpect(jsonPath("$.cotacaoDolar").value(5.0))
                .andExpect(jsonPath("$.emDolares.totalInvestido").value(200.0))
                .andExpect(jsonPath("$.emDolares.lucroTotal").value(50.0));
    }

    @Test
    void deveRecusarTaxasNegativasOuComMaisDeQuatroCasas() throws Exception {
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("4.90", "-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", hasItems("taxas")));
        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace("4.90", "4.12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", hasItems("taxas")));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveAceitarTransacaoSemTaxas() throws Exception {
        TransacaoRequest esperado = new TransacaoRequest(
                "PETR4", TipoTransacao.COMPRA, 100L, new BigDecimal("38.52"), null, LocalDate.of(2026, 11, 20));
        when(transacaoService.registrar(USUARIO_ID, esperado)).thenReturn(new TransacaoResponse(
                10L, "PETR4", TipoTransacao.COMPRA, 100, new BigDecimal("38.5200"), new BigDecimal("0.0000"),
                LocalDate.of(2026, 11, 20),
                new PosicaoAtualResponse(100, new BigDecimal("38.5200"), new BigDecimal("0.0000"))));

        mockMvc.perform(post("/carteira/transacoes")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA.replace(",\"taxas\":4.90", "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taxas").value(0.0));
    }

    @Test
    void deveDevolverOHistoricoComOResultadoDaVenda() throws Exception {
        when(extratoService.extrato(USUARIO_ID, null, null, null, null, 0, 20)).thenReturn(extrato());

        mockMvc.perform(get("/carteira/transacoes").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.compras").value(1))
                .andExpect(jsonPath("$.resumo.vendas").value(1))
                .andExpect(jsonPath("$.resumo.lucroRealizado").value(492.6))
                .andExpect(jsonPath("$.transacoes.totalElementos").value(2))
                .andExpect(jsonPath("$.transacoes.conteudo[0].tipo").value("VENDA"))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.precoMedioPago").value(35.05))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.custoDaVenda").value(1752.5))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.valorRecebido").value(2245.1))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.lucro").value(492.6))
                .andExpect(jsonPath("$.transacoes.conteudo[1].tipo").value("COMPRA"))
                .andExpect(jsonPath("$.transacoes.conteudo[1].venda").doesNotExist());
    }

    @Test
    void devePassarOsFiltrosDoHistoricoParaOServico() throws Exception {
        when(extratoService.extrato(
                USUARIO_ID, "PETR4", TipoTransacao.VENDA, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 1, 5))
                .thenReturn(extrato());

        mockMvc.perform(get("/carteira/transacoes")
                        .param("ticker", "PETR4")
                        .param("tipo", "VENDA")
                        .param("de", "2026-11-01")
                        .param("ate", "2026-11-30")
                        .param("pagina", "1")
                        .param("tamanho", "5")
                        .principal(USUARIO))
                .andExpect(status().isOk());

        verify(extratoService).extrato(
                USUARIO_ID, "PETR4", TipoTransacao.VENDA, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 1, 5);
    }

    @Test
    void deveRecusarTipoOuDataInvalidosNoHistorico() throws Exception {
        mockMvc.perform(get("/carteira/transacoes").param("tipo", "TROCA").principal(USUARIO))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/carteira/transacoes").param("de", "01/11/2026").principal(USUARIO))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(extratoService);
    }

    @Test
    void deveRetornar400QuandoOFiltroDoHistoricoEInvalido() throws Exception {
        when(extratoService.extrato(eq(USUARIO_ID), any(), any(), any(), any(), eq(0), eq(20)))
                .thenThrow(new ParametroInvalidoException("A data inicial ('de') não pode ser posterior à data final ('ate')."));

        mockMvc.perform(get("/carteira/transacoes").principal(USUARIO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveDevolverOImpostoEstimadoDoAnoAtualPorPadrao() throws Exception {
        when(impostoService.apurar(USUARIO_ID, null)).thenReturn(imposto());

        mockMvc.perform(get("/carteira/impostos").principal(USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2026))
                .andExpect(jsonPath("$.impostoTotalNoAno").value(750.0))
                .andExpect(jsonPath("$.aviso").value("Estimativa educativa."))
                .andExpect(jsonPath("$.meses[0].mes").value("2026-02"))
                .andExpect(jsonPath("$.meses[0].acoes.totalVendas").value(25000.0))
                .andExpect(jsonPath("$.meses[0].acoes.isento").value(false))
                .andExpect(jsonPath("$.meses[0].acoes.aliquotaPercentual").value(15))
                .andExpect(jsonPath("$.meses[0].acoes.imposto").value(750.0))
                .andExpect(jsonPath("$.meses[0].fiis.limiteDeIsencao").doesNotExist())
                .andExpect(jsonPath("$.meses[0].possiveisDayTrades[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.meses[0].possiveisDayTrades[0].data").value("2026-02-10"));
    }

    @Test
    void devePassarOAnoInformadoParaOServicoDeImposto() throws Exception {
        when(impostoService.apurar(USUARIO_ID, 2025)).thenReturn(imposto());

        mockMvc.perform(get("/carteira/impostos").param("ano", "2025").principal(USUARIO))
                .andExpect(status().isOk());

        verify(impostoService).apurar(USUARIO_ID, 2025);
    }

    @Test
    void deveRetornar400QuandoOAnoNaoEUmNumeroOuEstaForaDoIntervalo() throws Exception {
        mockMvc.perform(get("/carteira/impostos").param("ano", "abc").principal(USUARIO))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(impostoService);

        when(impostoService.apurar(USUARIO_ID, 1999))
                .thenThrow(new ParametroInvalidoException("O parâmetro 'ano' deve estar entre 2000 e 2026."));

        mockMvc.perform(get("/carteira/impostos").param("ano", "1999").principal(USUARIO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    private ExtratoResponse extrato() {
        LinhaDoExtratoResponse venda = new LinhaDoExtratoResponse(
                3L, "PETR4", "Petrobras PN", TipoAtivo.ACAO, TipoTransacao.VENDA, 50,
                new BigDecimal("45.0000"), new BigDecimal("4.9000"), new BigDecimal("2245.1000"),
                LocalDate.of(2026, 11, 3),
                new DetalheDaVendaResponse(
                        new BigDecimal("35.0500"), new BigDecimal("1752.5000"), new BigDecimal("2245.1000"),
                        new BigDecimal("492.6000"), new BigDecimal("28.1084")));
        LinhaDoExtratoResponse compra = new LinhaDoExtratoResponse(
                1L, "PETR4", "Petrobras PN", TipoAtivo.ACAO, TipoTransacao.COMPRA, 100,
                new BigDecimal("30.0000"), new BigDecimal("5.0000"), new BigDecimal("3005.0000"),
                LocalDate.of(2026, 11, 1), null);
        return new ExtratoResponse(
                new ResumoDoExtratoResponse(
                        1, 1, new BigDecimal("3005.0000"), new BigDecimal("2245.1000"), new BigDecimal("1752.5000"),
                        new BigDecimal("492.6000"), new BigDecimal("9.9000")),
                new PaginaResponse<>(List.of(venda, compra), 0, 20, 2, 1));
    }

    private ImpostoAnualResponse imposto() {
        ModalidadeDoImpostoResponse acoes = new ModalidadeDoImpostoResponse(
                new BigDecimal("25000.0000"), new BigDecimal("5000.0000"), false, new BigDecimal("20000.0000"),
                new BigDecimal("15"), new BigDecimal("0.0000"), new BigDecimal("5000.0000"),
                new BigDecimal("750.0000"), new BigDecimal("0.0000"));
        ModalidadeDoImpostoResponse fiis = new ModalidadeDoImpostoResponse(
                new BigDecimal("0.0000"), new BigDecimal("0.0000"), false, null,
                new BigDecimal("20"), new BigDecimal("0.0000"), new BigDecimal("0.0000"),
                new BigDecimal("0.0000"), new BigDecimal("0.0000"));
        return new ImpostoAnualResponse(
                2026,
                new BigDecimal("750.0000"),
                List.of(new ImpostoMensalResponse(
                        "2026-02", acoes, fiis, new BigDecimal("750.0000"),
                        List.of(new PossivelDayTradeResponse("PETR4", LocalDate.of(2026, 2, 10))))),
                "Estimativa educativa.");
    }

    private PosicaoResponse posicaoResponse() {
        return new PosicaoResponse(
                "PETR4", "Petrobras PN", TipoAtivo.ACAO, 100,
                new BigDecimal("10.0000"), new BigDecimal("1000.0000"), new BigDecimal("12.0000"),
                new BigDecimal("1200.0000"), new BigDecimal("200.0000"), new BigDecimal("20.0000"),
                new BigDecimal("0.0000"), false);
    }

    @Test
    void deveCorrigirATransacao() throws Exception {
        TransacaoRequest esperado = new TransacaoRequest(
                "PETR4", TipoTransacao.COMPRA, 100L, new BigDecimal("38.52"), new BigDecimal("4.90"),
                LocalDate.of(2026, 11, 20));
        when(transacaoService.corrigir(USUARIO_ID, 10L, esperado)).thenReturn(new TransacaoResponse(
                10L, "PETR4", TipoTransacao.COMPRA, 100, new BigDecimal("38.5200"), new BigDecimal("4.9000"),
                LocalDate.of(2026, 11, 20),
                new PosicaoAtualResponse(100, new BigDecimal("38.5690"), new BigDecimal("0.0000"))));

        mockMvc.perform(put("/carteira/transacoes/10")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSACAO_VALIDA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(38.569));
    }

    @Test
    void deveValidarOsCamposAoCorrigir() throws Exception {
        mockMvc.perform(put("/carteira/transacoes/10")
                        .principal(USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticker\":\"PETR4\",\"quantidade\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"));

        verifyNoInteractions(transacaoService);
    }

    @Test
    void deveExcluirATransacao() throws Exception {
        mockMvc.perform(delete("/carteira/transacoes/10").principal(USUARIO)).andExpect(status().isNoContent());

        verify(transacaoService).excluir(USUARIO_ID, 10L);
    }

    @Test
    void deveDevolver404AoExcluirTransacaoInexistente() throws Exception {
        doThrow(new TransacaoNaoEncontradaException(10L)).when(transacaoService).excluir(USUARIO_ID, 10L);

        mockMvc.perform(delete("/carteira/transacoes/10").principal(USUARIO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TRANSACAO_NAO_ENCONTRADA"));
    }
}
