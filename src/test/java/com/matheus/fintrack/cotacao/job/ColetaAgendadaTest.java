package com.matheus.fintrack.cotacao.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;
import com.matheus.fintrack.config.ColetaProperties;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.service.CalendarioB3;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

@ExtendWith(MockitoExtension.class)
class ColetaAgendadaTest {

    private static final Instant QUINTA_NO_PREGAO = Instant.parse("2026-11-19T17:00:00Z");
    private static final Instant SABADO_NO_PREGAO = Instant.parse("2026-11-21T17:00:00Z");
    private static final Instant QUINTA_ANTES_DA_ABERTURA = Instant.parse("2026-11-19T12:00:00Z");
    private static final CalendarioB3 CALENDARIO =
            new CalendarioB3(LocalTime.of(10, 0), LocalTime.of(18, 30), Set.of());

    @Mock
    private CotacaoService cotacaoService;

    @Mock
    private AtivoRepository ativoRepository;

    @AfterEach
    void limparSinalizacaoDeInterrupcao() {
        Thread.interrupted();
    }

    @Test
    void deveColetarODolarEOsAtivosCadastradosEmOrdem() {
        quandoExistem(List.of(
                CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO),
                CotacaoFixtures.ativo("HGLG11", TipoAtivo.FII)), 2);

        job(QUINTA_NO_PREGAO, Duration.ZERO, 20).coletar();

        InOrder ordem = inOrder(cotacaoService);
        ordem.verify(cotacaoService).coletar("USD-BRL", TipoAtivo.MOEDA);
        ordem.verify(cotacaoService).coletar("PETR4", TipoAtivo.ACAO);
        ordem.verify(cotacaoService).coletar("HGLG11", TipoAtivo.FII);
        verifyNoMoreInteractions(cotacaoService);
    }

    @Test
    void deveBuscarSoAcoesEFiisLimitandoAoMaximoPorCiclo() {
        quandoExistem(List.of(CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO)), 1);

        job(QUINTA_NO_PREGAO, Duration.ZERO, 7).coletar();

        ArgumentCaptor<Pageable> paginacao = ArgumentCaptor.forClass(Pageable.class);
        verify(ativoRepository).findByTipoIn(eq(List.of(TipoAtivo.ACAO, TipoAtivo.FII)), paginacao.capture());
        assertThat(paginacao.getValue().getPageNumber()).isZero();
        assertThat(paginacao.getValue().getPageSize()).isEqualTo(7);
        assertThat(paginacao.getValue().getSort().getOrderFor("id")).isNotNull();
    }

    @Test
    void deveColetarSoOMaximoQuandoHaMaisAtivosCadastradosQueOLimite() {
        Page<Ativo> pagina = new PageImpl<>(
                List.of(CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO)), PageRequest.of(0, 1), 5);
        when(ativoRepository.findByTipoIn(any(), any())).thenReturn(pagina);

        job(QUINTA_NO_PREGAO, Duration.ZERO, 1).coletar();

        verify(cotacaoService).coletar("USD-BRL", TipoAtivo.MOEDA);
        verify(cotacaoService).coletar("PETR4", TipoAtivo.ACAO);
        verifyNoMoreInteractions(cotacaoService);
    }

    @Test
    void deveContinuarOCicloQuandoUmaColetaFalha() {
        quandoExistem(List.of(
                CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO),
                CotacaoFixtures.ativo("VALE3", TipoAtivo.ACAO)), 2);
        doThrow(new ProviderIndisponivelException("fora do ar"))
                .when(cotacaoService).coletar("PETR4", TipoAtivo.ACAO);

        job(QUINTA_NO_PREGAO, Duration.ZERO, 20).coletar();

        verify(cotacaoService).coletar("USD-BRL", TipoAtivo.MOEDA);
        verify(cotacaoService).coletar("PETR4", TipoAtivo.ACAO);
        verify(cotacaoService).coletar("VALE3", TipoAtivo.ACAO);
    }

    @Test
    void deveContinuarOCicloMesmoComErroInesperadoNaColeta() {
        quandoExistem(List.of(CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO)), 1);
        doThrow(new IllegalStateException("bug inesperado"))
                .when(cotacaoService).coletar("USD-BRL", TipoAtivo.MOEDA);

        job(QUINTA_NO_PREGAO, Duration.ZERO, 20).coletar();

        verify(cotacaoService).coletar("PETR4", TipoAtivo.ACAO);
    }

    @Test
    void naoDeveColetarNoFimDeSemana() {
        job(SABADO_NO_PREGAO, Duration.ZERO, 20).coletar();

        verifyNoInteractions(cotacaoService, ativoRepository);
    }

    @Test
    void naoDeveColetarForaDoHorarioDePregao() {
        job(QUINTA_ANTES_DA_ABERTURA, Duration.ZERO, 20).coletar();

        verifyNoInteractions(cotacaoService, ativoRepository);
    }

    @Test
    void deveInterromperOCicloQuandoAThreadEInterrompida() {
        quandoExistem(List.of(CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO)), 1);
        Thread.currentThread().interrupt();

        job(QUINTA_NO_PREGAO, Duration.ofSeconds(30), 20).coletar();

        verify(cotacaoService).coletar("USD-BRL", TipoAtivo.MOEDA);
        verify(cotacaoService, never()).coletar("PETR4", TipoAtivo.ACAO);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    private void quandoExistem(List<Ativo> ativos, long total) {
        Page<Ativo> pagina = new PageImpl<>(ativos, PageRequest.of(0, Math.max(ativos.size(), 1)), total);
        when(ativoRepository.findByTipoIn(any(), any())).thenReturn(pagina);
    }

    private ColetaAgendada job(Instant agora, Duration intervalo, int maximoPorCiclo) {
        ColetaProperties propriedades = new ColetaProperties("10:00", "18:30", intervalo, maximoPorCiclo, List.of());
        return new ColetaAgendada(
                CALENDARIO, cotacaoService, ativoRepository, propriedades, Clock.fixed(agora, ZoneOffset.UTC));
    }
}
