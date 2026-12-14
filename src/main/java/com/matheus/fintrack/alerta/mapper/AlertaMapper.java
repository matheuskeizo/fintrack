package com.matheus.fintrack.alerta.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.model.Alerta;

@Mapper(componentModel = "spring")
public interface AlertaMapper {

    @Mapping(target = "ticker", source = "ativo.ticker")
    AlertaResponse paraResponse(Alerta alerta);
}
