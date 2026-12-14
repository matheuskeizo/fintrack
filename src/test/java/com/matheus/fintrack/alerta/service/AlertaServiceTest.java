package com.matheus.fintrack.alerta.service;

import static com.matheus.fintrack.alerta.AlertaFixtures.AGORA;
import static com.matheus.fintrack.alerta.AlertaFixtures.USUARIO_ID;
import static com.matheus.fintrack.alerta.AlertaFixtures.alerta;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.ativo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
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
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.alerta.dto.AlertaRequest;
import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.mapper.AlertaMapperImpl;
import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.alerta.repository.AlertaRepository;
import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.service.ResolvedorDeAtivo;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AlertaNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.LimiteDeAlertasException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;

@ExtendWith(MockitoExtension.class)
class AlertaServiceTest {

    private static final int LIMITE = 20;

    @Mock
    private AlertaRepository repository;

    @Mock
    private ResolvedorDeAtivo resolvedorDeAtivo;

    private final Ativo petr4 = ativo("PETR4", TipoAtivo.ACAO);
    private AlertaService service;

    @BeforeEach
    void configurar() {
        service = new AlertaService(
                repository,
                resolvedorDeAtivo,
                new AlertaMapperImpl(),
                new AlertaProperties(LIMITE, Duration.ofDays(5), "alertas@fintrack.local"),
                Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveCriarOAlertaAtivoComOValorAlvoEmQuatroCasas() {
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn(0L);
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        when(repository.save(any(Alerta.class))).thenAnswer(chamada -> {
            Alerta salvo = chamada.getArgument(0);
            ReflectionTestUtils.setField(salvo, "id", 5L);
            return salvo;
        });

        AlertaResponse resposta = service.criar(USUARIO_ID, new AlertaRequest(
                "PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.5")));

        ArgumentCaptor<Alerta> salvo = ArgumentCaptor.forClass(Alerta.class);
        verify(repository).save(salvo.capture());
        assertThat(salvo.getValue().getUsuarioId()).isEqualTo(USUARIO_ID);
        assertThat(salvo.getValue().getAtivo()).isSameAs(petr4);
        assertThat(salvo.getValue().getCondicao()).isEqualTo(CondicaoAlerta.ACIMA);
        assertThat(salvo.getValue().getValorAlvo()).isEqualTo(new BigDecimal("40.5000"));
        assertThat(resposta.id()).isEqualTo(5L);
        assertThat(resposta.ticker()).isEqualTo("PETR4");
        assertThat(resposta.ativa()).isTrue();
        assertThat(resposta.criadoEm()).isEqualTo(AGORA);
        assertThat(resposta.disparadoEm()).isNull();
        assertThat(resposta.precoNoDisparo()).isNull();
    }

    @Test
    void deveNormalizarOTickerInformado() {
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn(0L);
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        when(repository.save(any(Alerta.class))).thenAnswer(chamada -> chamada.getArgument(0));

        service.criar(USUARIO_ID, new AlertaRequest("  petr4 ", CondicaoAlerta.ABAIXO, new BigDecimal("30")));

        verify(resolvedorDeAtivo).resolver(new SimboloCotacao("PETR4", TipoAtivo.ACAO));
    }

    @Test
    void deveAceitarAlertaParaODolar() {
        Ativo dolar = ativo("USD-BRL", TipoAtivo.MOEDA);
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn(0L);
        when(resolvedorDeAtivo.resolver(SimboloCotacao.DOLAR)).thenReturn(dolar);
        when(repository.save(any(Alerta.class))).thenAnswer(chamada -> chamada.getArgument(0));

        AlertaResponse resposta = service.criar(
                USUARIO_ID, new AlertaRequest("dolar", CondicaoAlerta.ACIMA, new BigDecimal("6.0000")));

        assertThat(resposta.ticker()).isEqualTo("USD-BRL");
    }

    @Test
    void deveRecusarQuandoOUsuarioJaTemOLimiteDeAlertasAtivos() {
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn((long) LIMITE);

        assertThatThrownBy(() -> service.criar(
                USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40"))))
                .isInstanceOf(LimiteDeAlertasException.class)
                .hasMessageContaining("20");

        verifyNoInteractions(resolvedorDeAtivo);
        verify(repository, never()).save(any());
    }

    @Test
    void deveAceitarOVigesimoAlertaQuandoOUsuarioTemDezenoveAtivos() {
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn(LIMITE - 1L);
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        when(repository.save(any(Alerta.class))).thenAnswer(chamada -> chamada.getArgument(0));

        assertThat(service.criar(USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40"))))
                .isNotNull();
    }

    @Test
    void deveRecusarTickerInvalidoSemConsultarNada() {
        assertThatThrownBy(() -> service.criar(
                USUARIO_ID, new AlertaRequest("XYZ", CondicaoAlerta.ACIMA, new BigDecimal("40"))))
                .isInstanceOf(TickerInvalidoException.class);

        verifyNoInteractions(repository, resolvedorDeAtivo);
    }

    @Test
    void naoDeveGravarQuandoOAtivoNaoExisteNoProvedor() {
        when(repository.countByUsuarioIdAndAtivaTrue(USUARIO_ID)).thenReturn(0L);
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenThrow(new AtivoNaoEncontradoException("PETR4"));

        assertThatThrownBy(() -> service.criar(
                USUARIO_ID, new AlertaRequest("PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40"))))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void deveListarOsAlertasDoUsuarioDoMaisNovoParaOMaisAntigo() {
        Alerta alerta = alerta(3, petr4, CondicaoAlerta.ACIMA, "40.00");
        when(repository.findByUsuarioId(eq(USUARIO_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alerta), PageRequest.of(1, 5), 6));

        PaginaResponse<AlertaResponse> pagina = service.listar(USUARIO_ID, 1, 5);

        ArgumentCaptor<Pageable> pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUsuarioId(eq(USUARIO_ID), pedido.capture());
        assertThat(pedido.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pedido.getValue().getPageSize()).isEqualTo(5);
        assertThat(pedido.getValue().getSort().getOrderFor("id").isDescending()).isTrue();
        assertThat(pagina.conteudo()).hasSize(1);
        assertThat(pagina.conteudo().get(0).id()).isEqualTo(3L);
        assertThat(pagina.conteudo().get(0).ticker()).isEqualTo("PETR4");
        assertThat(pagina.totalElementos()).isEqualTo(6);
    }

    @Test
    void deveRecusarPaginacaoInvalidaSemConsultarNada() {
        assertThatThrownBy(() -> service.listar(USUARIO_ID, 0, 101)).isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void deveRemoverOAlertaDoProprioUsuario() {
        when(repository.deleteByIdAndUsuarioId(3L, USUARIO_ID)).thenReturn(1L);

        service.remover(USUARIO_ID, 3L);

        verify(repository).deleteByIdAndUsuarioId(3L, USUARIO_ID);
    }

    @Test
    void deveRecusarRemoverAlertaInexistenteOuDeOutroUsuario() {
        when(repository.deleteByIdAndUsuarioId(3L, USUARIO_ID)).thenReturn(0L);

        assertThatThrownBy(() -> service.remover(USUARIO_ID, 3L))
                .isInstanceOf(AlertaNaoEncontradoException.class)
                .hasMessageContaining("3");
    }
}
