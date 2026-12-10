package com.matheus.fintrack.cotacao;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;

public final class CotacaoFixtures {

    private CotacaoFixtures() {
    }

    public static Ativo ativo(String ticker, TipoAtivo tipo) {
        Ativo ativo = new Ativo(ticker, "Nome de " + ticker, tipo);
        ReflectionTestUtils.setField(ativo, "id", 1L);
        return ativo;
    }

    public static CotacaoExterna externa(String nome, String preco, Instant cotadoEm, String fonte) {
        return new CotacaoExterna(nome, new BigDecimal(preco), new BigDecimal("0.50"), 1_000L, cotadoEm, fonte);
    }

    public static Cotacao cotacao(Ativo ativo, String preco, Instant cotadoEm, String fonte) {
        return new Cotacao(ativo, externa(ativo.getNome(), preco, cotadoEm, fonte), cotadoEm.plusSeconds(60));
    }
}
