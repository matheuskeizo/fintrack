package com.matheus.fintrack.alerta.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.repository.AlertaRepository;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.service.UsuarioService;

@Service
public class AvaliadorDeAlertas {

    static final int TAMANHO_DO_LOTE = 100;

    private static final Logger log = LoggerFactory.getLogger(AvaliadorDeAlertas.class);

    private final AlertaRepository alertaRepository;
    private final CotacaoRepository cotacaoRepository;
    private final UsuarioService usuarioService;
    private final EmailDeAlerta email;
    private final AlertaProperties propriedades;
    private final Clock relogio;

    public AvaliadorDeAlertas(
            AlertaRepository alertaRepository,
            CotacaoRepository cotacaoRepository,
            UsuarioService usuarioService,
            EmailDeAlerta email,
            AlertaProperties propriedades,
            Clock relogio) {
        this.alertaRepository = alertaRepository;
        this.cotacaoRepository = cotacaoRepository;
        this.usuarioService = usuarioService;
        this.email = email;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    public int avaliar() {
        Instant agora = relogio.instant();
        Map<String, Optional<Cotacao>> cotacoesDaRodada = new HashMap<>();
        int disparados = 0;
        long ultimoId = 0;
        List<Alerta> lote;
        do {
            lote = alertaRepository.findByAtivaTrueAndIdGreaterThanOrderByIdAsc(
                    ultimoId, PageRequest.ofSize(TAMANHO_DO_LOTE));
            for (Alerta alerta : lote) {
                if (avaliarComSeguranca(alerta, agora, cotacoesDaRodada)) {
                    disparados++;
                }
            }
            if (!lote.isEmpty()) {
                ultimoId = lote.getLast().getId();
            }
        } while (lote.size() == TAMANHO_DO_LOTE);
        return disparados;
    }

    private boolean avaliarComSeguranca(Alerta alerta, Instant agora, Map<String, Optional<Cotacao>> cotacoes) {
        try {
            return avaliarUm(alerta, agora, cotacoes);
        } catch (RuntimeException e) {
            log.error("Falha ao avaliar o alerta {}", alerta.getId(), e);
            return false;
        }
    }

    private boolean avaliarUm(Alerta alerta, Instant agora, Map<String, Optional<Cotacao>> cotacoes) {
        String ticker = alerta.getAtivo().getTicker();
        Optional<Cotacao> cotacao = cotacoes.computeIfAbsent(ticker, chave -> cotacaoRecente(chave, agora));
        if (cotacao.isEmpty()) {
            return false;
        }
        if (!alerta.getCondicao().satisfeita(cotacao.get().getPreco(), alerta.getValorAlvo())) {
            return false;
        }
        return disparar(alerta, cotacao.get(), agora);
    }

    private Optional<Cotacao> cotacaoRecente(String ticker, Instant agora) {
        Optional<Cotacao> ultima = cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc(ticker);
        if (ultima.isEmpty()) {
            log.debug("Sem cotação salva para {}; alertas desse ativo não foram avaliados", ticker);
            return Optional.empty();
        }
        Instant limite = agora.minus(propriedades.idadeMaximaDaCotacao());
        if (ultima.get().getCotadoEm().isBefore(limite)) {
            log.debug("Última cotação de {} é de {}, antiga demais; alertas desse ativo não foram avaliados",
                    ticker, ultima.get().getCotadoEm());
            return Optional.empty();
        }
        return ultima;
    }

    private boolean disparar(Alerta alerta, Cotacao cotacao, Instant agora) {
        Optional<Usuario> usuario = usuarioService.buscarPorId(alerta.getUsuarioId());
        if (usuario.isEmpty()) {
            log.warn("Usuário {} do alerta {} não existe; alerta ignorado", alerta.getUsuarioId(), alerta.getId());
            return false;
        }
        if (alertaRepository.registrarDisparo(alerta.getId(), agora, cotacao.getPreco()) == 0) {
            return false;
        }
        try {
            email.enviar(usuario.get(), alerta, cotacao);
        } catch (RuntimeException e) {
            alertaRepository.reativar(alerta.getId());
            log.warn("Não foi possível enviar o e-mail do alerta {}; ele será avaliado de novo: {}",
                    alerta.getId(), e.getMessage());
            return false;
        }
        log.info("Alerta {} disparado: {} {} {} (cotação {})",
                alerta.getId(), alerta.getAtivo().getTicker(), alerta.getCondicao(),
                alerta.getValorAlvo(), cotacao.getPreco());
        return true;
    }
}
