package com.matheus.fintrack.carteira.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.excecao.VendaAcimaDaPosicaoException;

/**
 * Calcula a posição e o lucro de um ativo pelo preço médio. Taxa de compra entra no custo,
 * taxa de venda abate o que foi recebido.
 */
public final class CalculadoraDePosicao {

    private static final Comparator<Transacao> ORDEM_CRONOLOGICA = Comparator
            .comparing(Transacao::getData)
            .thenComparing(transacao -> transacao.getTipo() == TipoTransacao.VENDA ? 1 : 0);

    private CalculadoraDePosicao() {
    }

    public static ResultadoPosicao calcular(List<Transacao> transacoes) {
        return apurar(transacoes).posicao();
    }

    public static ApuracaoDoAtivo apurar(List<Transacao> transacoes) {
        long quantidade = 0;
        BigDecimal custoTotal = BigDecimal.ZERO;
        BigDecimal lucroRealizado = BigDecimal.ZERO;
        List<VendaApurada> vendas = new ArrayList<>();

        for (Transacao transacao : transacoes.stream().sorted(ORDEM_CRONOLOGICA).toList()) {
            if (transacao.getTipo() == TipoTransacao.COMPRA) {
                BigDecimal valorDaCompra = transacao.getPreco().multiply(BigDecimal.valueOf(transacao.getQuantidade()));
                custoTotal = custoTotal.add(valorDaCompra).add(transacao.getTaxas());
                quantidade += transacao.getQuantidade();
                continue;
            }
            if (transacao.getQuantidade() > quantidade) {
                throw new VendaAcimaDaPosicaoException(
                        transacao.getAtivo().getTicker(), transacao.getData(), quantidade, transacao.getQuantidade());
            }
            VendaApurada venda = apurarVenda(transacao, quantidade, custoTotal);
            vendas.add(venda);
            lucroRealizado = lucroRealizado.add(venda.lucro());
            quantidade -= transacao.getQuantidade();
            custoTotal = quantidade == 0 ? BigDecimal.ZERO : custoTotal.subtract(venda.custoDaVenda());
        }

        BigDecimal precoMedioFinal = quantidade == 0
                ? BigDecimal.ZERO
                : custoTotal.divide(BigDecimal.valueOf(quantidade), EscalaMonetaria.CASAS_PRECO, RoundingMode.HALF_UP);
        ResultadoPosicao posicao = new ResultadoPosicao(
                quantidade, EscalaMonetaria.preco(precoMedioFinal), EscalaMonetaria.preco(lucroRealizado));
        return new ApuracaoDoAtivo(posicao, List.copyOf(vendas));
    }

    private static VendaApurada apurarVenda(Transacao venda, long quantidadeEmCarteira, BigDecimal custoTotal) {
        BigDecimal unidades = BigDecimal.valueOf(venda.getQuantidade());
        BigDecimal emCarteira = BigDecimal.valueOf(quantidadeEmCarteira);
        // vendeu tudo: leva o custo inteiro; senão multiplica antes de dividir pra não perder precisão
        BigDecimal custoDaVenda = venda.getQuantidade() == quantidadeEmCarteira
                ? EscalaMonetaria.preco(custoTotal)
                : custoTotal.multiply(unidades).divide(emCarteira, EscalaMonetaria.CASAS_PRECO, RoundingMode.HALF_UP);
        BigDecimal precoMedioPago = custoTotal.divide(emCarteira, EscalaMonetaria.CASAS_PRECO, RoundingMode.HALF_UP);
        BigDecimal valorBruto = EscalaMonetaria.preco(venda.getPreco().multiply(unidades));
        BigDecimal valorLiquido = EscalaMonetaria.preco(valorBruto.subtract(venda.getTaxas()));
        BigDecimal lucro = valorLiquido.subtract(custoDaVenda);
        return new VendaApurada(venda, precoMedioPago, custoDaVenda, valorBruto, valorLiquido, lucro);
    }
}
