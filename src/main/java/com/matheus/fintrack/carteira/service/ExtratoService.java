package com.matheus.fintrack.carteira.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.Ticker;
import com.matheus.fintrack.carteira.dto.DetalheDaVendaResponse;
import com.matheus.fintrack.carteira.dto.ExtratoResponse;
import com.matheus.fintrack.carteira.dto.LinhaDoExtratoResponse;
import com.matheus.fintrack.carteira.dto.ResumoDoExtratoResponse;
import com.matheus.fintrack.carteira.model.LivroDeOperacoes;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.carteira.model.VendaApurada;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Paginacao;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

/**
 * Histórico de transações com o lucro de cada venda. Refaz o histórico inteiro e só depois filtra e
 * pagina em memória, porque o lucro de uma venda depende de tudo que veio antes.
 */
@Service
public class ExtratoService {

    private final TransacaoRepository repositorio;

    public ExtratoService(TransacaoRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public ExtratoResponse extrato(
            Long usuarioId, String ticker, TipoTransacao tipo, LocalDate de, LocalDate ate, int pagina, int tamanho) {
        Paginacao.validar(pagina, tamanho);
        if (de != null && ate != null && de.isAfter(ate)) {
            throw new ParametroInvalidoException("A data inicial ('de') não pode ser posterior à data final ('ate').");
        }
        String tickerFiltrado = ticker == null || ticker.isBlank() ? null : new Ticker(ticker).valor();

        List<Transacao> todas = repositorio.findByUsuarioIdOrderByIdAsc(usuarioId);
        LivroDeOperacoes livro = LivroDeOperacoes.apurar(todas);

        // mais recentes primeiro: inverte a ordem de registro e reordena por data (empate mantém essa ordem)
        List<Transacao> maisRecentesPrimeiro = new ArrayList<>(todas);
        Collections.reverse(maisRecentesPrimeiro);
        maisRecentesPrimeiro.sort(Comparator.comparing(Transacao::getData).reversed());

        List<LinhaDoExtratoResponse> linhas = maisRecentesPrimeiro.stream()
                .filter(transacao -> tickerFiltrado == null || transacao.getAtivo().getTicker().equals(tickerFiltrado))
                .filter(transacao -> tipo == null || transacao.getTipo() == tipo)
                .filter(transacao -> de == null || !transacao.getData().isBefore(de))
                .filter(transacao -> ate == null || !transacao.getData().isAfter(ate))
                .map(transacao -> linha(transacao, livro))
                .toList();

        return new ExtratoResponse(resumo(linhas), pagina(linhas, pagina, tamanho));
    }

    private LinhaDoExtratoResponse linha(Transacao transacao, LivroDeOperacoes livro) {
        Ativo ativo = transacao.getAtivo();
        BigDecimal unidades = BigDecimal.valueOf(transacao.getQuantidade());
        DetalheDaVendaResponse detalhe = null;
        BigDecimal valorTotal;
        if (transacao.getTipo() == TipoTransacao.VENDA) {
            VendaApurada venda = livro.daVenda(transacao)
                    .orElseThrow(() -> new IllegalStateException("Venda sem apuração: transação " + transacao.getId()));
            valorTotal = venda.valorLiquido();
            detalhe = new DetalheDaVendaResponse(
                    venda.precoMedioPago(),
                    venda.custoDaVenda(),
                    venda.valorLiquido(),
                    venda.lucro(),
                    percentualSobreOCusto(venda));
        } else {
            valorTotal = EscalaMonetaria.preco(transacao.getPreco().multiply(unidades).add(transacao.getTaxas()));
        }
        return new LinhaDoExtratoResponse(
                transacao.getId(),
                ativo.getTicker(),
                ativo.getNome(),
                ativo.getTipo(),
                transacao.getTipo(),
                transacao.getQuantidade(),
                transacao.getPreco(),
                transacao.getTaxas(),
                valorTotal,
                transacao.getData(),
                detalhe);
    }

    private BigDecimal percentualSobreOCusto(VendaApurada venda) {
        if (venda.custoDaVenda().signum() == 0) {
            return null;
        }
        return EscalaMonetaria.percentual(venda.lucro().multiply(BigDecimal.valueOf(100))
                .divide(venda.custoDaVenda(), EscalaMonetaria.CASAS_PERCENTUAL, EscalaMonetaria.ARREDONDAMENTO));
    }

    private ResumoDoExtratoResponse resumo(List<LinhaDoExtratoResponse> linhas) {
        int compras = 0;
        int vendas = 0;
        BigDecimal comprado = BigDecimal.ZERO;
        BigDecimal vendido = BigDecimal.ZERO;
        BigDecimal custo = BigDecimal.ZERO;
        BigDecimal lucro = BigDecimal.ZERO;
        BigDecimal taxas = BigDecimal.ZERO;
        for (LinhaDoExtratoResponse linha : linhas) {
            taxas = taxas.add(linha.taxas());
            if (linha.tipo() == TipoTransacao.COMPRA) {
                compras++;
                comprado = comprado.add(linha.valorTotal());
            } else {
                vendas++;
                vendido = vendido.add(linha.venda().valorRecebido());
                custo = custo.add(linha.venda().custoDaVenda());
                lucro = lucro.add(linha.venda().lucro());
            }
        }
        return new ResumoDoExtratoResponse(
                compras,
                vendas,
                EscalaMonetaria.preco(comprado),
                EscalaMonetaria.preco(vendido),
                EscalaMonetaria.preco(custo),
                EscalaMonetaria.preco(lucro),
                EscalaMonetaria.preco(taxas));
    }

    private PaginaResponse<LinhaDoExtratoResponse> pagina(List<LinhaDoExtratoResponse> linhas, int pagina, int tamanho) {
        long total = linhas.size();
        int inicio = (int) Math.min((long) pagina * tamanho, total);
        int fim = (int) Math.min((long) inicio + tamanho, total);
        int totalDePaginas = (int) ((total + tamanho - 1) / tamanho);
        return new PaginaResponse<>(List.copyOf(linhas.subList(inicio, fim)), pagina, tamanho, total, totalDePaginas);
    }
}
