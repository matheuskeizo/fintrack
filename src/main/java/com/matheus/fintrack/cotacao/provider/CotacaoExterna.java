package com.matheus.fintrack.cotacao.provider;

import java.math.BigDecimal;
import java.time.Instant;

import com.matheus.fintrack.shared.EscalaMonetaria;

public record CotacaoExterna(
        String nome,
        BigDecimal preco,
        BigDecimal variacaoPercentual,
        Long volume,
        Instant cotadoEm,
        String fonte) {

    public CotacaoExterna {
        preco = EscalaMonetaria.preco(preco);
        variacaoPercentual = EscalaMonetaria.percentual(variacaoPercentual);
    }
}
