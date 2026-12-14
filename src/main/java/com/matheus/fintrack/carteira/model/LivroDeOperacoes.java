package com.matheus.fintrack.carteira.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class LivroDeOperacoes {

    private static final Comparator<VendaApurada> POR_DATA_E_TICKER = Comparator
            .comparing((VendaApurada venda) -> venda.venda().getData())
            .thenComparing(venda -> venda.venda().getAtivo().getTicker());

    private final List<VendaApurada> vendas;
    private final Map<Transacao, VendaApurada> vendaPorTransacao;

    private LivroDeOperacoes(List<VendaApurada> vendas, Map<Transacao, VendaApurada> vendaPorTransacao) {
        this.vendas = vendas;
        this.vendaPorTransacao = vendaPorTransacao;
    }

    public static LivroDeOperacoes apurar(List<Transacao> transacoes) {
        Map<String, List<Transacao>> porAtivo = new LinkedHashMap<>();
        for (Transacao transacao : transacoes) {
            porAtivo.computeIfAbsent(transacao.getAtivo().getTicker(), ticker -> new ArrayList<>()).add(transacao);
        }

        List<VendaApurada> todas = new ArrayList<>();
        Map<Transacao, VendaApurada> porTransacao = new IdentityHashMap<>();
        for (List<Transacao> doAtivo : porAtivo.values()) {
            for (VendaApurada venda : CalculadoraDePosicao.apurar(doAtivo).vendas()) {
                todas.add(venda);
                porTransacao.put(venda.venda(), venda);
            }
        }
        todas.sort(POR_DATA_E_TICKER);
        return new LivroDeOperacoes(List.copyOf(todas), porTransacao);
    }

    public List<VendaApurada> vendas() {
        return vendas;
    }

    public Optional<VendaApurada> daVenda(Transacao venda) {
        return Optional.ofNullable(vendaPorTransacao.get(venda));
    }
}
