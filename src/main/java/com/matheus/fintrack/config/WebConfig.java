package com.matheus.fintrack.config;

import java.time.Clock;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final StringRedisTemplate redis;
    private final Clock relogio;
    private final LimitesProperties limites;

    public WebConfig(StringRedisTemplate redis, Clock relogio, LimitesProperties limites) {
        this.redis = redis;
        this.relogio = relogio;
        this.limites = limites;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(new LimiteDeRequisicoes(redis, relogio, "auth", limites.autenticacaoPorMinuto()))
                .addPathPatterns("/auth/**");
        registro.addInterceptor(new LimiteDeRequisicoes(redis, relogio, "cotacoes", limites.cotacoesPorMinuto()))
                .addPathPatterns("/cotacoes/**");
    }
}
