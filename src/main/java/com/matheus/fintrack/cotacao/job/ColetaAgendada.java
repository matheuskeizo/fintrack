package com.matheus.fintrack.cotacao.job;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.config.ColetaProperties;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.service.CalendarioB3;
import com.matheus.fintrack.cotacao.service.CotacaoService;

@Component
@ConditionalOnProperty(prefix = "fintrack.coleta", name = "habilitada", havingValue = "true", matchIfMissing = true)
public class ColetaAgendada {

    private static final Logger log = LoggerFactory.getLogger(ColetaAgendada.class);
    private static final List<TipoAtivo> TIPOS_DA_B3 = List.of(TipoAtivo.ACAO, TipoAtivo.FII);

    private final CalendarioB3 calendario;
    private final CotacaoService cotacaoService;
    private final AtivoRepository ativoRepository;
    private final ColetaProperties propriedades;
    private final Clock relogio;

    public ColetaAgendada(
            CalendarioB3 calendario,
            CotacaoService cotacaoService,
            AtivoRepository ativoRepository,
            ColetaProperties propriedades,
            Clock relogio) {
        this.calendario = calendario;
        this.cotacaoService = cotacaoService;
        this.ativoRepository = ativoRepository;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${fintrack.coleta.cron}", zone = "America/Sao_Paulo")
    public void coletar() {
        if (!calendario.emJanelaDeColeta(relogio.instant())) {
            log.info("Coleta ignorada: fora do horário de pregão, fim de semana ou feriado");
            return;
        }
        List<SimboloCotacao> alvos = definirAlvos();
        int sucessos = 0;
        int falhas = 0;
        for (int posicao = 0; posicao < alvos.size(); posicao++) {
            if (posicao > 0 && !aguardarIntervalo()) {
                log.warn("Coleta interrompida antes de terminar o ciclo");
                return;
            }
            if (coletarUm(alvos.get(posicao))) {
                sucessos++;
            } else {
                falhas++;
            }
        }
        log.info("Coleta concluída: {} com sucesso, {} com falha", sucessos, falhas);
    }

    private List<SimboloCotacao> definirAlvos() {
        List<SimboloCotacao> alvos = new ArrayList<>();
        alvos.add(SimboloCotacao.DOLAR);
        Page<Ativo> ativosDaB3 = ativoRepository.findByTipoIn(
                TIPOS_DA_B3, PageRequest.of(0, propriedades.maxAtivosPorCiclo(), Sort.by("id")));
        if (ativosDaB3.getTotalElements() > ativosDaB3.getNumberOfElements()) {
            log.warn("{} ativos cadastrados; coletando só os {} primeiros para respeitar a cota da brapi",
                    ativosDaB3.getTotalElements(), ativosDaB3.getNumberOfElements());
        }
        ativosDaB3.forEach(ativo -> alvos.add(new SimboloCotacao(ativo.getTicker(), ativo.getTipo())));
        return alvos;
    }

    private boolean coletarUm(SimboloCotacao alvo) {
        try {
            cotacaoService.coletar(alvo.valor(), alvo.tipo());
            return true;
        } catch (RuntimeException e) {
            log.warn("Coleta de {} falhou: {}", alvo.valor(), e.getMessage());
            return false;
        }
    }

    private boolean aguardarIntervalo() {
        Duration intervalo = propriedades.intervaloEntreRequisicoes();
        if (intervalo.isZero()) {
            return true;
        }
        try {
            Thread.sleep(intervalo);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
