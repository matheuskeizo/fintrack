package com.matheus.fintrack.painel.websocket;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.matheus.fintrack.config.PainelProperties;

import tools.jackson.databind.ObjectMapper;

/**
 * Mantém as conexões abertas e manda as mensagens do painel pra todas. Só leitura: o que o cliente
 * enviar é ignorado. Cada sessão é envolvida num ConcurrentWebSocketSessionDecorator, que serializa
 * os envios e derruba cliente lento. As conexões ficam na memória, então com mais de uma instância
 * precisaria de um broker.
 */
@Component
public class CotacaoWebSocketHandler extends TextWebSocketHandler {

    static final int TEMPO_MAXIMO_DE_ENVIO_EM_MS = 5_000;
    static final int BUFFER_MAXIMO_EM_BYTES = 64 * 1024;

    private static final Logger log = LoggerFactory.getLogger(CotacaoWebSocketHandler.class);

    private final Map<String, WebSocketSession> sessoes = new ConcurrentHashMap<>();
    private final ObjectMapper json;
    private final int maxConexoes;

    public CotacaoWebSocketHandler(ObjectMapper json, PainelProperties propriedades) {
        this.json = json;
        this.maxConexoes = propriedades.maxConexoes();
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession sessao) {
        if (sessoes.size() >= maxConexoes) {
            log.warn("WebSocket: limite de {} conexões atingido; recusando {}", maxConexoes, sessao.getId());
            fechar(sessao, CloseStatus.SERVICE_OVERLOAD.withReason("Muitas conexões abertas"));
            return;
        }
        sessoes.put(sessao.getId(),
                new ConcurrentWebSocketSessionDecorator(sessao, TEMPO_MAXIMO_DE_ENVIO_EM_MS, BUFFER_MAXIMO_EM_BYTES));
        log.debug("WebSocket: {} conectou ({} abertas)", sessao.getId(), sessoes.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession sessao, CloseStatus status) {
        sessoes.remove(sessao.getId());
        log.debug("WebSocket: {} saiu ({}); {} abertas", sessao.getId(), status, sessoes.size());
    }

    @Override
    public void handleTransportError(WebSocketSession sessao, Throwable erro) {
        log.debug("WebSocket: erro de transporte em {}: {}", sessao.getId(), erro.getMessage());
        sessoes.remove(sessao.getId());
        fechar(sessao, CloseStatus.SERVER_ERROR);
    }

    public int conexoesAbertas() {
        return sessoes.size();
    }

    public void transmitir(MensagemDoPainel mensagem) {
        if (sessoes.isEmpty()) {
            return;
        }
        TextMessage texto;
        try {
            texto = new TextMessage(json.writeValueAsString(mensagem));
        } catch (RuntimeException e) {
            log.warn("WebSocket: não foi possível converter a mensagem {} para JSON: {}", mensagem.tipo(), e.getMessage());
            return;
        }
        for (Map.Entry<String, WebSocketSession> entrada : sessoes.entrySet()) {
            try {
                entrada.getValue().sendMessage(texto);
            } catch (IOException | RuntimeException e) {
                log.debug("WebSocket: removendo {} após falha de envio: {}", entrada.getKey(), e.getMessage());
                sessoes.remove(entrada.getKey());
                fechar(entrada.getValue(), CloseStatus.SESSION_NOT_RELIABLE);
            }
        }
    }

    private void fechar(WebSocketSession sessao, CloseStatus status) {
        try {
            sessao.close(status);
        } catch (IOException | RuntimeException e) {
            log.debug("WebSocket: falha ao fechar {}: {}", sessao.getId(), e.getMessage());
        }
    }
}
