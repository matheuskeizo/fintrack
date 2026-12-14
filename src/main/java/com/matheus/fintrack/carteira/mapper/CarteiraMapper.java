package com.matheus.fintrack.carteira.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.matheus.fintrack.carteira.dto.PosicaoAtualResponse;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.model.Transacao;

@Mapper(componentModel = "spring")
public interface CarteiraMapper {

    @Mapping(target = "id", source = "transacao.id")
    @Mapping(target = "ticker", source = "transacao.ativo.ticker")
    @Mapping(target = "tipo", source = "transacao.tipo")
    @Mapping(target = "quantidade", source = "transacao.quantidade")
    @Mapping(target = "preco", source = "transacao.preco")
    @Mapping(target = "taxas", source = "transacao.taxas")
    @Mapping(target = "data", source = "transacao.data")
    @Mapping(target = "posicaoAposTransacao", source = "posicao")
    TransacaoResponse paraResponse(Transacao transacao, PosicaoCarteira posicao);

    PosicaoAtualResponse paraPosicaoAtual(PosicaoCarteira posicao);
}
