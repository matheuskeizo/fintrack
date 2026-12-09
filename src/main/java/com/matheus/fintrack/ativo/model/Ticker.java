package com.matheus.fintrack.ativo.model;

import java.util.Locale;
import java.util.regex.Pattern;

import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

public record Ticker(String valor) {

    private static final Pattern FORMATO_B3 = Pattern.compile("[A-Z][A-Z0-9]{3}[0-9]{1,2}");
    private static final String SUFIXO_FII = "11";

    public Ticker {
        valor = normalizar(valor);
        if (!FORMATO_B3.matcher(valor).matches()) {
            throw new TickerInvalidoException(valor);
        }
    }

    public TipoAtivo tipo() {
        return valor.endsWith(SUFIXO_FII) ? TipoAtivo.FII : TipoAtivo.ACAO;
    }

    private static String normalizar(String bruto) {
        return bruto == null ? "" : bruto.strip().toUpperCase(Locale.ROOT);
    }
}
