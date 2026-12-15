package com.matheus.fintrack.painel.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.shared.EscalaMonetaria;

// histórico do provedor + preço atual como último ponto
public final class SerieDoPainel {

    private SerieDoPainel() {
    }

    // o histórico termina no último pregão fechado; o ponto do dia da cotação vira o preço atual
    // (sem volume, que ainda não fechou). Se o histórico já é mais novo que a cotação, volta como está.
    public static List<FechamentoDiario> compor(List<FechamentoDiario> historico, LocalDate diaDaCotacao, BigDecimal precoAtual) {
        if (!historico.isEmpty() && historico.getLast().data().isAfter(diaDaCotacao)) {
            return List.copyOf(historico);
        }
        List<FechamentoDiario> serie = new ArrayList<>();
        for (FechamentoDiario fechamento : historico) {
            if (fechamento.data().isBefore(diaDaCotacao)) {
                serie.add(fechamento);
            }
        }
        serie.add(new FechamentoDiario(diaDaCotacao, EscalaMonetaria.preco(precoAtual), null));
        return List.copyOf(serie);
    }
}
