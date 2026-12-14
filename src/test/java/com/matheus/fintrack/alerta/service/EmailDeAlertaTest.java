package com.matheus.fintrack.alerta.service;

import static com.matheus.fintrack.alerta.AlertaFixtures.AGORA;
import static com.matheus.fintrack.alerta.AlertaFixtures.alerta;
import static com.matheus.fintrack.alerta.AlertaFixtures.usuario;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.ativo;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.cotacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.Cotacao;

@ExtendWith(MockitoExtension.class)
class EmailDeAlertaTest {

    @Mock
    private JavaMailSender enviador;

    private final Ativo petr4 = ativo("PETR4", TipoAtivo.ACAO);
    private EmailDeAlerta email;

    @BeforeEach
    void configurar() {
        email = new EmailDeAlerta(enviador, new AlertaProperties(20, Duration.ofDays(5), "alertas@fintrack.local"));
    }

    @Test
    void deveMontarAMensagemDoAlertaAcima() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        Cotacao ultima = cotacao(petr4, "40.12", AGORA, "brapi");

        email.enviar(usuario(), alerta, ultima);

        SimpleMailMessage mensagem = mensagemEnviada();
        assertThat(mensagem.getFrom()).isEqualTo("alertas@fintrack.local");
        assertThat(mensagem.getTo()).containsExactly("matheus@email.com");
        assertThat(mensagem.getSubject()).isEqualTo("FinTrack: PETR4 atingiu ou passou de R$ 40,00");
        assertThat(mensagem.getText())
                .contains("Olá, Matheus!")
                .contains("Ativo: PETR4 (Nome de PETR4)")
                .contains("Condição: atingiu ou passou de R$ 40,00")
                .contains("Cotação: R$ 40,12")
                .contains("Horário da cotação: 24/11/2026 às 14:00 (Brasília)")
                .contains("Fonte: brapi")
                .contains("não será enviado de novo")
                .contains("não constituem recomendação de investimento");
    }

    @Test
    void deveMontarAMensagemDoAlertaAbaixo() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ABAIXO, "40.00");

        email.enviar(usuario(), alerta, cotacao(petr4, "39.50", AGORA, "brapi"));

        SimpleMailMessage mensagem = mensagemEnviada();
        assertThat(mensagem.getSubject()).isEqualTo("FinTrack: PETR4 atingiu ou ficou abaixo de R$ 40,00");
        assertThat(mensagem.getText()).contains("Cotação: R$ 39,50");
    }

    @Test
    void deveFormatarMilharesEAteQuatroCasasDecimaisNoPadraoBrasileiro() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "1234.5");

        email.enviar(usuario(), alerta, cotacao(petr4, "5.4321", AGORA, "awesomeapi"));

        SimpleMailMessage mensagem = mensagemEnviada();
        assertThat(mensagem.getSubject()).endsWith("R$ 1.234,50");
        assertThat(mensagem.getText()).contains("Cotação: R$ 5,4321");
    }

    @Test
    void devePropagarAFalhaDoEnvioParaQuemChamou() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        doThrow(new MailSendException("smtp fora do ar")).when(enviador).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> email.enviar(usuario(), alerta, cotacao(petr4, "41.00", AGORA, "brapi")))
                .isInstanceOf(MailSendException.class);
    }

    private SimpleMailMessage mensagemEnviada() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(enviador).send(captor.capture());
        return captor.getValue();
    }
}
