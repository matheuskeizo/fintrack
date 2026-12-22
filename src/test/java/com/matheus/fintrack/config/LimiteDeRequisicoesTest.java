package com.matheus.fintrack.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.matheus.fintrack.shared.excecao.LimiteDeRequisicoesException;

@ExtendWith(MockitoExtension.class)
class LimiteDeRequisicoesTest {

    private static final Instant VINTE_SEGUNDOS_DO_MINUTO = Instant.parse("2026-11-23T13:00:20Z");
    private static final String CHAVE =
            "fintrack:limite:auth:10.0.0.1:" + VINTE_SEGUNDOS_DO_MINUTO.getEpochSecond() / 60;

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valores;

    private final MockHttpServletRequest requisicao = new MockHttpServletRequest();
    private final MockHttpServletResponse resposta = new MockHttpServletResponse();
    private LimiteDeRequisicoes limite;

    @BeforeEach
    void configurar() {
        requisicao.setRemoteAddr("10.0.0.1");
        when(redis.opsForValue()).thenReturn(valores);
        limite = new LimiteDeRequisicoes(redis, Clock.fixed(VINTE_SEGUNDOS_DO_MINUTO, ZoneOffset.UTC), "auth", 10);
    }

    @Test
    void deveContarPorEnderecoEMinutoComValidade() {
        when(valores.increment(CHAVE)).thenReturn(1L);

        assertThat(limite.preHandle(requisicao, resposta, this)).isTrue();

        verify(redis).expire(CHAVE, Duration.ofMinutes(1));
    }

    @Test
    void deveAceitarAteOLimite() {
        when(valores.increment(CHAVE)).thenReturn(10L);

        assertThat(limite.preHandle(requisicao, resposta, this)).isTrue();
    }

    @Test
    void deveRecusarAcimaDoLimiteDizendoQuandoVoltar() {
        when(valores.increment(CHAVE)).thenReturn(11L);

        assertThatThrownBy(() -> limite.preHandle(requisicao, resposta, this))
                .isInstanceOf(LimiteDeRequisicoesException.class);

        assertThat(resposta.getHeader("Retry-After")).isEqualTo("40");
    }

    @Test
    void deveDeixarPassarSeORedisCair() {
        when(valores.increment(anyString())).thenThrow(new RedisConnectionFailureException("fora do ar"));

        assertThat(limite.preHandle(requisicao, resposta, this)).isTrue();
    }
}
