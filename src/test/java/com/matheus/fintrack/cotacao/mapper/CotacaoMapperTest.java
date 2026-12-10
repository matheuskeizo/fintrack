package com.matheus.fintrack.cotacao.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.model.Cotacao;
import com.matheus.fintrack.cotacao.provider.CotacaoExterna;

class CotacaoMapperTest {

    private final CotacaoMapper mapper = new CotacaoMapperImpl();

    @Test
    void deveMapearCotacaoEAtivoParaResponse() {
        Ativo ativo = new Ativo("PETR4", "Petrobras", TipoAtivo.ACAO);
        Instant cotadoEm = Instant.parse("2026-11-19T17:55:00Z");
        Instant coletadoEm = Instant.parse("2026-11-19T18:00:00Z");
        CotacaoExterna externa = new CotacaoExterna(
                "Petrobras", new BigDecimal("38.52"), new BigDecimal("1.2345"), 25_000_000L, cotadoEm, "brapi");

        CotacaoResponse response = mapper.paraResponse(new Cotacao(ativo, externa, coletadoEm));

        assertThat(response.ticker()).isEqualTo("PETR4");
        assertThat(response.nome()).isEqualTo("Petrobras");
        assertThat(response.tipo()).isEqualTo(TipoAtivo.ACAO);
        assertThat(response.preco()).isEqualTo(new BigDecimal("38.5200"));
        assertThat(response.variacaoPercentual()).isEqualTo(new BigDecimal("1.2345"));
        assertThat(response.volume()).isEqualTo(25_000_000L);
        assertThat(response.cotadoEm()).isEqualTo(cotadoEm);
        assertThat(response.coletadoEm()).isEqualTo(coletadoEm);
        assertThat(response.fonte()).isEqualTo("brapi");
        assertThat(response.desatualizada()).isFalse();
    }
}
