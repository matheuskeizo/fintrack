package com.matheus.fintrack.carteira.service;

import static com.matheus.fintrack.carteira.CarteiraFixtures.USUARIO_ID;
import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.venda;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.ImpostoAnualResponse;
import com.matheus.fintrack.carteira.dto.ImpostoMensalResponse;
import com.matheus.fintrack.carteira.repository.TransacaoRepository;
import com.matheus.fintrack.cotacao.CotacaoFixtures;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

@ExtendWith(MockitoExtension.class)
class ImpostoServiceTest {

    private static final Instant MEIO_DIA_EM_SAO_PAULO = Instant.parse("2026-11-23T13:00:00Z");

    @Mock
    private TransacaoRepository repositorio;

    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);
    private final Ativo hglg11 = CotacaoFixtures.ativo("HGLG11", TipoAtivo.FII);
    private ImpostoService service;

    @BeforeEach
    void configurar() {
        service = new ImpostoService(repositorio, Clock.fixed(MEIO_DIA_EM_SAO_PAULO, ZoneOffset.UTC));
    }

    @Test
    void deveUsarOAnoAtualQuandoOAnoNaoEInformado() {
        quandoHaTransacoes();

        ImpostoAnualResponse resposta = service.apurar(USUARIO_ID, null);

        assertThat(resposta.ano()).isEqualTo(2026);
        assertThat(resposta.meses()).extracting(ImpostoMensalResponse::mes).containsExactly("2026-03", "2026-02");
    }

    @Test
    void deveSomarOImpostoDosMesesDoAno() {
        quandoHaTransacoes();

        ImpostoAnualResponse resposta = service.apurar(USUARIO_ID, 2026);

        assertThat(resposta.impostoTotalNoAno()).isEqualTo(new BigDecimal("20.0000"));
        ImpostoMensalResponse marco = resposta.meses().get(0);
        assertThat(marco.fiis().lucro()).isEqualTo(new BigDecimal("100.0000"));
        assertThat(marco.fiis().imposto()).isEqualTo(new BigDecimal("20.0000"));
        assertThat(marco.impostoTotal()).isEqualTo(new BigDecimal("20.0000"));
        ImpostoMensalResponse fevereiro = resposta.meses().get(1);
        assertThat(fevereiro.acoes().isento()).isTrue();
        assertThat(fevereiro.acoes().totalVendas()).isEqualTo(new BigDecimal("15000.0000"));
    }

    @Test
    void deveMostrarSomenteOsMesesDoAnoPedido() {
        quandoHaTransacoes();

        ImpostoAnualResponse resposta = service.apurar(USUARIO_ID, 2025);

        assertThat(resposta.meses()).extracting(ImpostoMensalResponse::mes).containsExactly("2025-12");
        assertThat(resposta.impostoTotalNoAno()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveDevolverListaVaziaQuandoNaoHouveVendasNoAno() {
        quandoHaTransacoes();

        ImpostoAnualResponse resposta = service.apurar(USUARIO_ID, 2024);

        assertThat(resposta.meses()).isEmpty();
        assertThat(resposta.impostoTotalNoAno()).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void deveAvisarQueEEstimativaEducativa() {
        quandoHaTransacoes();

        assertThat(service.apurar(USUARIO_ID, 2026).aviso())
                .contains("Estimativa educativa")
                .contains("day trade")
                .contains("contador");
    }

    @Test
    void deveRecusarAnoNoFuturoOuMuitoAntigo() {
        assertThatThrownBy(() -> service.apurar(USUARIO_ID, 2027))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("2000")
                .hasMessageContaining("2026");
        assertThatThrownBy(() -> service.apurar(USUARIO_ID, 1999))
                .isInstanceOf(ParametroInvalidoException.class);
    }

    private void quandoHaTransacoes() {
        when(repositorio.findByUsuarioIdOrderByIdAsc(USUARIO_ID)).thenReturn(List.of(
                compra(petr4, 1000, "20.00", "2025-12-01"),
                venda(petr4, 500, "25.00", "2025-12-20"),
                venda(petr4, 500, "30.00", "2026-02-10"),
                compra(hglg11, 10, "100.00", "2026-03-01"),
                venda(hglg11, 10, "110.00", "2026-03-15")));
    }
}
