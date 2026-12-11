package com.matheus.fintrack.cotacao.service;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.matheus.fintrack.config.ResilienciaProperties;
import com.matheus.fintrack.shared.excecao.FalhaTransitoriaException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;

@Component
public class ExecutorResiliente {

    private static final double MULTIPLICADOR_DA_ESPERA = 2.0;
    private static final int CHAMADAS_EM_MEIO_ABERTO = 2;

    private final CircuitBreakerRegistry disjuntores;
    private final RetryRegistry tentativas;

    public ExecutorResiliente(ResilienciaProperties propriedades) {
        this.disjuntores = CircuitBreakerRegistry.of(configurarDisjuntor(propriedades.disjuntor()));
        this.tentativas = RetryRegistry.of(configurarTentativas(propriedades.tentativas()));
    }

    public <T> T executar(String provedor, Supplier<T> chamada) {
        CircuitBreaker disjuntor = disjuntores.circuitBreaker(provedor);
        Retry retry = tentativas.retry(provedor);
        Supplier<T> decorada = Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(disjuntor, chamada));
        try {
            return decorada.get();
        } catch (CallNotPermittedException e) {
            throw new ProviderIndisponivelException("Disjuntor aberto para o provedor " + provedor, e);
        }
    }

    private CircuitBreakerConfig configurarDisjuntor(ResilienciaProperties.Disjuntor propriedades) {
        return CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(propriedades.tamanhoJanela())
                .minimumNumberOfCalls(propriedades.chamadasMinimas())
                .failureRateThreshold(propriedades.taxaFalha())
                .waitDurationInOpenState(propriedades.esperaAberto())
                .permittedNumberOfCallsInHalfOpenState(CHAMADAS_EM_MEIO_ABERTO)
                .recordException(erro -> erro instanceof ProviderIndisponivelException)
                .build();
    }

    private RetryConfig configurarTentativas(ResilienciaProperties.Tentativas propriedades) {
        return RetryConfig.custom()
                .maxAttempts(propriedades.maximo())
                .intervalFunction(IntervalFunction.ofExponentialBackoff(
                        propriedades.esperaInicial(), MULTIPLICADOR_DA_ESPERA))
                .retryOnException(erro -> erro instanceof FalhaTransitoriaException)
                .build();
    }
}
