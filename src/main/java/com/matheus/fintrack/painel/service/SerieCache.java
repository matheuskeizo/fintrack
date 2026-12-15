package com.matheus.fintrack.painel.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.config.PainelProperties;
import com.matheus.fintrack.cotacao.model.FechamentoDiario;

/**
 * Guarda no Redis os fechamentos diários de cada ativo, pra não gastar uma chamada da brapi a cada
 * visita. Formato: uma linha por dia, "AAAA-MM-DD|fechamento|volume".
 */
@Component
public class SerieCache {

    private static final Logger log = LoggerFactory.getLogger(SerieCache.class);
    private static final String PREFIXO_DA_CHAVE = "fintrack:serie:";
    private static final String SEPARADOR_DE_LINHA = "\n";
    private static final String SEPARADOR_DE_CAMPO = "|";

    private final StringRedisTemplate redis;
    private final PainelProperties propriedades;

    public SerieCache(StringRedisTemplate redis, PainelProperties propriedades) {
        this.redis = redis;
        this.propriedades = propriedades;
    }

    public Optional<List<FechamentoDiario>> buscar(String simbolo, int dias) {
        try {
            String texto = redis.opsForValue().get(chave(simbolo, dias));
            return texto == null || texto.isBlank() ? Optional.empty() : Optional.of(desserializar(texto));
        } catch (RuntimeException e) {
            log.warn("Cache da série indisponível ou inválido ao ler {}: {}", simbolo, e.getMessage());
            return Optional.empty();
        }
    }

    public void guardar(String simbolo, int dias, List<FechamentoDiario> fechamentos) {
        try {
            redis.opsForValue().set(chave(simbolo, dias), serializar(fechamentos), propriedades.ttlSerie());
        } catch (RuntimeException e) {
            log.warn("Cache da série indisponível ao gravar {}: {}", simbolo, e.getMessage());
        }
    }

    private String chave(String simbolo, int dias) {
        return PREFIXO_DA_CHAVE + simbolo + ":" + dias;
    }

    static String serializar(List<FechamentoDiario> fechamentos) {
        StringBuilder texto = new StringBuilder();
        for (FechamentoDiario fechamento : fechamentos) {
            if (!texto.isEmpty()) {
                texto.append(SEPARADOR_DE_LINHA);
            }
            texto.append(fechamento.data()).append(SEPARADOR_DE_CAMPO)
                    .append(fechamento.fechamento().toPlainString()).append(SEPARADOR_DE_CAMPO)
                    .append(fechamento.volume() == null ? "" : fechamento.volume().toString());
        }
        return texto.toString();
    }

    static List<FechamentoDiario> desserializar(String texto) {
        List<FechamentoDiario> fechamentos = new ArrayList<>();
        for (String linha : texto.split(SEPARADOR_DE_LINHA)) {
            String[] campos = linha.split("\\|", -1);
            if (campos.length != 3) {
                throw new IllegalArgumentException("Linha da série em formato inesperado: " + linha);
            }
            fechamentos.add(new FechamentoDiario(
                    LocalDate.parse(campos[0]),
                    new BigDecimal(campos[1]),
                    campos[2].isEmpty() ? null : Long.valueOf(campos[2])));
        }
        return fechamentos;
    }
}
