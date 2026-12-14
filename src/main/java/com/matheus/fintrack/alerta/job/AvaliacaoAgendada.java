package com.matheus.fintrack.alerta.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.alerta.service.AvaliadorDeAlertas;

@Component
@ConditionalOnProperty(prefix = "fintrack.alertas", name = "habilitada", havingValue = "true", matchIfMissing = true)
public class AvaliacaoAgendada {

    private static final Logger log = LoggerFactory.getLogger(AvaliacaoAgendada.class);

    private final AvaliadorDeAlertas avaliador;

    public AvaliacaoAgendada(AvaliadorDeAlertas avaliador) {
        this.avaliador = avaliador;
    }

    @Scheduled(cron = "${fintrack.alertas.cron}", zone = "America/Sao_Paulo")
    public void avaliar() {
        int disparados = avaliador.avaliar();
        if (disparados > 0) {
            log.info("Avaliação de alertas concluída: {} disparado(s)", disparados);
        }
    }
}
