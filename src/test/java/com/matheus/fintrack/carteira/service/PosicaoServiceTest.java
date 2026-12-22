package com.matheus.fintrack.carteira.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.USUARIO_ID;
import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.posicao;
import static com.matheus.fintrack.carteira.CarteiraFixtures.venda;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.model.RegistroDeTransacao;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.carteira.repository.PosicaoCarteiraRepository;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.shared.excecao.VendaAcimaDaPosicaoException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.shared.excecao.TransacaoNaoEncontradaException;

@ExtendWith(MockitoExtension.class)
class PosicaoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-23T13:00:00Z");

    @Mock
    private TransacaoRepository transacaoRepository;

    @Mock
    private PosicaoCarteiraRepository posicaoRepository;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private PosicaoService service;

    @BeforeEach
    void configurar() {
        service = new PosicaoService(transacaoRepository, posicaoRepository, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveCriarAPosicaoNaPrimeiraCompra() {
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId())).thenReturn(Optional.empty());
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(compra(petr4, 100, "38.52", "2026-03-01")));

        RegistroDeTransacao registro = service.registrar(
                USUARIO_ID, petr4, TipoTransacao.COMPRA, 100, new BigDecimal("38.5200"), BigDecimal.ZERO, LocalDate.of(2026, 3, 1));

        assertThat(registro.posicao().getQuantidade()).isEqualTo(100);
        assertThat(registro.posicao().getPrecoMedio()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(registro.posicao().getLucroRealizado()).isEqualTo(new BigDecimal("0.0000"));
        verify(posicaoRepository).save(registro.posicao());
    }

    @Test
    void deveGravarATransacaoComUsuarioDataEMomentoDoRegistro() {
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId())).thenReturn(Optional.empty());
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(compra(petr4, 10, "20.00", "2026-03-01")));

        service.registrar(
                USUARIO_ID, petr4, TipoTransacao.COMPRA, 10, new BigDecimal("20.0000"), new BigDecimal("0.0000"),
                LocalDate.of(2026, 3, 1));

        ArgumentCaptor<Transacao> gravada = ArgumentCaptor.forClass(Transacao.class);
        verify(transacaoRepository).save(gravada.capture());
        assertThat(gravada.getValue().getUsuarioId()).isEqualTo(USUARIO_ID);
        assertThat(gravada.getValue().getAtivo()).isSameAs(petr4);
        assertThat(gravada.getValue().getTipo()).isEqualTo(TipoTransacao.COMPRA);
        assertThat(gravada.getValue().getQuantidade()).isEqualTo(10);
        assertThat(gravada.getValue().getPreco()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(gravada.getValue().getTaxas()).isEqualTo(new BigDecimal("0.0000"));
        assertThat(gravada.getValue().getData()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(gravada.getValue().getCriadaEm()).isEqualTo(AGORA);
    }

    @Test
    void deveGravarAsTaxasEIncluirNoPrecoMedio() {
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId())).thenReturn(Optional.empty());
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(compra(petr4, 100, "10.00", "10.00", "2026-03-01")));

        RegistroDeTransacao registro = service.registrar(
                USUARIO_ID, petr4, TipoTransacao.COMPRA, 100, new BigDecimal("10.0000"), new BigDecimal("10.0000"),
                LocalDate.of(2026, 3, 1));

        ArgumentCaptor<Transacao> gravada = ArgumentCaptor.forClass(Transacao.class);
        verify(transacaoRepository).save(gravada.capture());
        assertThat(gravada.getValue().getTaxas()).isEqualTo(new BigDecimal("10.0000"));
        assertThat(registro.posicao().getPrecoMedio()).isEqualTo(new BigDecimal("10.1000"));
    }

    @Test
    void deveReaproveitarAPosicaoExistenteERecalcularPeloHistorico() {
        PosicaoCarteira existente = posicao(petr4, 100, "10.0000", "0.0000");
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId())).thenReturn(Optional.of(existente));
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(
                        compra(petr4, 100, "10.00", "2026-03-01"),
                        compra(petr4, 100, "12.00", "2026-03-02")));

        RegistroDeTransacao registro = service.registrar(
                USUARIO_ID, petr4, TipoTransacao.COMPRA, 100, new BigDecimal("12.0000"), BigDecimal.ZERO, LocalDate.of(2026, 3, 2));

        assertThat(registro.posicao()).isSameAs(existente);
        assertThat(existente.getQuantidade()).isEqualTo(200);
        assertThat(existente.getPrecoMedio()).isEqualTo(new BigDecimal("11.0000"));
    }

    @Test
    void deveAcumularLucroRealizadoNaVenda() {
        PosicaoCarteira existente = posicao(petr4, 100, "10.0000", "0.0000");
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId())).thenReturn(Optional.of(existente));
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(
                        compra(petr4, 100, "10.00", "2026-03-01"),
                        venda(petr4, 40, "12.00", "2026-03-02")));

        RegistroDeTransacao registro = service.registrar(
                USUARIO_ID, petr4, TipoTransacao.VENDA, 40, new BigDecimal("12.0000"), BigDecimal.ZERO, LocalDate.of(2026, 3, 2));

        assertThat(registro.posicao().getQuantidade()).isEqualTo(60);
        assertThat(registro.posicao().getLucroRealizado()).isEqualTo(new BigDecimal("80.0000"));
    }

    @Test
    void naoDevePersistirAPosicaoQuandoAVendaExcedeOQueSeTinha() {
        when(posicaoRepository.buscarParaAtualizar(USUARIO_ID, petr4.getId()))
                .thenReturn(Optional.of(posicao(petr4, 100, "10.0000", "0.0000")));
        when(transacaoRepository.save(any(Transacao.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(
                        compra(petr4, 100, "10.00", "2026-03-01"),
                        venda(petr4, 150, "12.00", "2026-03-02")));

        assertThatThrownBy(() -> service.registrar(
                USUARIO_ID, petr4, TipoTransacao.VENDA, 150, new BigDecimal("12.0000"), BigDecimal.ZERO, LocalDate.of(2026, 3, 2)))
                .isInstanceOf(VendaAcimaDaPosicaoException.class);

        verify(posicaoRepository, never()).save(any());
    }

    @Test
    void deveCorrigirATransacaoERecalcularAPosicao() {
        Transacao errada = compra(petr4, 1000, "10.00", "2026-03-01");
        PosicaoCarteira existente = posicao(petr4, 1000, "10.0000", "0.0000");
        when(posicaoRepository.buscarDaTransacaoParaAtualizar(USUARIO_ID, 5L)).thenReturn(Optional.of(existente));
        when(transacaoRepository.findByIdAndUsuarioId(5L, USUARIO_ID)).thenReturn(Optional.of(errada));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId()))
                .thenReturn(List.of(errada));

        RegistroDeTransacao registro = service.corrigir(
                USUARIO_ID, 5L, "PETR4", TipoTransacao.COMPRA, 100, new BigDecimal("12.0000"), new BigDecimal("5.0000"),
                LocalDate.of(2026, 3, 2));

        assertThat(registro.transacao().getQuantidade()).isEqualTo(100);
        assertThat(registro.transacao().getData()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(existente.getQuantidade()).isEqualTo(100);
        assertThat(existente.getPrecoMedio()).isEqualTo(new BigDecimal("12.0500"));
    }

    @Test
    void naoDeveTrocarOAtivoDeUmaTransacao() {
        Transacao original = compra(petr4, 100, "10.00", "2026-03-01");
        when(posicaoRepository.buscarDaTransacaoParaAtualizar(USUARIO_ID, 5L))
                .thenReturn(Optional.of(posicao(petr4, 100, "10.0000", "0.0000")));
        when(transacaoRepository.findByIdAndUsuarioId(5L, USUARIO_ID)).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.corrigir(
                USUARIO_ID, 5L, "VALE3", TipoTransacao.COMPRA, 200, BigDecimal.TEN, BigDecimal.ZERO, LocalDate.of(2026, 3, 1)))
                .isInstanceOf(ParametroInvalidoException.class);

        assertThat(original.getQuantidade()).isEqualTo(100);
    }

    @Test
    void deveExcluirATransacaoEZerarAPosicaoQuandoEraAUnica() {
        Transacao unica = compra(petr4, 100, "10.00", "2026-03-01");
        PosicaoCarteira existente = posicao(petr4, 100, "10.0000", "0.0000");
        when(posicaoRepository.buscarDaTransacaoParaAtualizar(USUARIO_ID, 5L)).thenReturn(Optional.of(existente));
        when(transacaoRepository.findByIdAndUsuarioId(5L, USUARIO_ID)).thenReturn(Optional.of(unica));
        when(transacaoRepository.findByUsuarioIdAndAtivoIdOrderByIdAsc(USUARIO_ID, petr4.getId())).thenReturn(List.of());

        service.excluir(USUARIO_ID, 5L);

        verify(transacaoRepository).delete(unica);
        assertThat(existente.getQuantidade()).isZero();
        assertThat(existente.getPrecoMedio()).isEqualByComparingTo("0");
    }

    @Test
    void naoDeveExcluirTransacaoInexistenteOuDeOutroUsuario() {
        when(posicaoRepository.buscarDaTransacaoParaAtualizar(USUARIO_ID, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.excluir(USUARIO_ID, 5L)).isInstanceOf(TransacaoNaoEncontradaException.class);

        verify(transacaoRepository, never()).delete(any());
    }
}
