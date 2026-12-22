package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.matheus.fintrack.ativo.model.Ativo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "transacao")
public class Transacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ativo_id", nullable = false)
    private Ativo ativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoTransacao tipo;

    @Column(nullable = false)
    private long quantidade;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal preco;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal taxas;

    @Column(nullable = false)
    private LocalDate data;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    protected Transacao() {
    }

    public Transacao(
            Long usuarioId,
            Ativo ativo,
            TipoTransacao tipo,
            long quantidade,
            BigDecimal preco,
            BigDecimal taxas,
            LocalDate data,
            Instant criadaEm) {
        this.usuarioId = usuarioId;
        this.ativo = ativo;
        this.tipo = tipo;
        this.quantidade = quantidade;
        this.preco = preco;
        this.taxas = taxas;
        this.data = data;
        this.criadaEm = criadaEm;
    }

    public void corrigir(TipoTransacao tipo, long quantidade, BigDecimal preco, BigDecimal taxas, LocalDate data) {
        this.tipo = tipo;
        this.quantidade = quantidade;
        this.preco = preco;
        this.taxas = taxas;
        this.data = data;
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

    public TipoTransacao getTipo() {
        return tipo;
    }

    public long getQuantidade() {
        return quantidade;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public BigDecimal getTaxas() {
        return taxas;
    }

    public LocalDate getData() {
        return data;
    }

    public Instant getCriadaEm() {
        return criadaEm;
    }
}
