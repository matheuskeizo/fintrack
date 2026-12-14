package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;

public record ApuracaoDaModalidade(
        BigDecimal totalVendas,
        BigDecimal lucro,
        boolean isento,
        BigDecimal limiteDeIsencao,
        BigDecimal aliquotaPercentual,
        BigDecimal prejuizoCompensado,
        BigDecimal baseDeCalculo,
        BigDecimal imposto,
        BigDecimal prejuizoAcumulado) {
}
