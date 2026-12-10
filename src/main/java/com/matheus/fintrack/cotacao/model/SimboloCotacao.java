package com.matheus.fintrack.cotacao.model;

import java.util.Locale;

import com.matheus.fintrack.ativo.model.Ticker;
import com.matheus.fintrack.ativo.model.TipoAtivo;

public record SimboloCotacao(String valor, TipoAtivo tipo) {

    private static final String PAR_DOLAR = "USD-BRL";
    private static final String APELIDO_DOLAR = "DOLAR";

    public static final SimboloCotacao DOLAR = new SimboloCotacao(PAR_DOLAR, TipoAtivo.MOEDA);

    public static SimboloCotacao de(String informado) {
        String normalizado = informado == null ? "" : informado.strip().toUpperCase(Locale.ROOT);
        if (normalizado.equals(PAR_DOLAR) || normalizado.equals(APELIDO_DOLAR)) {
            return DOLAR;
        }
        Ticker ticker = new Ticker(normalizado);
        return new SimboloCotacao(ticker.valor(), ticker.tipo());
    }
}
