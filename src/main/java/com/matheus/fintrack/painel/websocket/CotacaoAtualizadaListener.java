package com.matheus.fintrack.painel.websocket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.service.CotacaoAtualizadaEvent;

/** Repassa ao WebSocket as cotações coletadas, só quando horário ou preço mudaram desde o último envio. */
@Component
public class CotacaoAtualizadaListener {

    private static final Logger log = LoggerFactory.getLogger(CotacaoAtualizadaListener.class);

    private final CotacaoWebSocketHandler handler;
    private final Map<String, String> ultimaEnviada = new ConcurrentHashMap<>();

    public CotacaoAtualizadaListener(CotacaoWebSocketHandler handler) {
        this.handler = handler;
    }

    @EventListener
    public void aoAtualizar(CotacaoAtualizadaEvent evento) {
        try {
            CotacaoResponse cotacao = evento.cotacao();
            String assinatura = cotacao.cotadoEm() + "|" + cotacao.preco().toPlainString();
            if (assinatura.equals(ultimaEnviada.put(cotacao.ticker(), assinatura))) {
                return;
            }
            handler.transmitir(MensagemDoPainel.deCotacao(cotacao));
        } catch (RuntimeException e) {
            // roda na thread da coleta: falha aqui não pode impedir a cotação de ser salva
            log.warn("WebSocket: falha ao repassar a cotação de {}: {}", evento.cotacao().ticker(), e.getMessage());
        }
    }
}
