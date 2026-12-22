package com.matheus.fintrack.carteira.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.USUARIO_ID;
import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.posicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.OngoingStubbing;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.TransacaoRequest;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.mapper.CarteiraMapperImpl;
import com.matheus.fintrack.carteira.model.RegistroDeTransacao;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.service.ResolvedorDeAtivo;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TickerInvalidoException;
import com.matheus.fintrack.shared.excecao.VendaAcimaDaPosicaoException;

@ExtendWith(MockitoExtension.class)
class TransacaoServiceTest {

    private static final Instant MEIO_DIA_EM_SAO_PAULO = Instant.parse("2026-11-23T13:00:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 23);

    @Mock
    private ResolvedorDeAtivo resolvedorDeAtivo;

    @Mock
    private PosicaoService posicaoService;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private TransacaoService service;

    @BeforeEach
    void configurar() {
        service = servicoComRelogio(MEIO_DIA_EM_SAO_PAULO);
    }

    @Test
    void deveRegistrarATransacaoEDevolverAPosicaoAtualizada() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        when(posicaoService.registrar(
                eq(USUARIO_ID), eq(petr4), eq(TipoTransacao.COMPRA), eq(100L),
                eq(new BigDecimal("38.5200")), eq(new BigDecimal("4.9000")), eq(LocalDate.of(2026, 11, 20))))
                .thenReturn(registro(10L, 100, "38.5200"));

        TransacaoResponse resposta = service.registrar(USUARIO_ID, request("PETR4", "2026-11-20"));

        assertThat(resposta.id()).isEqualTo(10L);
        assertThat(resposta.ticker()).isEqualTo("PETR4");
        assertThat(resposta.tipo()).isEqualTo(TipoTransacao.COMPRA);
        assertThat(resposta.quantidade()).isEqualTo(100);
        assertThat(resposta.posicaoAposTransacao().quantidade()).isEqualTo(100);
        assertThat(resposta.posicaoAposTransacao().precoMedio()).isEqualTo(new BigDecimal("38.5200"));
    }

    @Test
    void deveTratarTaxasAusentesComoZero() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        when(posicaoService.registrar(
                eq(USUARIO_ID), eq(petr4), eq(TipoTransacao.COMPRA), eq(100L),
                eq(new BigDecimal("38.5200")), eq(new BigDecimal("0.0000")), eq(LocalDate.of(2026, 11, 20))))
                .thenReturn(registro(10L, 100, "38.5200"));
        TransacaoRequest semTaxas = new TransacaoRequest(
                "PETR4", TipoTransacao.COMPRA, 100L, new BigDecimal("38.52"), null, LocalDate.of(2026, 11, 20));

