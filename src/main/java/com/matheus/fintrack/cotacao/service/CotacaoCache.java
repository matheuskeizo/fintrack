package com.matheus.fintrack.cotacao.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.CacheProperties;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;

@Component
public class CotacaoCache {

    private static final Logger log = LoggerFactory.getLogger(CotacaoCache.class);
    private static final String PREFIXO_DA_CHAVE = "fintrack:cotacao:";

    private final StringRedisTemplate redis;
    private final CacheProperties propriedades;
    private final CalendarioB3 calendario;
    private final Clock relogio;

    public CotacaoCache(
            StringRedisTemplate redis,
            CacheProperties propriedades,
            CalendarioB3 calendario,
            Clock relogio) {
        this.redis = redis;
        this.propriedades = propriedades;
        this.calendario = calendario;
        this.relogio = relogio;
    }

    public Optional<CotacaoResponse> buscar(String simbolo) {
        try {
            HashOperations<String, String, String> hash = redis.opsForHash();
            Map<String, String> campos = hash.entries(chave(simbolo));
            return campos.isEmpty() ? Optional.empty() : Optional.of(desserializar(campos));
        } catch (RuntimeException e) {
            log.warn("Cache indisponível ao ler {}: {}", simbolo, e.getMessage());
            return Optional.empty();
        }
    }

    public void guardar(CotacaoResponse cotacao) {
        try {
            String chave = chave(cotacao.ticker());
            HashOperations<String, String, String> hash = redis.opsForHash();
            hash.putAll(chave, serializar(cotacao));
            redis.expire(chave, ttlPara(cotacao.tipo()));
        } catch (RuntimeException e) {
            log.warn("Cache indisponível ao gravar {}: {}", cotacao.ticker(), e.getMessage());
        }
    }

    private Duration ttlPara(TipoAtivo tipo) {
        if (tipo == TipoAtivo.MOEDA) {
            return propriedades.ttlMoeda();
        }
        return calendario.emJanelaDeColeta(relogio.instant())
                ? propriedades.ttlAcaoPregao()
                : propriedades.ttlAcaoForaPregao();
    }

    private String chave(String simbolo) {
        return PREFIXO_DA_CHAVE + simbolo;
    }

    private Map<String, String> serializar(CotacaoResponse cotacao) {
        Map<String, String> campos = new HashMap<>();
        campos.put("ticker", cotacao.ticker());
        campos.put("nome", cotacao.nome());
        campos.put("tipo", cotacao.tipo().name());
        campos.put("preco", texto(cotacao.preco()));
        campos.put("variacaoPercentual", texto(cotacao.variacaoPercentual()));
        campos.put("volume", cotacao.volume() == null ? "" : cotacao.volume().toString());
        campos.put("cotadoEm", cotacao.cotadoEm().toString());
        campos.put("coletadoEm", cotacao.coletadoEm().toString());
        campos.put("fonte", cotacao.fonte());
        return campos;
    }

    private CotacaoResponse desserializar(Map<String, String> campos) {
        return new CotacaoResponse(
                campos.get("ticker"),
                campos.get("nome"),
                TipoAtivo.valueOf(campos.get("tipo")),
                decimal(campos.get("preco")),
                decimal(campos.get("variacaoPercentual")),
                inteiroLongo(campos.get("volume")),
                Instant.parse(campos.get("cotadoEm")),
                Instant.parse(campos.get("coletadoEm")),
                campos.get("fonte"),
                false);
    }

    private String texto(BigDecimal valor) {
        return valor == null ? "" : valor.toPlainString();
    }

    private BigDecimal decimal(String valor) {
        return valor == null || valor.isEmpty() ? null : new BigDecimal(valor);
    }

    private Long inteiroLongo(String valor) {
        return valor == null || valor.isEmpty() ? null : Long.valueOf(valor);
    }
}
