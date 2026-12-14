package com.matheus.fintrack.alerta.model;

import java.math.BigDecimal;
import java.time.Instant;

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
@Table(name = "alerta")
public class Alerta {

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
    private CondicaoAlerta condicao;

    @Column(name = "valor_alvo", nullable = false, precision = 19, scale = 4)
    private BigDecimal valorAlvo;

    @Column(name = "ativo", nullable = false)
    private boolean ativa;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "disparado_em")
    private Instant disparadoEm;

    @Column(name = "preco_no_disparo", precision = 19, scale = 4)
    private BigDecimal precoNoDisparo;

    protected Alerta() {
    }

    public Alerta(Long usuarioId, Ativo ativo, CondicaoAlerta condicao, BigDecimal valorAlvo, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.ativo = ativo;
        this.condicao = condicao;
        this.valorAlvo = valorAlvo;
        this.criadoEm = criadoEm;
        this.ativa = true;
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

    public CondicaoAlerta getCondicao() {
        return condicao;
    }

    public BigDecimal getValorAlvo() {
        return valorAlvo;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getDisparadoEm() {
        return disparadoEm;
    }

    public BigDecimal getPrecoNoDisparo() {
        return precoNoDisparo;
    }
}
