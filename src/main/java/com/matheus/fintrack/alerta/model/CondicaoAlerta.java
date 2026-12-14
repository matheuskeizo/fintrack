package com.matheus.fintrack.alerta.model;

import java.math.BigDecimal;

public enum CondicaoAlerta {
    ACIMA,
    ABAIXO;

    public boolean satisfeita(BigDecimal preco, BigDecimal valorAlvo) {
        int comparacao = preco.compareTo(valorAlvo);
        return this == ACIMA ? comparacao >= 0 : comparacao <= 0;
    }
}
