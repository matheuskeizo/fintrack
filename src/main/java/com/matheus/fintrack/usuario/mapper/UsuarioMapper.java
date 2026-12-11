package com.matheus.fintrack.usuario.mapper;

import org.mapstruct.Mapper;

import com.matheus.fintrack.usuario.dto.UsuarioResponse;
import com.matheus.fintrack.usuario.model.Usuario;

@Mapper(componentModel = "spring")
public interface UsuarioMapper {

    UsuarioResponse paraResponse(Usuario usuario);
}
