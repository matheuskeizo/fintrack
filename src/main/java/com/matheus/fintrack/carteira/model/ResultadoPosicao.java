package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;

public record ResultadoPosicao(long quantidade, BigDecimal precoMedio, BigDecimal lucroRealizado) {
}
