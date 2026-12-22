package com.matheus.fintrack.config;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

import com.matheus.fintrack.shared.excecao.LimiteDeRequisicoesException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Limita as requisições por endereço IP em cada minuto do relógio, contando no Redis. */
class LimiteDeRequisicoes implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LimiteDeRequisicoes.class);
    private static final int SEGUNDOS_DA_JANELA = 60;

    private final StringRedisTemplate redis;
    private final Clock relogio;
    private final String grupo;
    private final int maximoPorMinuto;

    LimiteDeRequisicoes(StringRedisTemplate redis, Clock relogio, String grupo, int maximoPorMinuto) {
        this.redis = redis;
        this.relogio = relogio;
        this.grupo = grupo;
        this.maximoPorMinuto = maximoPorMinuto;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        long agora = relogio.instant().getEpochSecond();
        String chave = "fintrack:limite:%s:%s:%d".formatted(grupo, request.getRemoteAddr(), agora / SEGUNDOS_DA_JANELA);
        if (contar(chave) > maximoPorMinuto) {
            long espera = SEGUNDOS_DA_JANELA - agora % SEGUNDOS_DA_JANELA;
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(espera));
            throw new LimiteDeRequisicoesException(espera);
        }
        return true;
    }

    // sem Redis não há contagem: deixa passar, porque barrar todo mundo seria pior
    private long contar(String chave) {
        try {
            Long total = redis.opsForValue().increment(chave);
            redis.expire(chave, Duration.ofSeconds(SEGUNDOS_DA_JANELA));
            return total == null ? 0 : total;
        } catch (RuntimeException e) {
            log.warn("Limite de requisições sem efeito, Redis indisponível: {}", e.getMessage());
            return 0;
        }
    }
}