        assertThat(service.registrar(USUARIO_ID, semTaxas).id()).isEqualTo(10L);
    }

    @Test
    void deveNormalizarOTickerInformado() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar().thenReturn(registro(10L, 100, "38.5200"));

        service.registrar(USUARIO_ID, request("  petr4 ", "2026-11-20"));

        verify(resolvedorDeAtivo).resolver(new SimboloCotacao("PETR4", TipoAtivo.ACAO));
    }

    @Test
    void deveRecusarMoeda() {
        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("USD-BRL", "2026-11-20")))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("ações e FIIs");

        verifyNoInteractions(resolvedorDeAtivo, posicaoService);
    }

    @Test
    void deveRecusarTickerInvalido() {
        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("XYZ", "2026-11-20")))
                .isInstanceOf(TickerInvalidoException.class);

        verifyNoInteractions(resolvedorDeAtivo, posicaoService);
    }

    @Test
    void deveRecusarDataFutura() {
        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("PETR4", HOJE.plusDays(1).toString())))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("futura");

        verifyNoInteractions(resolvedorDeAtivo, posicaoService);
    }

    @Test
    void deveAceitarTransacaoComDataDeHoje() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar().thenReturn(registro(10L, 100, "38.5200"));

        assertThat(service.registrar(USUARIO_ID, request("PETR4", HOJE.toString()))).isNotNull();
    }

    @Test
    void deveConsiderarODiaDeSaoPauloEmVezDoDiaUtc() {
        TransacaoService aposMeiaNoiteEmUtc = servicoComRelogio(Instant.parse("2026-11-24T01:00:00Z"));
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar().thenReturn(registro(10L, 100, "38.5200"));

        assertThat(aposMeiaNoiteEmUtc.registrar(USUARIO_ID, request("PETR4", "2026-11-23"))).isNotNull();
        assertThatThrownBy(() -> aposMeiaNoiteEmUtc.registrar(USUARIO_ID, request("PETR4", "2026-11-24")))
                .isInstanceOf(ParametroInvalidoException.class);
    }

    @Test
    void deveTentarDeNovoUmaVezQuandoHaConflitoNaCriacaoDaPosicao() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar()
                .thenThrow(new DataIntegrityViolationException("uk_posicao_usuario_ativo"))
                .thenReturn(registro(10L, 100, "38.5200"));

        TransacaoResponse resposta = service.registrar(USUARIO_ID, request("PETR4", "2026-11-20"));

        assertThat(resposta.id()).isEqualTo(10L);
        verify(posicaoService, times(2)).registrar(any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void devePropagarOConflitoSeAPrimeiraRepeticaoTambemFalhar() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar().thenThrow(new DataIntegrityViolationException("conflito"));

        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("PETR4", "2026-11-20")))
                .isInstanceOf(DataIntegrityViolationException.class);

        verify(posicaoService, times(2)).registrar(any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void naoDeveRepetirQuandoAVendaExcedeAPosicao() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenReturn(petr4);
        quandoRegistrar().thenThrow(
                new VendaAcimaDaPosicaoException("PETR4", LocalDate.of(2026, 11, 20), 10, 100));

        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("PETR4", "2026-11-20")))
                .isInstanceOf(VendaAcimaDaPosicaoException.class);

        verify(posicaoService, times(1)).registrar(any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void naoDeveGravarNadaQuandoOAtivoNaoExisteNoProvedor() {
        when(resolvedorDeAtivo.resolver(SimboloCotacao.de("PETR4"))).thenThrow(new AtivoNaoEncontradoException("PETR4"));

        assertThatThrownBy(() -> service.registrar(USUARIO_ID, request("PETR4", "2026-11-20")))
                .isInstanceOf(AtivoNaoEncontradoException.class);

        verifyNoInteractions(posicaoService);
    }

    private TransacaoService servicoComRelogio(Instant instante) {
        return new TransacaoService(
                resolvedorDeAtivo,
                posicaoService,
                new CarteiraMapperImpl(),
                Clock.fixed(instante, ZoneOffset.UTC));
    }

    private OngoingStubbing<RegistroDeTransacao> quandoRegistrar() {
        return when(posicaoService.registrar(any(), any(), any(), anyLong(), any(), any(), any()));
    }

    private TransacaoRequest request(String ticker, String data) {
        return new TransacaoRequest(
                ticker, TipoTransacao.COMPRA, 100L, new BigDecimal("38.52"), new BigDecimal("4.90"), LocalDate.parse(data));
    }

    private RegistroDeTransacao registro(Long id, long quantidade, String precoMedio) {
        Transacao transacao = compra(petr4, quantidade, "38.52", "2026-11-20");
        ReflectionTestUtils.setField(transacao, "id", id);
        return new RegistroDeTransacao(transacao, posicao(petr4, quantidade, precoMedio, "0.0000"));
    }

    @Test
    void deveCorrigirSemConsultarOProvedor() {
        when(posicaoService.corrigir(
                eq(USUARIO_ID), eq(10L), eq("PETR4"), eq(TipoTransacao.COMPRA), eq(100L),
                eq(new BigDecimal("38.5200")), eq(new BigDecimal("4.9000")), eq(LocalDate.of(2026, 11, 20))))
                .thenReturn(registro(10L, 100, "38.5200"));

        assertThat(service.corrigir(USUARIO_ID, 10L, request(" petr4 ", "2026-11-20")).id()).isEqualTo(10L);

        verifyNoInteractions(resolvedorDeAtivo);
    }

    @Test
    void naoDeveCorrigirParaDataFutura() {
        assertThatThrownBy(() -> service.corrigir(USUARIO_ID, 10L, request("PETR4", HOJE.plusDays(1).toString())))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(posicaoService);
    }
}
