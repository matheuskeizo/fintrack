package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import com.jayway.jsonpath.JsonPath;

class CarteiraApiIT extends IntegracaoBase {

    @Test
    void deveAcompanharAPosicaoDeCompraEVendaComLucroRealizadoENaoRealizado() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        PROVEDORES.awesomeApiRetornaDolar("5.0000", agora());
        String token = cadastrarEEntrar(emailUnico());

        registrar(token, "PETR4", "COMPRA", 100, "30.00", hoje().minusDays(5))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.posicaoAposTransacao.quantidade").value(100))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(30.0));

        registrar(token, "PETR4", "COMPRA", 100, "40.00", hoje().minusDays(4))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.posicaoAposTransacao.quantidade").value(200))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(35.0));

        registrar(token, "PETR4", "VENDA", 50, "45.00", hoje().minusDays(2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.posicaoAposTransacao.quantidade").value(150))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(35.0))
                .andExpect(jsonPath("$.posicaoAposTransacao.lucroRealizado").value(500.0));

        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$.conteudo[0].quantidade").value(150))
                .andExpect(jsonPath("$.conteudo[0].precoMedio").value(35.0))
                .andExpect(jsonPath("$.conteudo[0].custoTotal").value(5250.0))
                .andExpect(jsonPath("$.conteudo[0].precoAtual").value(40.0))
                .andExpect(jsonPath("$.conteudo[0].valorAtual").value(6000.0))
                .andExpect(jsonPath("$.conteudo[0].lucroNaoRealizado").value(750.0))
                .andExpect(jsonPath("$.conteudo[0].lucroNaoRealizadoPercentual").value(14.2857))
                .andExpect(jsonPath("$.conteudo[0].lucroRealizado").value(500.0))
                .andExpect(jsonPath("$.conteudo[0].cotacaoDesatualizada").value(false));

        mvc.perform(get("/carteira/resumo").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoesAbertas").value(1))
                .andExpect(jsonPath("$.posicoesSemCotacao").value(0))
                .andExpect(jsonPath("$.cotacoesDesatualizadas").value(false))
                .andExpect(jsonPath("$.emReais.totalInvestido").value(5250.0))
                .andExpect(jsonPath("$.emReais.valorAtual").value(6000.0))
                .andExpect(jsonPath("$.emReais.lucroNaoRealizado").value(750.0))
                .andExpect(jsonPath("$.emReais.lucroRealizado").value(500.0))
                .andExpect(jsonPath("$.emReais.lucroTotal").value(1250.0))
                .andExpect(jsonPath("$.cotacaoDolar").value(5.0))
                .andExpect(jsonPath("$.emDolares.totalInvestido").value(1050.0))
                .andExpect(jsonPath("$.emDolares.valorAtual").value(1200.0))
                .andExpect(jsonPath("$.emDolares.lucroTotal").value(250.0));

        assertThat(contar("SELECT count(*) FROM transacao")).isEqualTo(3);
    }

    @Test
    void deveRecusarVendaAcimaDaPosicaoSemGravarNada() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String token = cadastrarEEntrar(emailUnico());
        registrar(token, "PETR4", "COMPRA", 10, "30.00", hoje().minusDays(3)).andExpect(status().isCreated());

        registrar(token, "PETR4", "VENDA", 20, "35.00", hoje().minusDays(1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("VENDA_ACIMA_DA_POSICAO"));

        assertThat(contar("SELECT count(*) FROM transacao")).isEqualTo(1);
    }

    @Test
    void deveRecusarTransacaoComDataFutura() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String token = cadastrarEEntrar(emailUnico());

        registrar(token, "PETR4", "COMPRA", 10, "30.00", hoje().plusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));

        assertThat(contar("SELECT count(*) FROM transacao")).isZero();
    }

    @Test
    void deveManterACarteiraDeCadaUsuarioIsolada() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String tokenDaAna = cadastrarEEntrar(emailUnico());
        String tokenDoBruno = cadastrarEEntrar(emailUnico());

