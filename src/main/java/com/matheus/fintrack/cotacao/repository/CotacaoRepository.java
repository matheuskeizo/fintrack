package com.matheus.fintrack.cotacao.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.matheus.fintrack.cotacao.model.Cotacao;

public interface CotacaoRepository extends JpaRepository<Cotacao, Long> {

    @EntityGraph(attributePaths = "ativo")
    Optional<Cotacao> findFirstByAtivoTickerOrderByCotadoEmDesc(String ticker);

    @EntityGraph(attributePaths = "ativo")
    Optional<Cotacao> findFirstByAtivoTickerAndCotadoEmLessThanEqualOrderByCotadoEmDesc(String ticker, Instant limite);

    @EntityGraph(attributePaths = "ativo")
    Optional<Cotacao> findFirstByAtivoTickerAndCotadoEmGreaterThanEqualOrderByCotadoEmAsc(String ticker, Instant limite);

    @EntityGraph(attributePaths = "ativo")
    Optional<Cotacao> findByAtivoIdAndCotadoEmAndFonte(Long ativoId, Instant cotadoEm, String fonte);

    @EntityGraph(attributePaths = "ativo")
    @Query("""
            select c from Cotacao c
            where c.ativo.ticker = :ticker and c.cotadoEm >= :inicio and c.cotadoEm < :fim""")
    Page<Cotacao> buscarHistorico(
            @Param("ticker") String ticker,
            @Param("inicio") Instant inicio,
            @Param("fim") Instant fim,
            Pageable pageable);
}
