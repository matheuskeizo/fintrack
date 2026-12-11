package com.matheus.fintrack.cotacao.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.cotacao;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.ativo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.ativo.service.AtivoService;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;

@ExtendWith(MockitoExtension.class)
class ResolvedorDeAtivoTest {

    @Mock
    private AtivoRepository ativoRepository;

    @Mock
    private AtivoService ativoService;

    @Mock
    private CotacaoService cotacaoService;

    private final Ativo petr4 = ativo("PETR4", TipoAtivo.ACAO);
    private ResolvedorDeAtivo resolvedor;

    @BeforeEach
    void configurar() {
        resolvedor = new ResolvedorDeAtivo(ativoRepository, ativoService, cotacaoService);
    }

    @Test
    void deveDevolverOAtivoJaCadastradoSemConsultarCotacao() {
        when(ativoRepository.findByTicker("PETR4")).thenReturn(Optional.of(petr4));

        assertThat(resolvedor.resolver(SimboloCotacao.de("PETR4"))).isSameAs(petr4);

        verifyNoInteractions(cotacaoService, ativoService);
    }

    @Test
    void deveCriarOAtivoAPartirDaCotacaoQuandoAindaNaoExiste() {
        when(ativoRepository.findByTicker("PETR4")).thenReturn(Optional.empty());
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "38.52"));
        when(ativoService.obterOuCriar("PETR4", "Nome de PETR4", TipoAtivo.ACAO)).thenReturn(petr4);

        assertThat(resolvedor.resolver(SimboloCotacao.de("PETR4"))).isSameAs(petr4);
    }

    @Test
    void deveResolverODolarComoMoeda() {
        Ativo dolar = ativo("USD-BRL", TipoAtivo.MOEDA);
        when(ativoRepository.findByTicker("USD-BRL")).thenReturn(Optional.empty());
        when(cotacaoService.buscarAtual("USD-BRL")).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.4321"));
        when(ativoService.obterOuCriar("USD-BRL", "Nome de USD-BRL", TipoAtivo.MOEDA)).thenReturn(dolar);

        assertThat(resolvedor.resolver(SimboloCotacao.DOLAR)).isSameAs(dolar);
    }

    @Test
    void naoDeveCriarNadaQuandoOTickerNaoExisteNoProvedor() {
        when(ativoRepository.findByTicker("PETR4")).thenReturn(Optional.empty());
        when(cotacaoService.buscarAtual("PETR4")).thenThrow(new AtivoNaoEncontradoException("PETR4"));

        assertThatThrownBy(() -> resolvedor.resolver(SimboloCotacao.de("PETR4")))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verify(ativoService, never()).obterOuCriar(any(), any(), any());
    }
}
