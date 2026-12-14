package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

public record ImpostoDoMes(
        YearMonth mes,
        ApuracaoDaModalidade acoes,
        ApuracaoDaModalidade fiis,
        BigDecimal impostoTotal,
        List<PossivelDayTrade> possiveisDayTrades) {
}
