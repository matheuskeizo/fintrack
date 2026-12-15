package com.matheus.fintrack.painel.websocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** WebSocket de cotações. Sem setAllowedOrigins, só a mesma origem consegue conectar. */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    public static final String CAMINHO = "/ws/cotacoes";

    private final CotacaoWebSocketHandler handler;

    public WebSocketConfig(CotacaoWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registro) {
        registro.addHandler(handler, CAMINHO);
    }
}
