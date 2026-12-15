package com.matheus.fintrack.painel.websocket;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PulsoDoWebSocketTest {

    @Mock
    private CotacaoWebSocketHandler handler;

    @Test
    void deveTransmitirOPulso() {
        new PulsoDoWebSocket(handler).pulsar();

        verify(handler).transmitir(MensagemDoPainel.pulso());
    }
}
