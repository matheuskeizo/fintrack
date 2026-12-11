package com.matheus.fintrack.cotacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.config.ResilienciaProperties;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

class ExecutorResilienteTest {

    @Test
    void deveRepetirFalhaTransitoriaAteObterSucesso() {
        AtomicInteger chamadas = new AtomicInteger();

        String resultado = executor(3, 10, 5).executar("brapi", () -> {
            if (chamadas.incrementAndGet() < 3) {
                throw new FalhaTransitoriaException("instável", null);
            }
            return "ok";
        });

        assertThat(resultado).isEqualTo("ok");
        assertThat(chamadas).hasValue(3);
    }

    @Test
    void deveDesistirAposOMaximoDeTentativas() {
        AtomicInteger chamadas = new AtomicInteger();
        Supplier<String> falha = falhando(chamadas, new FalhaTransitoriaException("fora do ar", null));

        assertThatThrownBy(() -> executor(3, 10, 5).executar("brapi", falha))
                .isInstanceOf(FalhaTransitoriaException.class);

        assertThat(chamadas).hasValue(3);
    }

    @Test
    void naoDeveRepetirFalhaDefinitiva() {
        AtomicInteger chamadas = new AtomicInteger();
        Supplier<String> falha = falhando(chamadas, new ProviderIndisponivelException("token inválido"));

        assertThatThrownBy(() -> executor(3, 10, 5).executar("brapi", falha))
                .isInstanceOf(ProviderIndisponivelException.class);

        assertThat(chamadas).hasValue(1);
    }

    @Test
    void naoDeveRepetirNemPenalizarAtivoNaoEncontrado() {
        AtomicInteger chamadas = new AtomicInteger();
        Supplier<String> falha = falhando(chamadas, new AtivoNaoEncontradoException("ZZZZ9"));
        ExecutorResiliente executor = executor(3, 2, 2);

        for (int tentativa = 0; tentativa < 4; tentativa++) {
            assertThatThrownBy(() -> executor.executar("brapi", falha))
                    .isInstanceOf(AtivoNaoEncontradoException.class);
        }

        assertThat(chamadas).hasValue(4);
    }

    @Test
    void deveAbrirODisjuntorAposFalhasSeguidas() {
        AtomicInteger chamadas = new AtomicInteger();
        Supplier<String> falha = falhando(chamadas, new ProviderIndisponivelException("fora do ar"));
        ExecutorResiliente executor = executor(1, 2, 2);

        assertThatThrownBy(() -> executor.executar("brapi", falha))
                .isInstanceOf(ProviderIndisponivelException.class);
        assertThatThrownBy(() -> executor.executar("brapi", falha))
                .isInstanceOf(ProviderIndisponivelException.class);
        assertThatThrownBy(() -> executor.executar("brapi", falha))
                .isInstanceOf(ProviderIndisponivelException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);

        assertThat(chamadas).hasValue(2);
    }

    @Test
    void deveManterUmDisjuntorPorProvedor() {
        AtomicInteger chamadas = new AtomicInteger();
        Supplier<String> falha = falhando(chamadas, new ProviderIndisponivelException("fora do ar"));
        ExecutorResiliente executor = executor(1, 2, 2);

        for (int tentativa = 0; tentativa < 2; tentativa++) {
            assertThatThrownBy(() -> executor.executar("brapi", falha))
                    .isInstanceOf(ProviderIndisponivelException.class);
        }

        assertThat(executor.executar("awesomeapi", () -> "ok")).isEqualTo("ok");
    }

    private ExecutorResiliente executor(int tentativas, int tamanhoJanela, int chamadasMinimas) {
        return new ExecutorResiliente(new ResilienciaProperties(
                new ResilienciaProperties.Tentativas(tentativas, Duration.ofMillis(1)),
                new ResilienciaProperties.Disjuntor(50f, tamanhoJanela, chamadasMinimas, Duration.ofSeconds(60))));
    }

    private Supplier<String> falhando(AtomicInteger chamadas, RuntimeException erro) {
        return () -> {
            chamadas.incrementAndGet();
            throw erro;
        };
    }
}
