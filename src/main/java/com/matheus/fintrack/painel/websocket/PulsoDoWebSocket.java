package com.matheus.fintrack.painel.websocket;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sinal de vida pras conexões abertas: sem tráfego, proxy derruba a conexão. */
@Component
public class PulsoDoWebSocket {

    private final CotacaoWebSocketHandler handler;

    public PulsoDoWebSocket(CotacaoWebSocketHandler handler) {
        this.handler = handler;
    }

    @Scheduled(fixedRate = 25_000)
    public void pulsar() {
        handler.transmitir(MensagemDoPainel.pulso());
    }
}
