package com.matheus.fintrack.painel.websocket;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;

/** Mensagem do WebSocket /ws/cotacoes: COTACAO (cotação nova) ou PULSO (sinal de vida a cada 25s). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MensagemDoPainel(String tipo, CotacaoResponse cotacao) {

    public static final String TIPO_COTACAO = "COTACAO";
    public static final String TIPO_PULSO = "PULSO";

    public static MensagemDoPainel deCotacao(CotacaoResponse cotacao) {
        return new MensagemDoPainel(TIPO_COTACAO, cotacao);
    }

    public static MensagemDoPainel pulso() {
        return new MensagemDoPainel(TIPO_PULSO, null);
    }
}