        registrar(tokenDaAna, "PETR4", "COMPRA", 10, "30.00", hoje().minusDays(1)).andExpect(status().isCreated());

        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(tokenDaAna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(tokenDoBruno)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void deveRecusarMoedaNaCarteira() throws Exception {
        String token = cadastrarEEntrar(emailUnico());

        registrar(token, "USD-BRL", "COMPRA", 10, "5.00", hoje().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void deveMostrarOHistoricoComLucroPorVendaEOImpostoDoMes() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String token = cadastrarEEntrar(emailUnico());
        registrar(token, "PETR4", "COMPRA", 1000, "20.00", "10.00", LocalDate.of(2025, 3, 3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taxas").value(10.0))
                .andExpect(jsonPath("$.posicaoAposTransacao.precoMedio").value(20.01));
        registrar(token, "PETR4", "VENDA", 1000, "25.00", "10.00", LocalDate.of(2025, 3, 20))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.posicaoAposTransacao.lucroRealizado").value(4980.0));

        mvc.perform(get("/carteira/transacoes").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.compras").value(1))
                .andExpect(jsonPath("$.resumo.vendas").value(1))
                .andExpect(jsonPath("$.resumo.totalComprado").value(20010.0))
                .andExpect(jsonPath("$.resumo.totalVendido").value(24990.0))
                .andExpect(jsonPath("$.resumo.custoDasVendas").value(20010.0))
                .andExpect(jsonPath("$.resumo.lucroRealizado").value(4980.0))
                .andExpect(jsonPath("$.resumo.totalTaxas").value(20.0))
                .andExpect(jsonPath("$.transacoes.totalElementos").value(2))
                .andExpect(jsonPath("$.transacoes.conteudo[0].tipo").value("VENDA"))
                .andExpect(jsonPath("$.transacoes.conteudo[0].data").value("2025-03-20"))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.precoMedioPago").value(20.01))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.custoDaVenda").value(20010.0))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.valorRecebido").value(24990.0))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.lucro").value(4980.0))
                .andExpect(jsonPath("$.transacoes.conteudo[0].venda.lucroPercentual").value(24.8876))
                .andExpect(jsonPath("$.transacoes.conteudo[1].tipo").value("COMPRA"))
                .andExpect(jsonPath("$.transacoes.conteudo[1].valorTotal").value(20010.0));

        mvc.perform(get("/carteira/transacoes")
                        .param("tipo", "COMPRA")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.totalElementos").value(1))
                .andExpect(jsonPath("$.resumo.vendas").value(0));

        mvc.perform(get("/carteira/impostos")
                        .param("ano", "2025")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2025))
                .andExpect(jsonPath("$.impostoTotalNoAno").value(747.0))
                .andExpect(jsonPath("$.meses.length()").value(1))
                .andExpect(jsonPath("$.meses[0].mes").value("2025-03"))
                .andExpect(jsonPath("$.meses[0].acoes.totalVendas").value(25000.0))
                .andExpect(jsonPath("$.meses[0].acoes.lucro").value(4980.0))
                .andExpect(jsonPath("$.meses[0].acoes.isento").value(false))
                .andExpect(jsonPath("$.meses[0].acoes.imposto").value(747.0))
                .andExpect(jsonPath("$.meses[0].fiis.imposto").value(0.0))
                .andExpect(jsonPath("$.meses[0].possiveisDayTrades.length()").value(0))
                .andExpect(jsonPath("$.aviso").isNotEmpty());
    }

    @Test
    void deveExigirLoginENaoMisturarOHistoricoDeUsuariosDiferentes() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String tokenDaAna = cadastrarEEntrar(emailUnico());
        String tokenDoBruno = cadastrarEEntrar(emailUnico());
        registrar(tokenDaAna, "PETR4", "COMPRA", 10, "30.00", hoje().minusDays(1)).andExpect(status().isCreated());

        mvc.perform(get("/carteira/transacoes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/carteira/impostos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/carteira/transacoes").header(HttpHeaders.AUTHORIZATION, bearer(tokenDoBruno)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.totalElementos").value(0));
        mvc.perform(get("/carteira/transacoes").header(HttpHeaders.AUTHORIZATION, bearer(tokenDaAna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transacoes.totalElementos").value(1));
    }

    @Test
    void deveRecusarFiltrosInvalidosNoHistoricoEAnoForaDoIntervalo() throws Exception {
        String token = cadastrarEEntrar(emailUnico());

        mvc.perform(get("/carteira/transacoes")
                        .param("de", "2026-11-10")
                        .param("ate", "2026-11-01")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
        mvc.perform(get("/carteira/transacoes")
                        .param("ticker", "XYZ")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("TICKER_INVALIDO"));
        mvc.perform(get("/carteira/impostos")
                        .param("ano", "1999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    private ResultActions registrar(
            String token, String ticker, String tipo, int quantidade, String preco, LocalDate data) throws Exception {
        return registrar(token, ticker, tipo, quantidade, preco, "0", data);
    }

    private ResultActions registrar(
            String token, String ticker, String tipo, int quantidade, String preco, String taxas, LocalDate data)
            throws Exception {
        return mvc.perform(post("/carteira/transacoes")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticker":"%s","tipo":"%s","quantidade":%d,"preco":%s,"taxas":%s,"data":"%s"}
                        """.formatted(ticker, tipo, quantidade, preco, taxas, data)));
    }

    @Test
    void deveCorrigirEExcluirTransacoesRecalculandoAPosicao() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String token = cadastrarEEntrar(emailUnico());
        long compra = idDa(registrar(token, "PETR4", "COMPRA", 1000, "30.00", hoje().minusDays(5)));
        long venda = idDa(registrar(token, "PETR4", "VENDA", 50, "35.00", hoje().minusDays(2)));

        corrigir(token, compra, "PETR4", "COMPRA", 100, "30.00", hoje().minusDays(5))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicaoAposTransacao.quantidade").value(50))
                .andExpect(jsonPath("$.posicaoAposTransacao.lucroRealizado").value(250.0));

        excluir(token, venda).andExpect(status().isNoContent());
        assertThat(contar("SELECT quantidade FROM posicao_carteira")).isEqualTo(100);
        assertThat(contar("SELECT lucro_realizado::bigint FROM posicao_carteira")).isZero();

        excluir(token, compra).andExpect(status().isNoContent());
        excluir(token, compra).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TRANSACAO_NAO_ENCONTRADA"));
        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void naoDeveCorrigirNemExcluirCompraQueUmaVendaPrecisa() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String token = cadastrarEEntrar(emailUnico());
        long compra = idDa(registrar(token, "PETR4", "COMPRA", 100, "30.00", hoje().minusDays(5)));
        registrar(token, "PETR4", "VENDA", 50, "35.00", hoje().minusDays(2)).andExpect(status().isCreated());

        excluir(token, compra).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("VENDA_ACIMA_DA_POSICAO"));
        corrigir(token, compra, "PETR4", "COMPRA", 10, "30.00", hoje().minusDays(5))
                .andExpect(status().isUnprocessableEntity());

        assertThat(contar("SELECT count(*) FROM transacao")).isEqualTo(2);
        assertThat(contar("SELECT quantidade FROM transacao WHERE id = " + compra)).isEqualTo(100);
        assertThat(contar("SELECT quantidade FROM posicao_carteira")).isEqualTo(50);
    }

    @Test
    void naoDeveMexerNaTransacaoDeOutroUsuario() throws Exception {
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());
        String tokenDaAna = cadastrarEEntrar(emailUnico());
        String tokenDoBruno = cadastrarEEntrar(emailUnico());
        long daAna = idDa(registrar(tokenDaAna, "PETR4", "COMPRA", 10, "30.00", hoje().minusDays(1)));
        // o Bruno também tem posição no mesmo ativo: não pode servir de atalho
        registrar(tokenDoBruno, "PETR4", "COMPRA", 5, "30.00", hoje().minusDays(1)).andExpect(status().isCreated());

        excluir(tokenDoBruno, daAna).andExpect(status().isNotFound());
        corrigir(tokenDoBruno, daAna, "PETR4", "COMPRA", 1, "1.00", hoje().minusDays(1)).andExpect(status().isNotFound());
        mvc.perform(delete("/carteira/transacoes/" + daAna)).andExpect(status().isUnauthorized());

        assertThat(contar("SELECT quantidade FROM transacao WHERE id = " + daAna)).isEqualTo(10);
    }

    private long idDa(ResultActions registro) throws Exception {
        String corpo = registro.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(corpo, "$.id").longValue();
    }

    private ResultActions excluir(String token, long id) throws Exception {
        return mvc.perform(delete("/carteira/transacoes/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private ResultActions corrigir(
            String token, long id, String ticker, String tipo, int quantidade, String preco, LocalDate data) throws Exception {
        return mvc.perform(put("/carteira/transacoes/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticker":"%s","tipo":"%s","quantidade":%d,"preco":%s,"taxas":0,"data":"%s"}
                        """.formatted(ticker, tipo, quantidade, preco, data)));
    }
}
