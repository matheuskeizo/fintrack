package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;

public record VendaApurada(
        Transacao venda,
        BigDecimal precoMedioPago,
        BigDecimal custoDaVenda,
        BigDecimal valorBruto,
        BigDecimal valorLiquido,
        BigDecimal lucro) {
}
