package com.matheus.fintrack.cotacao.model;

import java.math.BigDecimal;
import java.time.Instant;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;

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
@Table(name = "cotacao")
public class Cotacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ativo_id", nullable = false)
    private Ativo ativo;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal preco;

    @Column(name = "variacao_percentual", precision = 9, scale = 4)
    private BigDecimal variacaoPercentual;

    private Long volume;

    @Column(name = "cotado_em", nullable = false)
    private Instant cotadoEm;

    @Column(name = "coletado_em", nullable = false)
    private Instant coletadoEm;

    @Column(nullable = false, length = 30)
    private String fonte;

    protected Cotacao() {
    }

    public Cotacao(Ativo ativo, CotacaoExterna externa, Instant coletadoEm) {
        this.ativo = ativo;
        this.preco = externa.preco();
        this.variacaoPercentual = externa.variacaoPercentual();
        this.volume = externa.volume();
        this.cotadoEm = externa.cotadoEm();
        this.coletadoEm = coletadoEm;
        this.fonte = externa.fonte();
    }

    public Long getId() {
        return id;
    }

    public Ativo getAtivo() {
        return ativo;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public BigDecimal getVariacaoPercentual() {
        return variacaoPercentual;
    }

    public Long getVolume() {
        return volume;
    }

    public Instant getCotadoEm() {
        return cotadoEm;
    }

    public Instant getColetadoEm() {
        return coletadoEm;
    }

    public String getFonte() {
        return fonte;
    }
}
