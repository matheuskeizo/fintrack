package com.matheus.fintrack.config;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.matheus.fintrack.cotacao.service.CalendarioB3;

@Configuration
@EnableScheduling
public class AgendamentoConfig {

    @Bean
    CalendarioB3 calendarioB3(ColetaProperties propriedades) {
        Set<LocalDate> feriados = propriedades.feriados().stream()
                .map(LocalDate::parse)
                .collect(Collectors.toUnmodifiableSet());
        return new CalendarioB3(
                LocalTime.parse(propriedades.janelaInicio()),
                LocalTime.parse(propriedades.janelaFim()),
                feriados);
    }
}
