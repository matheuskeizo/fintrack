package com.matheus.fintrack.cotacao.provider;

import java.util.List;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;

/** Fonte de fechamentos diários (gráfico do painel). Separada do CotacaoProvider: outro endpoint, outra cota, outro disjuntor. */
public interface SerieHistoricaProvider {

    String nome();

    List<FechamentoDiario> buscarFechamentos(String simbolo, int dias);
}
