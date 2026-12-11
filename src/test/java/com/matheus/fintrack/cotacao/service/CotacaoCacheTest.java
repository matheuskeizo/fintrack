package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.CacheProperties;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;

@ExtendWith(MockitoExtension.class)
class CotacaoCacheTest {

    private static final String CHAVE_PETR4 = "fintrack:cotacao:PETR4";
    private static final Instant NO_PREGAO = Instant.parse("2026-11-19T17:00:00Z");
    private static final Instant FORA_DO_PREGAO = Instant.parse("2026-11-21T17:00:00Z");
    private static final CalendarioB3 CALENDARIO =
            new CalendarioB3(LocalTime.of(10, 0), LocalTime.of(18, 30), Set.of());
    private static final CacheProperties TTL =
            new CacheProperties(Duration.ofMinutes(5), Duration.ofHours(1), Duration.ofMinutes(1));

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private HashOperations<String, String, String> hash;

    @Captor
    private ArgumentCaptor<Map<String, String>> campos;

    @BeforeEach
    void configurar() {
        lenient().when(redis.<String, String>opsForHash()).thenReturn(hash);
    }

    @Test
    void deveGuardarAcaoComTtlCurtoDuranteOPregao() {
        cache(NO_PREGAO).guardar(petr4());

        verify(hash).putAll(eq(CHAVE_PETR4), anyMap());
        verify(redis).expire(CHAVE_PETR4, Duration.ofMinutes(5));
    }

    @Test
    void deveGuardarAcaoComTtlLongoForaDoPregao() {
        cache(FORA_DO_PREGAO).guardar(petr4());

        verify(redis).expire(CHAVE_PETR4, Duration.ofHours(1));
    }

    @Test
    void deveGuardarMoedaComTtlProprio() {
        CotacaoResponse dolar = new CotacaoResponse("USD-BRL", "Dólar", TipoAtivo.MOEDA,
                new BigDecimal("5.7276"), null, null,
                Instant.parse("2026-11-19T17:55:00Z"), Instant.parse("2026-11-19T18:00:00Z"), "awesomeapi", false);

        cache(FORA_DO_PREGAO).guardar(dolar);

        verify(redis).expire("fintrack:cotacao:USD-BRL", Duration.ofMinutes(1));
    }

    @Test
    void deveDevolverExatamenteOQueFoiGuardado() {
        CotacaoCache cache = cache(NO_PREGAO);
        CotacaoResponse original = petr4();

        cache.guardar(original);
        verify(hash).putAll(eq(CHAVE_PETR4), campos.capture());
        when(hash.entries(CHAVE_PETR4)).thenReturn(campos.getValue());

        assertThat(cache.buscar("PETR4")).contains(original);
    }

    @Test
    void deveDevolverCamposNulosComoNulos() {
        CotacaoCache cache = cache(NO_PREGAO);
        CotacaoResponse dolar = new CotacaoResponse("USD-BRL", "Dólar", TipoAtivo.MOEDA,
                new BigDecimal("5.7276"), null, null,
                Instant.parse("2026-11-19T17:55:00Z"), Instant.parse("2026-11-19T18:00:00Z"), "bcb-ptax", false);

        cache.guardar(dolar);
        verify(hash).putAll(eq("fintrack:cotacao:USD-BRL"), campos.capture());
        when(hash.entries("fintrack:cotacao:USD-BRL")).thenReturn(campos.getValue());

        assertThat(cache.buscar("USD-BRL")).contains(dolar);
    }

    @Test
    void deveRetornarVazioQuandoNaoHaEntrada() {
        when(hash.entries(CHAVE_PETR4)).thenReturn(Map.of());

        assertThat(cache(NO_PREGAO).buscar("PETR4")).isEmpty();
    }

    @Test
    void deveTratarRedisForaDoArNaLeituraComoCacheVazio() {
        when(hash.entries(CHAVE_PETR4)).thenThrow(new RedisConnectionFailureException("fora do ar"));

        assertThat(cache(NO_PREGAO).buscar("PETR4")).isEmpty();
    }

    @Test
    void deveIgnorarRedisForaDoArNaGravacao() {
        doThrow(new RedisConnectionFailureException("fora do ar")).when(hash).putAll(anyString(), anyMap());

        assertThatCode(() -> cache(NO_PREGAO).guardar(petr4())).doesNotThrowAnyException();
    }

    @Test
    void deveDescartarEntradaCorrompida() {
        when(hash.entries(CHAVE_PETR4)).thenReturn(Map.of("tipo", "INEXISTENTE"));

        assertThat(cache(NO_PREGAO).buscar("PETR4")).isEmpty();
    }

    private CotacaoCache cache(Instant agora) {
        return new CotacaoCache(redis, TTL, CALENDARIO, Clock.fixed(agora, ZoneOffset.UTC));
    }

    private CotacaoResponse petr4() {
        return new CotacaoResponse("PETR4", "Petrobras", TipoAtivo.ACAO,
                new BigDecimal("38.5200"), new BigDecimal("1.2345"), 25_000_000L,
                Instant.parse("2026-11-19T17:55:00Z"), Instant.parse("2026-11-19T18:00:03.123Z"), "brapi", false);
    }
}
