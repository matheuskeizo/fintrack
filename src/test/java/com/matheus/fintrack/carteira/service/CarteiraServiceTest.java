package com.matheus.fintrack.carteira.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.USUARIO_ID;
import static com.matheus.fintrack.carteira.CarteiraFixtures.cotacao;
import static com.matheus.fintrack.carteira.CarteiraFixtures.posicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.PosicaoResponse;
import com.matheus.fintrack.carteira.dto.ResumoResponse;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.repository.PosicaoCarteiraRepository;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@ExtendWith(MockitoExtension.class)
class CarteiraServiceTest {

    @Mock
    private PosicaoCarteiraRepository repository;

    @Mock
    private CotacaoService cotacaoService;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo hglg11 = CotacaoFixtures.ativo("HGLG11", TipoAtivo.FII);
    private final Ativo vale3 = CotacaoFixtures.ativo("VALE3", TipoAtivo.ACAO);

    private CarteiraService service;

    @BeforeEach
    void configurar() {
        service = new CarteiraService(repository, cotacaoService);
    }

    @Test
    void deveValorizarAPosicaoComACotacaoAtual() {
        PosicaoCarteira posicaoPetr4 = posicao(petr4, 100, "10.0000", "50.0000");
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(posicaoPetr4), PageRequest.of(0, 20), 1));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000"));

        PaginaResponse<PosicaoResponse> pagina = service.listar(USUARIO_ID, 0, 20);

        assertThat(pagina.totalElementos()).isEqualTo(1);
        assertThat(pagina.conteudo()).hasSize(1);
        PosicaoResponse item = pagina.conteudo().get(0);
        assertThat(item.ticker()).isEqualTo("PETR4");
        assertThat(item.nome()).isEqualTo("Nome de PETR4");
        assertThat(item.tipo()).isEqualTo(TipoAtivo.ACAO);
        assertThat(item.quantidade()).isEqualTo(100);
        assertThat(item.precoMedio()).isEqualTo(new BigDecimal("10.0000"));
        assertThat(item.custoTotal()).isEqualTo(new BigDecimal("1000.0000"));
        assertThat(item.precoAtual()).isEqualByComparingTo("12");
        assertThat(item.valorAtual()).isEqualTo(new BigDecimal("1200.0000"));
        assertThat(item.lucroNaoRealizado()).isEqualTo(new BigDecimal("200.0000"));
        assertThat(item.lucroNaoRealizadoPercentual()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(item.lucroRealizado()).isEqualTo(new BigDecimal("50.0000"));
        assertThat(item.cotacaoDesatualizada()).isFalse();
    }

    @Test
    void deveCalcularPrejuizoNaoRealizadoNegativo() {
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(posicao(hglg11, 10, "150.0000", "0.0000")), PageRequest.of(0, 20), 1));
        when(cotacaoService.buscarAtual("HGLG11")).thenReturn(cotacao("HGLG11", TipoAtivo.FII, "140.0000"));

        PosicaoResponse item = service.listar(USUARIO_ID, 0, 20).conteudo().get(0);

        assertThat(item.lucroNaoRealizado()).isEqualTo(new BigDecimal("-100.0000"));
        assertThat(item.lucroNaoRealizadoPercentual()).isEqualTo(new BigDecimal("-6.6667"));
    }

    @Test
    void devePedirAPaginaOrdenadaPorTicker() {
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 0));

        service.listar(USUARIO_ID, 2, 5);

        ArgumentCaptor<Pageable> pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUsuarioIdAndQuantidadeGreaterThan(eq(USUARIO_ID), eq(0L), pedido.capture());
        assertThat(pedido.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pedido.getValue().getPageSize()).isEqualTo(5);
        assertThat(pedido.getValue().getSort().getOrderFor("ativo.ticker")).isNotNull();
    }

    @Test
    void deveManterAPosicaoSemPrecosQuandoOProvedorEstaIndisponivel() {
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(posicao(petr4, 100, "10.0000", "50.0000")), PageRequest.of(0, 20), 1));
        when(cotacaoService.buscarAtual("PETR4")).thenThrow(new ProviderIndisponivelException("fora do ar"));

        PosicaoResponse item = service.listar(USUARIO_ID, 0, 20).conteudo().get(0);

        assertThat(item.quantidade()).isEqualTo(100);
        assertThat(item.custoTotal()).isEqualTo(new BigDecimal("1000.0000"));
        assertThat(item.lucroRealizado()).isEqualTo(new BigDecimal("50.0000"));
        assertThat(item.precoAtual()).isNull();
        assertThat(item.valorAtual()).isNull();
        assertThat(item.lucroNaoRealizado()).isNull();
        assertThat(item.lucroNaoRealizadoPercentual()).isNull();
        assertThat(item.cotacaoDesatualizada()).isFalse();
    }

    @Test
    void deveManterAPosicaoSemPrecosQuandoOAtivoNaoTemCotacao() {
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(posicao(petr4, 100, "10.0000", "0.0000")), PageRequest.of(0, 20), 1));
        when(cotacaoService.buscarAtual("PETR4")).thenThrow(new AtivoNaoEncontradoException("PETR4"));

        PosicaoResponse item = service.listar(USUARIO_ID, 0, 20).conteudo().get(0);

        assertThat(item.precoAtual()).isNull();
        assertThat(item.valorAtual()).isNull();
    }

    @Test
    void deveSinalizarCotacaoDesatualizadaNaPosicao() {
        when(repository.findByUsuarioIdAndQuantidadeGreaterThan(
                eq(USUARIO_ID), eq(0L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(posicao(petr4, 100, "10.0000", "0.0000")), PageRequest.of(0, 20), 1));
        when(cotacaoService.buscarAtual("PETR4"))
                .thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000", true));

        PosicaoResponse item = service.listar(USUARIO_ID, 0, 20).conteudo().get(0);

        assertThat(item.cotacaoDesatualizada()).isTrue();
        assertThat(item.precoAtual()).isEqualByComparingTo("12");
    }

    @Test
    void deveRecusarPaginacaoInvalidaSemConsultarNada() {
        assertThatThrownBy(() -> service.listar(USUARIO_ID, -1, 20)).isInstanceOf(ParametroInvalidoException.class);
        assertThatThrownBy(() -> service.listar(USUARIO_ID, 0, 101)).isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repository, cotacaoService);
    }

    @Test
    void deveCalcularOResumoEmReaisEDolares() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(
                posicao(petr4, 100, "10.0000", "50.0000"),
                posicao(hglg11, 10, "150.0000", "0.0000"),
                posicao(vale3, 0, "0.0000", "30.0000")));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000"));
        when(cotacaoService.buscarAtual("HGLG11")).thenReturn(cotacao("HGLG11", TipoAtivo.FII, "140.0000"));
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.posicoesAbertas()).isEqualTo(2);
        assertThat(resumo.posicoesSemCotacao()).isZero();
        assertThat(resumo.cotacoesDesatualizadas()).isFalse();
        assertThat(resumo.emReais().totalInvestido()).isEqualTo(new BigDecimal("2500.0000"));
        assertThat(resumo.emReais().valorAtual()).isEqualTo(new BigDecimal("2600.0000"));
        assertThat(resumo.emReais().lucroNaoRealizado()).isEqualTo(new BigDecimal("100.0000"));
        assertThat(resumo.emReais().lucroNaoRealizadoPercentual()).isEqualTo(new BigDecimal("4.0000"));
        assertThat(resumo.emReais().lucroRealizado()).isEqualTo(new BigDecimal("80.0000"));
        assertThat(resumo.emReais().lucroTotal()).isEqualTo(new BigDecimal("180.0000"));
        assertThat(resumo.cotacaoDolar()).isEqualByComparingTo("5");
        assertThat(resumo.emDolares().totalInvestido()).isEqualTo(new BigDecimal("500.0000"));
        assertThat(resumo.emDolares().valorAtual()).isEqualTo(new BigDecimal("520.0000"));
        assertThat(resumo.emDolares().lucroNaoRealizado()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(resumo.emDolares().lucroNaoRealizadoPercentual()).isEqualTo(new BigDecimal("4.0000"));
        assertThat(resumo.emDolares().lucroRealizado()).isEqualTo(new BigDecimal("16.0000"));
        assertThat(resumo.emDolares().lucroTotal()).isEqualTo(new BigDecimal("36.0000"));
        verify(cotacaoService, never()).buscarAtual("VALE3");
    }

    @Test
    void deveExcluirDosTotaisAsPosicoesSemCotacaoEContaLas() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(
                posicao(petr4, 100, "10.0000", "50.0000"),
                posicao(hglg11, 10, "150.0000", "0.0000")));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000"));
        when(cotacaoService.buscarAtual("HGLG11")).thenThrow(new ProviderIndisponivelException("fora do ar"));
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.posicoesAbertas()).isEqualTo(2);
        assertThat(resumo.posicoesSemCotacao()).isEqualTo(1);
        assertThat(resumo.emReais().totalInvestido()).isEqualTo(new BigDecimal("1000.0000"));
        assertThat(resumo.emReais().valorAtual()).isEqualTo(new BigDecimal("1200.0000"));
        assertThat(resumo.emReais().lucroNaoRealizado()).isEqualTo(new BigDecimal("200.0000"));
        assertThat(resumo.emReais().lucroNaoRealizadoPercentual()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(resumo.emReais().lucroRealizado()).isEqualTo(new BigDecimal("50.0000"));
    }

    @Test
    void deveOmitirOsValoresEmDolarQuandoACotacaoDoDolarEstaIndisponivel() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(posicao(petr4, 100, "10.0000", "50.0000")));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000"));
        when(cotacaoService.buscarDolar()).thenThrow(new ProviderIndisponivelException("fora do ar"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.cotacaoDolar()).isNull();
        assertThat(resumo.emDolares()).isNull();
        assertThat(resumo.emReais().valorAtual()).isEqualTo(new BigDecimal("1200.0000"));
    }

    @Test
    void deveTratarCotacaoDoDolarZeradaComoIndisponivel() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of());
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "0"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.cotacaoDolar()).isNull();
        assertThat(resumo.emDolares()).isNull();
    }

    @Test
    void deveSinalizarQuandoODolarEstaDesatualizado() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(posicao(petr4, 100, "10.0000", "0.0000")));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000"));
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000", true));

        assertThat(service.resumo(USUARIO_ID).cotacoesDesatualizadas()).isTrue();
    }

    @Test
    void deveSinalizarQuandoAlgumaCotacaoDeAtivoEstaDesatualizada() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(posicao(petr4, 100, "10.0000", "0.0000")));
        when(cotacaoService.buscarAtual("PETR4")).thenReturn(cotacao("PETR4", TipoAtivo.ACAO, "12.0000", true));
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000"));

        assertThat(service.resumo(USUARIO_ID).cotacoesDesatualizadas()).isTrue();
    }

    @Test
    void deveRetornarResumoZeradoParaCarteiraVazia() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of());
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.posicoesAbertas()).isZero();
        assertThat(resumo.posicoesSemCotacao()).isZero();
        assertThat(resumo.emReais().totalInvestido()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(resumo.emReais().valorAtual()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(resumo.emReais().lucroTotal()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(resumo.emReais().lucroNaoRealizadoPercentual()).isNull();
        assertThat(resumo.emDolares().totalInvestido()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveContarSomenteOLucroRealizadoQuandoTodasAsPosicoesEstaoEncerradas() {
        when(repository.findByUsuarioId(USUARIO_ID)).thenReturn(List.of(posicao(vale3, 0, "0.0000", "30.0000")));
        when(cotacaoService.buscarDolar()).thenReturn(cotacao("USD-BRL", TipoAtivo.MOEDA, "5.0000"));

        ResumoResponse resumo = service.resumo(USUARIO_ID);

        assertThat(resumo.posicoesAbertas()).isZero();
        assertThat(resumo.emReais().lucroRealizado()).isEqualTo(new BigDecimal("30.0000"));
        assertThat(resumo.emReais().lucroTotal()).isEqualTo(new BigDecimal("30.0000"));
        assertThat(resumo.emDolares().lucroRealizado()).isEqualTo(new BigDecimal("6.0000"));
        verify(cotacaoService, never()).buscarAtual("VALE3");
    }
}
