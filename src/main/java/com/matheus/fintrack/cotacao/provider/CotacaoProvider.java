package com.matheus.fintrack.cotacao.provider;

import com.matheus.fintrack.ativo.model.TipoAtivo;

public interface CotacaoProvider {

    String nome();

    boolean suporta(TipoAtivo tipo);

    CotacaoExterna buscar(String simbolo);
}
