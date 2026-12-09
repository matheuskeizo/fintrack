package com.matheus.fintrack.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class EscalaMonetaria {

    public static final int CASAS_PRECO = 4;
    public static final int CASAS_PERCENTUAL = 4;
    public static final RoundingMode ARREDONDAMENTO = RoundingMode.HALF_UP;

    private EscalaMonetaria() {
    }

    public static BigDecimal preco(BigDecimal valor) {
        return ajustar(valor, CASAS_PRECO);
    }

    public static BigDecimal percentual(BigDecimal valor) {
        return ajustar(valor, CASAS_PERCENTUAL);
    }

    private static BigDecimal ajustar(BigDecimal valor, int casas) {
        return valor == null ? null : valor.setScale(casas, ARREDONDAMENTO);
    }
}
