package com.matheus.fintrack.painel.websocket;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.service.CotacaoAtualizadaEvent;

@ExtendWith(MockitoExtension.class)
class CotacaoAtualizadaListenerTest {

    private static final Instant COTADO_EM = Instant.parse("2026-11-26T17:55:00Z");

    @Mock
    private CotacaoWebSocketHandler handler;

    private CotacaoAtualizadaListener listener;

    @BeforeEach
    void configurar() {
        listener = new CotacaoAtualizadaListener(handler);
    }

    private static CotacaoAtualizadaEvent evento(String ticker, String preco, Instant cotadoEm) {
        return new CotacaoAtualizadaEvent(new CotacaoResponse(ticker, "Nome", TipoAtivo.ACAO, new BigDecimal(preco),
                null, null, cotadoEm, cotadoEm.plusSeconds(30), "brapi", false));
    }

    @Test
    void deveTransmitirACotacaoRecebida() {
        CotacaoAtualizadaEvent evento = evento("PETR4", "40.0000", COTADO_EM);

        listener.aoAtualizar(evento);

        verify(handler).transmitir(MensagemDoPainel.deCotacao(evento.cotacao()));
    }

    @Test
    void naoDeveRepetirACotacaoQueNaoMudou() {
        listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM));
        // a coleta seguinte trouxe o mesmo horário e o mesmo preço (o provedor ainda não atualizou)
        listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM));

        verify(handler, times(1)).transmitir(any());
    }

    @Test
    void deveTransmitirQuandoMudaOHorarioOuOPreco() {
        listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM));
        listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM.plusSeconds(1800)));
        listener.aoAtualizar(evento("PETR4", "41.0000", COTADO_EM.plusSeconds(1800)));

        verify(handler, times(3)).transmitir(any());
    }

    @Test
    void deveControlarARepeticaoSeparadamentePorAtivo() {
        listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM));
        listener.aoAtualizar(evento("VALE3", "40.0000", COTADO_EM));

        verify(handler, times(2)).transmitir(any());
    }

    @Test
    void naoDevePropagarFalhaDoWebSocketParaQuemColetaACotacao() {
        doThrow(new IllegalStateException("quebrou")).when(handler).transmitir(any());

        assertThatCode(() -> listener.aoAtualizar(evento("PETR4", "40.0000", COTADO_EM)))
                .doesNotThrowAnyException();
    }
}
