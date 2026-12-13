package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;

import com.matheus.fintrack.ativo.model.Ativo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "posicao_carteira")
public class PosicaoCarteira {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ativo_id", nullable = false)
    private Ativo ativo;

    @Column(nullable = false)
    private long quantidade;

    @Column(name = "preco_medio", nullable = false, precision = 19, scale = 4)
    private BigDecimal precoMedio;

    @Column(name = "lucro_realizado", nullable = false, precision = 19, scale = 4)
    private BigDecimal lucroRealizado;

    protected PosicaoCarteira() {
    }

    public PosicaoCarteira(Long usuarioId, Ativo ativo) {
        this.usuarioId = usuarioId;
        this.ativo = ativo;
        this.quantidade = 0;
        this.precoMedio = BigDecimal.ZERO;
        this.lucroRealizado = BigDecimal.ZERO;
    }

    public void atualizar(ResultadoPosicao resultado) {
        this.quantidade = resultado.quantidade();
        this.precoMedio = resultado.precoMedio();
        this.lucroRealizado = resultado.lucroRealizado();
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public Ativo getAtivo() {
        return ativo;
    }

    public long getQuantidade() {
        return quantidade;
    }

    public BigDecimal getPrecoMedio() {
        return precoMedio;
    }

    public BigDecimal getLucroRealizado() {
        return lucroRealizado;
    }
}
