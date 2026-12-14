package com.matheus.fintrack.carteira.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.matheus.fintrack.carteira.dto.ImpostoAnualResponse;
import com.matheus.fintrack.carteira.dto.ImpostoMensalResponse;
import com.matheus.fintrack.carteira.dto.ModalidadeDoImpostoResponse;
import com.matheus.fintrack.carteira.dto.PossivelDayTradeResponse;
import com.matheus.fintrack.carteira.model.ApuracaoDaModalidade;
import com.matheus.fintrack.carteira.model.ApuradorDeImposto;
import com.matheus.fintrack.carteira.model.ImpostoDoMes;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Fuso;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

@Service
public class ImpostoService {

    static final int PRIMEIRO_ANO_ACEITO = 2000;

    static final String AVISO = "Estimativa educativa, com regras simplificadas: considera só vendas comuns (swing trade) de "
            + "ações e FIIs, a partir das transações registradas aqui. Não considera day trade, imposto retido na fonte, "
            + "valor mínimo do DARF, ETFs, BDRs, desdobramentos nem bonificações. Não substitui o cálculo oficial "
            + "(programa da Receita Federal) nem um contador.";

    private final TransacaoRepository repositorio;
    private final Clock relogio;

    public ImpostoService(TransacaoRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public ImpostoAnualResponse apurar(Long usuarioId, Integer ano) {
        int anoAtual = LocalDate.now(relogio.withZone(Fuso.SAO_PAULO)).getYear();
        int anoConsultado = ano == null ? anoAtual : ano;
        if (anoConsultado < PRIMEIRO_ANO_ACEITO || anoConsultado > anoAtual) {
            throw new ParametroInvalidoException(
                    "O parâmetro 'ano' deve estar entre %d e %d.".formatted(PRIMEIRO_ANO_ACEITO, anoAtual));
        }

        // prejuízo de meses/anos anteriores abate o lucro de depois, então apura desde a primeira venda
        List<ImpostoMensalResponse> meses = new ArrayList<>(ApuradorDeImposto.apurar(repositorio.findByUsuarioIdOrderByIdAsc(usuarioId))
                .stream()
                .filter(mes -> mes.mes().getYear() == anoConsultado)
                .map(this::paraMes)
                .toList());
        Collections.reverse(meses);

        BigDecimal total = meses.stream().map(ImpostoMensalResponse::impostoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ImpostoAnualResponse(anoConsultado, EscalaMonetaria.preco(total), List.copyOf(meses), AVISO);
    }

    private ImpostoMensalResponse paraMes(ImpostoDoMes mes) {
        return new ImpostoMensalResponse(
                mes.mes().toString(),
                paraModalidade(mes.acoes()),
                paraModalidade(mes.fiis()),
                mes.impostoTotal(),
                mes.possiveisDayTrades().stream()
                        .map(dia -> new PossivelDayTradeResponse(dia.ticker(), dia.data()))
                        .toList());
    }

    private ModalidadeDoImpostoResponse paraModalidade(ApuracaoDaModalidade modalidade) {
        return new ModalidadeDoImpostoResponse(
                modalidade.totalVendas(),
                modalidade.lucro(),
                modalidade.isento(),
                modalidade.limiteDeIsencao(),
                modalidade.aliquotaPercentual(),
                modalidade.prejuizoCompensado(),
                modalidade.baseDeCalculo(),
                modalidade.imposto(),
                modalidade.prejuizoAcumulado());
    }
}
