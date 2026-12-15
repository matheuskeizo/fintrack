package com.matheus.fintrack.painel.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.PainelProperties;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class CotacaoWebSocketHandlerTest {

    private static final CotacaoResponse PETR4 = new CotacaoResponse(
            "PETR4", "PETROBRAS PN", TipoAtivo.ACAO, new BigDecimal("40.0000"), new BigDecimal("1.25"), 1234L,
            Instant.parse("2026-11-26T17:55:00Z"), Instant.parse("2026-11-26T17:56:00Z"), "brapi", false);

    @Mock
    private WebSocketSession primeira;
    @Mock
    private WebSocketSession segunda;

    private CotacaoWebSocketHandler handler;

    @BeforeEach
    void configurar() {
        handler = novoHandler(2);
    }

    private static CotacaoWebSocketHandler novoHandler(int maxConexoes) {
        return new CotacaoWebSocketHandler(
                JsonMapper.builder().build(),
                new PainelProperties(List.of(), 12, 30, Duration.ofHours(12), maxConexoes));
    }

    private static String textoEnviado(WebSocketSession sessao) throws IOException {
        ArgumentCaptor<TextMessage> mensagem = ArgumentCaptor.forClass(TextMessage.class);
        verify(sessao).sendMessage(mensagem.capture());
        return mensagem.getValue().getPayload();
    }

    @Test
    void deveEnviarACotacaoEmJsonATodasAsConexoesAbertas() throws Exception {
        when(primeira.getId()).thenReturn("a");
        when(segunda.getId()).thenReturn("b");
        handler.afterConnectionEstablished(primeira);
        handler.afterConnectionEstablished(segunda);

        handler.transmitir(MensagemDoPainel.deCotacao(PETR4));

        for (WebSocketSession sessao : List.of(primeira, segunda)) {
            assertThat(textoEnviado(sessao))
                    .contains("\"tipo\":\"COTACAO\"")
                    .contains("\"ticker\":\"PETR4\"")
                    .contains("\"preco\":40.0000")
                    .contains("\"cotadoEm\":\"2026-11-26T17:55:00Z\"")
                    .contains("\"desatualizada\":false");
        }
    }

    @Test
    void deveEnviarOPulsoSemOCampoCotacao() throws Exception {
        when(primeira.getId()).thenReturn("a");
        handler.afterConnectionEstablished(primeira);

        handler.transmitir(MensagemDoPainel.pulso());

        assertThat(textoEnviado(primeira)).isEqualTo("{\"tipo\":\"PULSO\"}");
    }

    @Test
    void naoDeveEnviarMaisNadaParaQuemSaiu() throws Exception {
        when(primeira.getId()).thenReturn("a");
        handler.afterConnectionEstablished(primeira);
        assertThat(handler.conexoesAbertas()).isEqualTo(1);

        handler.afterConnectionClosed(primeira, CloseStatus.NORMAL);
        handler.transmitir(MensagemDoPainel.deCotacao(PETR4));

        assertThat(handler.conexoesAbertas()).isZero();
        verify(primeira, never()).sendMessage(any());
    }

    @Test
    void deveRecusarConexoesAlemDoLimite() throws Exception {
        CotacaoWebSocketHandler limitado = novoHandler(1);
        when(primeira.getId()).thenReturn("a");
        when(segunda.getId()).thenReturn("b");
        limitado.afterConnectionEstablished(primeira);

        limitado.afterConnectionEstablished(segunda);
        limitado.transmitir(MensagemDoPainel.deCotacao(PETR4));

        assertThat(limitado.conexoesAbertas()).isEqualTo(1);
        ArgumentCaptor<CloseStatus> status = ArgumentCaptor.forClass(CloseStatus.class);
        verify(segunda).close(status.capture());
        assertThat(status.getValue().getCode()).isEqualTo(CloseStatus.SERVICE_OVERLOAD.getCode());
        verify(segunda, never()).sendMessage(any());
        assertThat(textoEnviado(primeira)).contains("PETR4");
    }

    @Test
    void deveRemoverEFecharAConexaoQueFalhaSemAfetarAsOutras() throws Exception {
        when(primeira.getId()).thenReturn("a");
        when(segunda.getId()).thenReturn("b");
        doThrow(new IOException("conexão quebrada")).when(primeira).sendMessage(any());
        handler.afterConnectionEstablished(primeira);
        handler.afterConnectionEstablished(segunda);

        assertThatCode(() -> handler.transmitir(MensagemDoPainel.deCotacao(PETR4))).doesNotThrowAnyException();

        assertThat(handler.conexoesAbertas()).isEqualTo(1);
        verify(primeira).close(any(CloseStatus.class));
        assertThat(textoEnviado(segunda)).contains("PETR4");
    }

    @Test
    void deveRemoverEFecharAConexaoComErroDeTransporte() throws Exception {
        when(primeira.getId()).thenReturn("a");
        handler.afterConnectionEstablished(primeira);

        handler.handleTransportError(primeira, new IOException("reset"));

        assertThat(handler.conexoesAbertas()).isZero();
        verify(primeira).close(any(CloseStatus.class));
    }

    @Test
    void deveIgnorarMensagensEnviadasPeloCliente() throws Exception {
        when(primeira.getId()).thenReturn("a");
        handler.afterConnectionEstablished(primeira);

        assertThatCode(() -> handler.handleMessage(primeira, new TextMessage("oi")))
                .doesNotThrowAnyException();

        verify(primeira, never()).sendMessage(any());
        verify(primeira, never()).close(any(CloseStatus.class));
    }

    @Test
    void naoDeveFalharAoTransmitirSemNinguemConectado() {
        assertThatCode(() -> handler.transmitir(MensagemDoPainel.pulso())).doesNotThrowAnyException();
    }
}
