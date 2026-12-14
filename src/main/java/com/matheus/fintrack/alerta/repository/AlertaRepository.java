package com.matheus.fintrack.alerta.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.matheus.fintrack.alerta.model.Alerta;

public interface AlertaRepository extends JpaRepository<Alerta, Long> {

    @EntityGraph(attributePaths = "ativo")
    Page<Alerta> findByUsuarioId(Long usuarioId, Pageable pageable);

    @EntityGraph(attributePaths = "ativo")
    List<Alerta> findByAtivaTrueAndIdGreaterThanOrderByIdAsc(Long ultimoId, Pageable limite);

    long countByUsuarioIdAndAtivaTrue(Long usuarioId);

    @Transactional
    long deleteByIdAndUsuarioId(Long id, Long usuarioId);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
            update Alerta a
            set a.ativa = false, a.disparadoEm = :disparadoEm, a.precoNoDisparo = :preco
            where a.id = :id and a.ativa = true""")
    int registrarDisparo(
            @Param("id") Long id,
            @Param("disparadoEm") Instant disparadoEm,
            @Param("preco") BigDecimal preco);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
            update Alerta a
            set a.ativa = true, a.disparadoEm = null, a.precoNoDisparo = null
            where a.id = :id""")
    int reativar(@Param("id") Long id);
}
