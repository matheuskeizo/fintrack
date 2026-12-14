package com.matheus.fintrack.alerta.service;

import static com.matheus.fintrack.alerta.AlertaFixtures.AGORA;
import static com.matheus.fintrack.alerta.AlertaFixtures.USUARIO_ID;
import static com.matheus.fintrack.alerta.AlertaFixtures.alerta;
import static com.matheus.fintrack.alerta.AlertaFixtures.usuario;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.ativo;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.cotacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.MailSendException;

import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.alerta.repository.AlertaRepository;
import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.repository.CotacaoRepository;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class AvaliadorDeAlertasTest {

    private static final Pageable PRIMEIRO_LOTE = PageRequest.ofSize(AvaliadorDeAlertas.TAMANHO_DO_LOTE);

    @Mock
    private AlertaRepository alertaRepository;

    @Mock
    private CotacaoRepository cotacaoRepository;

    @Mock
    private UsuarioService usuarioService;

    @Mock
    private EmailDeAlerta email;

    private final Ativo petr4 = ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo vale3 = ativo("VALE3", TipoAtivo.ACAO);
    private final Usuario usuario = usuario();
    private AvaliadorDeAlertas avaliador;

    @BeforeEach
    void configurar() {
        AlertaProperties propriedades = new AlertaProperties(20, Duration.ofDays(5), "alertas@fintrack.local");
        avaliador = new AvaliadorDeAlertas(
                alertaRepository,
                cotacaoRepository,
                usuarioService,
                email,
                propriedades,
                Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void naoDeveFazerNadaSemAlertasAtivos() {
        when(alertaRepository.findByAtivaTrueAndIdGreaterThanOrderByIdAsc(eq(0L), eq(PRIMEIRO_LOTE)))
                .thenReturn(List.of());

        assertThat(avaliador.avaliar()).isZero();

        verifyNoInteractions(cotacaoRepository, usuarioService, email);
    }

    @Test
    void deveDispararAlertaAcimaERegistrarOPrecoAntesDeEnviarOEmail() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        Cotacao ultima = cotacao(petr4, "40.12", AGORA.minusSeconds(120), "brapi");
        alertasAtivos(alerta);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(ultima));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(1L, AGORA, ultima.getPreco())).thenReturn(1);

        assertThat(avaliador.avaliar()).isEqualTo(1);

        InOrder ordem = inOrder(alertaRepository, email);
        ordem.verify(alertaRepository).registrarDisparo(1L, AGORA, ultima.getPreco());
        ordem.verify(email).enviar(usuario, alerta, ultima);
    }

    @Test
    void deveDispararAlertaAbaixo() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ABAIXO, "40.00");
        Cotacao ultima = cotacao(petr4, "39.50", AGORA.minusSeconds(120), "brapi");
        alertasAtivos(alerta);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(ultima));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(1L, AGORA, ultima.getPreco())).thenReturn(1);

        assertThat(avaliador.avaliar()).isEqualTo(1);

        verify(email).enviar(usuario, alerta, ultima);
    }

    @Test
    void naoDeveDispararQuandoACondicaoNaoEVerdadeira() {
        alertasAtivos(alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(cotacao(petr4, "39.99", AGORA.minusSeconds(120), "brapi")));

        assertThat(avaliador.avaliar()).isZero();

        verify(alertaRepository, never()).registrarDisparo(any(), any(), any());
        verifyNoInteractions(usuarioService, email);
    }

    @Test
    void naoDeveAvaliarAtivoSemNenhumaCotacaoSalva() {
        alertasAtivos(alerta(1, petr4, CondicaoAlerta.ACIMA, "1.00"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.empty());

        assertThat(avaliador.avaliar()).isZero();

        verifyNoInteractions(usuarioService, email);
    }

    @Test
    void naoDeveAvaliarComCotacaoMaisAntigaQueOLimite() {
        alertasAtivos(alerta(1, petr4, CondicaoAlerta.ACIMA, "1.00"));
        Instant seisDiasAtras = AGORA.minus(Duration.ofDays(6));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(cotacao(petr4, "40.00", seisDiasAtras, "brapi")));

        assertThat(avaliador.avaliar()).isZero();

        verifyNoInteractions(usuarioService, email);
    }

    @Test
    void deveAvaliarComCotacaoExatamenteNoLimiteDeIdade() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "1.00");
        Cotacao noLimite = cotacao(petr4, "40.00", AGORA.minus(Duration.ofDays(5)), "brapi");
        alertasAtivos(alerta);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(noLimite));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(1L, AGORA, noLimite.getPreco())).thenReturn(1);

        assertThat(avaliador.avaliar()).isEqualTo(1);
    }

    @Test
    void deveConsultarACotacaoUmaSoVezPorAtivoNaRodada() {
        Alerta primeiro = alerta(1, petr4, CondicaoAlerta.ACIMA, "50.00");
        Alerta segundo = alerta(2, petr4, CondicaoAlerta.ABAIXO, "30.00");
        alertasAtivos(primeiro, segundo);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(cotacao(petr4, "40.00", AGORA.minusSeconds(60), "brapi")));

        assertThat(avaliador.avaliar()).isZero();

        verify(cotacaoRepository, times(1)).findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4");
    }

    @Test
    void naoDeveEnviarEmailQuandoOutraRodadaJaReivindicouODisparo() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        Cotacao ultima = cotacao(petr4, "41.00", AGORA.minusSeconds(60), "brapi");
        alertasAtivos(alerta);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(ultima));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(1L, AGORA, ultima.getPreco())).thenReturn(0);

        assertThat(avaliador.avaliar()).isZero();

        verifyNoInteractions(email);
    }

    @Test
    void deveReativarOAlertaQuandoOEnvioDoEmailFalha() {
        Alerta alerta = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        Cotacao ultima = cotacao(petr4, "41.00", AGORA.minusSeconds(60), "brapi");
        alertasAtivos(alerta);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(ultima));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(1L, AGORA, ultima.getPreco())).thenReturn(1);
        doThrow(new MailSendException("smtp fora do ar")).when(email).enviar(usuario, alerta, ultima);

        assertThat(avaliador.avaliar()).isZero();

        verify(alertaRepository).reativar(1L);
    }

    @Test
    void naoDeveReivindicarODisparoQuandoOUsuarioNaoExiste() {
        alertasAtivos(alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenReturn(Optional.of(cotacao(petr4, "41.00", AGORA.minusSeconds(60), "brapi")));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.empty());

        assertThat(avaliador.avaliar()).isZero();

        verify(alertaRepository, never()).registrarDisparo(any(), any(), any());
        verifyNoInteractions(email);
    }

    @Test
    void umaFalhaEmUmAlertaNaoImpedeAAvaliacaoDosDemais() {
        Alerta quebrado = alerta(1, petr4, CondicaoAlerta.ACIMA, "40.00");
        Alerta saudavel = alerta(2, vale3, CondicaoAlerta.ACIMA, "60.00");
        Cotacao cotacaoVale = cotacao(vale3, "61.00", AGORA.minusSeconds(60), "brapi");
        alertasAtivos(quebrado, saudavel);
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4"))
                .thenThrow(new IllegalStateException("falha inesperada"));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("VALE3"))
                .thenReturn(Optional.of(cotacaoVale));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(2L, AGORA, cotacaoVale.getPreco())).thenReturn(1);

        assertThat(avaliador.avaliar()).isEqualTo(1);

        verify(email).enviar(usuario, saudavel, cotacaoVale);
    }

    @Test
    void deveContinuarDoUltimoIdQuandoOLoteVeioCheio() {
        List<Alerta> primeiroLote = new ArrayList<>();
        for (long id = 1; id <= AvaliadorDeAlertas.TAMANHO_DO_LOTE; id++) {
            primeiroLote.add(alerta(id, petr4, CondicaoAlerta.ACIMA, "50.00"));
        }
        Alerta ultimo = alerta(AvaliadorDeAlertas.TAMANHO_DO_LOTE + 1L, petr4, CondicaoAlerta.ACIMA, "50.00");
        Cotacao ultima = cotacao(petr4, "50.00", AGORA.minusSeconds(60), "brapi");
        when(alertaRepository.findByAtivaTrueAndIdGreaterThanOrderByIdAsc(eq(0L), eq(PRIMEIRO_LOTE)))
                .thenReturn(primeiroLote);
        when(alertaRepository.findByAtivaTrueAndIdGreaterThanOrderByIdAsc(
                eq((long) AvaliadorDeAlertas.TAMANHO_DO_LOTE), eq(PRIMEIRO_LOTE)))
                .thenReturn(List.of(ultimo));
        when(cotacaoRepository.findFirstByAtivoTickerOrderByCotadoEmDesc("PETR4")).thenReturn(Optional.of(ultima));
        when(usuarioService.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        when(alertaRepository.registrarDisparo(any(), eq(AGORA), eq(ultima.getPreco()))).thenReturn(1);

        assertThat(avaliador.avaliar()).isEqualTo(AvaliadorDeAlertas.TAMANHO_DO_LOTE + 1);

        verify(alertaRepository, times(2)).findByAtivaTrueAndIdGreaterThanOrderByIdAsc(any(), any());
    }

    private void alertasAtivos(Alerta... alertas) {
        when(alertaRepository.findByAtivaTrueAndIdGreaterThanOrderByIdAsc(eq(0L), eq(PRIMEIRO_LOTE)))
                .thenReturn(List.of(alertas));
    }
}
