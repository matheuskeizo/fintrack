package com.matheus.fintrack.shared.excecao;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class VendaAcimaDaPosicaoException extends RuntimeException {

    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public VendaAcimaDaPosicaoException(String ticker, LocalDate data, long posicao, long vendida) {
        super("Venda de %d unidades de %s em %s excede a posição de %d unidades nessa data."
                .formatted(vendida, ticker, FORMATO.format(data), posicao));
    }
}
