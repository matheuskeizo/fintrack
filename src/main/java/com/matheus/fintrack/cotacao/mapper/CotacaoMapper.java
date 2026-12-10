package com.matheus.fintrack.cotacao.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.model.Cotacao;

@Mapper(componentModel = "spring")
public interface CotacaoMapper {

    @Mapping(target = "ticker", source = "ativo.ticker")
    @Mapping(target = "nome", source = "ativo.nome")
    @Mapping(target = "tipo", source = "ativo.tipo")
    @Mapping(target = "desatualizada", constant = "false")
    CotacaoResponse paraResponse(Cotacao cotacao);
}
