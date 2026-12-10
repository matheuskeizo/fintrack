package com.matheus.fintrack.cotacao.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Fechamento de um ativo em um dia de pregão. O volume pode ser nulo: o provedor nem sempre informa e o ponto de hoje ainda não tem. */
public record FechamentoDiario(LocalDate data, BigDecimal fechamento, Long volume) {

    public FechamentoDiario {
        if (data == null || fechamento == null) {
            throw new IllegalArgumentException("O fechamento precisa de data e de preço.");
        }
    }
}
