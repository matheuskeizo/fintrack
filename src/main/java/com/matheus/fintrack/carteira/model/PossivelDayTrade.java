package com.matheus.fintrack.carteira.model;

import java.time.LocalDate;

/** Compra e venda do mesmo ativo no mesmo dia (possível day trade). */
public record PossivelDayTrade(String ticker, LocalDate data) {
}
