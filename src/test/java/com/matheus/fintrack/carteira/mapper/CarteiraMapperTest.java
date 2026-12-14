package com.matheus.fintrack.carteira.mapper;

import static com.matheus.fintrack.carteira.CarteiraFixtures.compra;
import static com.matheus.fintrack.carteira.CarteiraFixtures.posicao;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.carteira.dto.PosicaoAtualResponse;
import com.matheus.fintrack.carteira.dto.TransacaoResponse;
import com.matheus.fintrack.carteira.model.PosicaoCarteira;
import com.matheus.fintrack.carteira.model.TipoTransacao;
import com.matheus.fintrack.carteira.model.Transacao;
import com.matheus.fintrack.cotacao.CotacaoFixtures;

class CarteiraMapperTest {

    private final CarteiraMapper mapper = new CarteiraMapperImpl();
    private final Ativo petr4 = CotacaoFixtures.ativo("PETR4", TipoAtivo.ACAO);

    @Test
    void deveMapearATransacaoEAPosicaoParaAResposta() {
        Transacao transacao = compra(petr4, 100, "38.52", "4.90", "2026-03-01");
        ReflectionTestUtils.setField(transacao, "id", 10L);
        PosicaoCarteira posicao = posicao(petr4, 100, "38.5200", "0.0000");

        TransacaoResponse resposta = mapper.paraResponse(transacao, posicao);

        assertThat(resposta.id()).isEqualTo(10L);
        assertThat(resposta.ticker()).isEqualTo("PETR4");
        assertThat(resposta.tipo()).isEqualTo(TipoTransacao.COMPRA);
        assertThat(resposta.quantidade()).isEqualTo(100);
        assertThat(resposta.preco()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(resposta.taxas()).isEqualTo(new BigDecimal("4.9000"));
        assertThat(resposta.data()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(resposta.posicaoAposTransacao())
                .isEqualTo(new PosicaoAtualResponse(100, new BigDecimal("38.5200"), new BigDecimal("0.0000")));
    }

    @Test
    void deveMapearAPosicaoAtual() {
        PosicaoAtualResponse resposta = mapper.paraPosicaoAtual(posicao(petr4, 60, "11.0000", "80.0000"));

        assertThat(resposta.quantidade()).isEqualTo(60);
        assertThat(resposta.precoMedio()).isEqualTo(new BigDecimal("11.0000"));
        assertThat(resposta.lucroRealizado()).isEqualTo(new BigDecimal("80.0000"));
    }
}
