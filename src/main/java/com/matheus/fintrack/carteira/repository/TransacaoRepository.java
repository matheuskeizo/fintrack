package com.matheus.fintrack.carteira.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.matheus.fintrack.carteira.model.Transacao;

public interface TransacaoRepository extends JpaRepository<Transacao, Long> {

    @EntityGraph(attributePaths = "ativo")
    List<Transacao> findByUsuarioIdAndAtivoIdOrderByIdAsc(Long usuarioId, Long ativoId);

    @EntityGraph(attributePaths = "ativo")
    List<Transacao> findByUsuarioIdOrderByIdAsc(Long usuarioId);
}
