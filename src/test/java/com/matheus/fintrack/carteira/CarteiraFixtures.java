package com.matheus.fintrack.carteira;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.model.ResultadoPosicao;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.shared.EscalaMonetaria;

public final class CarteiraFixtures {

    public static final Long USUARIO_ID = 7L;

    private CarteiraFixtures() {
    }

    public static Transacao compra(Ativo ativo, long quantidade, String preco, String data) {
        return transacao(TipoTransacao.COMPRA, ativo, quantidade, preco, "0", data);
    }

    public static Transacao compra(Ativo ativo, long quantidade, String preco, String taxas, String data) {
        return transacao(TipoTransacao.COMPRA, ativo, quantidade, preco, taxas, data);
    }

    public static Transacao venda(Ativo ativo, long quantidade, String preco, String data) {
        return transacao(TipoTransacao.VENDA, ativo, quantidade, preco, "0", data);
    }

    public static Transacao venda(Ativo ativo, long quantidade, String preco, String taxas, String data) {
        return transacao(TipoTransacao.VENDA, ativo, quantidade, preco, taxas, data);
    }

    public static PosicaoCarteira posicao(Ativo ativo, long quantidade, String precoMedio, String lucroRealizado) {
        PosicaoCarteira posicao = new PosicaoCarteira(USUARIO_ID, ativo);
        posicao.atualizar(new ResultadoPosicao(
                quantidade,
                EscalaMonetaria.preco(new BigDecimal(precoMedio)),
                EscalaMonetaria.preco(new BigDecimal(lucroRealizado))));
        return posicao;
    }

    public static CotacaoResponse cotacao(String ticker, TipoAtivo tipo, String preco) {
        return cotacao(ticker, tipo, preco, false);
    }

    public static CotacaoResponse cotacao(String ticker, TipoAtivo tipo, String preco, boolean desatualizada) {
        Instant cotadoEm = Instant.parse("2026-11-23T13:00:00Z");
        return new CotacaoResponse(
                ticker,
                "Nome de " + ticker,
                tipo,
                new BigDecimal(preco),
                new BigDecimal("0.5000"),
                1_000L,
                cotadoEm,
                cotadoEm.plusSeconds(30),
                "brapi",
                desatualizada);
    }

    private static Transacao transacao(
            TipoTransacao tipo, Ativo ativo, long quantidade, String preco, String taxas, String data) {
        return new Transacao(
                USUARIO_ID,
                ativo,
                tipo,
                quantidade,
                EscalaMonetaria.preco(new BigDecimal(preco)),
                EscalaMonetaria.preco(new BigDecimal(taxas)),
                LocalDate.parse(data),
                Instant.parse("2026-11-23T13:00:00Z"));
    }
}
