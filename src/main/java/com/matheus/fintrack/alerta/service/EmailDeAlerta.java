package com.matheus.fintrack.alerta.service;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.shared.Fuso;
import com.matheus.fintrack.usuario.model.Usuario;

@Component
public class EmailDeAlerta {

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATA_E_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", PT_BR).withZone(Fuso.SAO_PAULO);

    private final JavaMailSender enviador;
    private final AlertaProperties propriedades;

    public EmailDeAlerta(JavaMailSender enviador, AlertaProperties propriedades) {
        this.enviador = enviador;
        this.propriedades = propriedades;
    }

    public void enviar(Usuario usuario, Alerta alerta, Cotacao cotacao) {
        SimpleMailMessage mensagem = new SimpleMailMessage();
        mensagem.setFrom(propriedades.remetente());
        mensagem.setTo(usuario.getEmail());
        mensagem.setSubject(assunto(alerta));
        mensagem.setText(corpo(usuario, alerta, cotacao));
        enviador.send(mensagem);
    }

    private String assunto(Alerta alerta) {
        return "FinTrack: %s %s %s".formatted(
                alerta.getAtivo().getTicker(), verbo(alerta.getCondicao()), reais(alerta.getValorAlvo()));
    }

    private String corpo(Usuario usuario, Alerta alerta, Cotacao cotacao) {
        return """
                Olá, %s!

                O seu alerta de preço foi disparado.

                Ativo: %s (%s)
                Condição: %s %s
                Cotação: %s
                Horário da cotação: %s (Brasília)
                Fonte: %s

                Este alerta foi encerrado e não será enviado de novo. Se quiser continuar acompanhando o ativo, crie outro alerta.

                Projeto educacional: os dados não constituem recomendação de investimento.
                """.formatted(
                usuario.getNome(),
                alerta.getAtivo().getTicker(),
                alerta.getAtivo().getNome(),
                verbo(alerta.getCondicao()),
                reais(alerta.getValorAlvo()),
                reais(cotacao.getPreco()),
                DATA_E_HORA.format(cotacao.getCotadoEm()),
                cotacao.getFonte());
    }

    private String verbo(CondicaoAlerta condicao) {
        return condicao == CondicaoAlerta.ACIMA ? "atingiu ou passou de" : "atingiu ou ficou abaixo de";
    }

    private String reais(BigDecimal valor) {
        return new DecimalFormat("'R$' #,##0.00##", DecimalFormatSymbols.getInstance(PT_BR)).format(valor);
    }
}
