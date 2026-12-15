package com.matheus.fintrack.painel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.matheus.fintrack.config.PainelProperties;
import com.matheus.fintrack.cotacao.model.FechamentoDiario;

@ExtendWith(MockitoExtension.class)
class SerieCacheTest {

    private static final String CHAVE = "fintrack:serie:PETR4:30";
    private static final Duration TTL = Duration.ofHours(12);
    private static final List<FechamentoDiario> SERIE = List.of(
            new FechamentoDiario(LocalDate.parse("2026-11-24"), new BigDecimal("38.5000"), 1000L),
            new FechamentoDiario(LocalDate.parse("2026-11-25"), new BigDecimal("39.2500"), null));

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valores;

    private SerieCache cache;

    @BeforeEach
    void configurar() {
        cache = new SerieCache(redis, new PainelProperties(List.of(), 12, 30, TTL, 100));
    }

    @Test
    void deveConverterIdaEVoltaSemPerderDadosNemOVolumeNulo() {
        String texto = SerieCache.serializar(SERIE);

        assertThat(texto).isEqualTo("2026-11-24|38.5000|1000\n2026-11-25|39.2500|");
        assertThat(SerieCache.desserializar(texto)).isEqualTo(SERIE);
    }

    @Test
    void deveGuardarComAChaveDoAtivoEODiasEComOTtlConfigurado() {
        when(redis.opsForValue()).thenReturn(valores);

        cache.guardar("PETR4", 30, SERIE);

        verify(valores).set(CHAVE, "2026-11-24|38.5000|1000\n2026-11-25|39.2500|", TTL);
    }

    @Test
    void deveLerAEntradaDoCache() {
        when(redis.opsForValue()).thenReturn(valores);
        when(valores.get(CHAVE)).thenReturn("2026-11-24|38.5000|1000\n2026-11-25|39.2500|");

        assertThat(cache.buscar("PETR4", 30)).contains(SERIE);
    }

    @Test
    void deveDevolverVazioQuandoNaoHaEntradaOuEstaEmBranco() {
        when(redis.opsForValue()).thenReturn(valores);
        when(valores.get(CHAVE)).thenReturn(null, "  ");

        assertThat(cache.buscar("PETR4", 30)).isEmpty();
        assertThat(cache.buscar("PETR4", 30)).isEmpty();
    }

    @Test
    void deveIgnorarEntradaCorrompidaEConsultarOProvedorDeNovo() {
        when(redis.opsForValue()).thenReturn(valores);
        when(valores.get(CHAVE)).thenReturn("isto não é uma série");

        assertThat(cache.buscar("PETR4", 30)).isEqualTo(Optional.empty());
    }

    @Test
    void naoDevePropagarFalhaDoRedisNaLeituraNemNaGravacao() {
        when(redis.opsForValue()).thenReturn(valores);
        when(valores.get(any())).thenThrow(new RedisConnectionFailureException("fora do ar"));
        doThrow(new RedisConnectionFailureException("fora do ar")).when(valores).set(any(), any(), any(Duration.class));

        assertThat(cache.buscar("PETR4", 30)).isEmpty();
        assertThatCode(() -> cache.guardar("PETR4", 30, SERIE)).doesNotThrowAnyException();
    }
}
