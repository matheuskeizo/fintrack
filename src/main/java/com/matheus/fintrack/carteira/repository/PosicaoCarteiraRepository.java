package com.matheus.fintrack.carteira.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.matheus.fintrack.carteira.model.PosicaoCarteira;

import jakarta.persistence.LockModeType;

public interface PosicaoCarteiraRepository extends JpaRepository<PosicaoCarteira, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PosicaoCarteira p where p.usuarioId = :usuarioId and p.ativo.id = :ativoId")
    Optional<PosicaoCarteira> buscarParaAtualizar(
            @Param("usuarioId") Long usuarioId, @Param("ativoId") Long ativoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from PosicaoCarteira p
            where p.usuarioId = :usuarioId
              and p.ativo.id = (select t.ativo.id from Transacao t where t.id = :transacaoId and t.usuarioId = :usuarioId)
            """)
    Optional<PosicaoCarteira> buscarDaTransacaoParaAtualizar(
            @Param("usuarioId") Long usuarioId, @Param("transacaoId") Long transacaoId);

    @EntityGraph(attributePaths = "ativo")
    Page<PosicaoCarteira> findByUsuarioIdAndQuantidadeGreaterThan(Long usuarioId, long quantidade, Pageable pageable);

    @EntityGraph(attributePaths = "ativo")
    List<PosicaoCarteira> findByUsuarioId(Long usuarioId);
}
