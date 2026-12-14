package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.shared.EscalaMonetaria;

/**
 * Estimativa de IR sobre vendas de ações e FIIs (swing trade). Ações: 15%, isento se o total vendido
 * no mês for até R$ 20 mil. FIIs: 20%. Prejuízo só compensa na mesma modalidade e um mês isento não
 * consome o prejuízo guardado. Day trade só é sinalizado. Não substitui o cálculo oficial.
 */
public final class ApuradorDeImposto {

    public static final BigDecimal LIMITE_DE_ISENCAO_ACOES = new BigDecimal("20000.0000");
    public static final BigDecimal ALIQUOTA_ACOES = new BigDecimal("15");
    public static final BigDecimal ALIQUOTA_FII = new BigDecimal("20");

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final int CASAS_DO_IMPOSTO = 2;

    private ApuradorDeImposto() {
    }

    public static List<ImpostoDoMes> apurar(List<Transacao> transacoes) {
        Map<YearMonth, List<VendaApurada>> vendasPorMes = LivroDeOperacoes.apurar(transacoes).vendas().stream()
                .collect(Collectors.groupingBy(
                        venda -> YearMonth.from(venda.venda().getData()), TreeMap::new, Collectors.toList()));

        BigDecimal prejuizoDasAcoes = BigDecimal.ZERO;
        BigDecimal prejuizoDosFiis = BigDecimal.ZERO;
        List<ImpostoDoMes> meses = new ArrayList<>();
        for (Map.Entry<YearMonth, List<VendaApurada>> mes : vendasPorMes.entrySet()) {
            ApuracaoDaModalidade acoes = apurarModalidade(
                    vendasDe(mes.getValue(), TipoAtivo.ACAO), prejuizoDasAcoes, LIMITE_DE_ISENCAO_ACOES, ALIQUOTA_ACOES);
            ApuracaoDaModalidade fiis = apurarModalidade(
                    vendasDe(mes.getValue(), TipoAtivo.FII), prejuizoDosFiis, null, ALIQUOTA_FII);
            prejuizoDasAcoes = acoes.prejuizoAcumulado();
            prejuizoDosFiis = fiis.prejuizoAcumulado();
            meses.add(new ImpostoDoMes(
                    mes.getKey(),
                    acoes,
                    fiis,
                    EscalaMonetaria.preco(acoes.imposto().add(fiis.imposto())),
                    possiveisDayTrades(transacoes, mes.getKey())));
        }
        return List.copyOf(meses);
    }

    private static List<VendaApurada> vendasDe(List<VendaApurada> vendas, TipoAtivo tipo) {
        return vendas.stream().filter(venda -> venda.venda().getAtivo().getTipo() == tipo).toList();
    }

    private static ApuracaoDaModalidade apurarModalidade(
            List<VendaApurada> vendas, BigDecimal prejuizoAnterior, BigDecimal limiteDeIsencao, BigDecimal aliquota) {
        BigDecimal totalVendas = somar(vendas, VendaApurada::valorBruto);
        BigDecimal lucro = somar(vendas, VendaApurada::lucro);
        boolean isento = limiteDeIsencao != null && !vendas.isEmpty() && totalVendas.compareTo(limiteDeIsencao) <= 0;

        BigDecimal prejuizoAcumulado = prejuizoAnterior;
        BigDecimal compensado = BigDecimal.ZERO;
        BigDecimal base = BigDecimal.ZERO;
        BigDecimal imposto = BigDecimal.ZERO;
        if (lucro.signum() < 0) {
            prejuizoAcumulado = prejuizoAcumulado.add(lucro.negate());
        } else if (lucro.signum() > 0 && !isento) {
            compensado = prejuizoAcumulado.min(lucro);
            base = lucro.subtract(compensado);
            prejuizoAcumulado = prejuizoAcumulado.subtract(compensado);
            imposto = base.multiply(aliquota).divide(CEM, CASAS_DO_IMPOSTO, RoundingMode.HALF_UP);
        }

        return new ApuracaoDaModalidade(
                EscalaMonetaria.preco(totalVendas),
                EscalaMonetaria.preco(lucro),
                isento,
                EscalaMonetaria.preco(limiteDeIsencao),
                aliquota,
                EscalaMonetaria.preco(compensado),
                EscalaMonetaria.preco(base),
                EscalaMonetaria.preco(imposto),
                EscalaMonetaria.preco(prejuizoAcumulado));
    }

    private static BigDecimal somar(List<VendaApurada> vendas, Function<VendaApurada, BigDecimal> valor) {
        return vendas.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // dias do mês em que o mesmo ativo teve compra e venda
    private static List<PossivelDayTrade> possiveisDayTrades(List<Transacao> transacoes, YearMonth mes) {
        Map<PossivelDayTrade, List<TipoTransacao>> tiposPorDia = new LinkedHashMap<>();
        for (Transacao transacao : transacoes) {
            if (YearMonth.from(transacao.getData()).equals(mes)) {
                PossivelDayTrade dia = new PossivelDayTrade(transacao.getAtivo().getTicker(), transacao.getData());
                tiposPorDia.computeIfAbsent(dia, chave -> new ArrayList<>()).add(transacao.getTipo());
            }
        }
        return tiposPorDia.entrySet().stream()
                .filter(dia -> dia.getValue().contains(TipoTransacao.COMPRA) && dia.getValue().contains(TipoTransacao.VENDA))
                .map(Map.Entry::getKey)
                .sorted(Comparator.comparing((PossivelDayTrade dia) -> dia.data()).thenComparing(PossivelDayTrade::ticker))
                .toList();
    }
}
