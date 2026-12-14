package com.matheus.fintrack.alerta.mapper;

import static com.matheus.fintrack.alerta.AlertaFixtures.AGORA;
import static com.matheus.fintrack.alerta.AlertaFixtures.alerta;
import static com.matheus.fintrack.cotacao.CotacaoFixtures.ativo;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.ativo.model.TipoAtivo;

class AlertaMapperTest {

    private final AlertaMapper mapper = new AlertaMapperImpl();

    @Test
    void deveMapearUmAlertaAindaAtivo() {
        Alerta alerta = alerta(4, ativo("PETR4", TipoAtivo.ACAO), CondicaoAlerta.ACIMA, "40.00");

        AlertaResponse resposta = mapper.paraResponse(alerta);

        assertThat(resposta).isEqualTo(new AlertaResponse(
                4L, "PETR4", CondicaoAlerta.ACIMA, new BigDecimal("40.0000"), true,
                AGORA.minusSeconds(3600), null, null));
    }

    @Test
    void deveMapearUmAlertaJaDisparado() {
        Alerta alerta = alerta(4, ativo("PETR4", TipoAtivo.ACAO), CondicaoAlerta.ABAIXO, "40.00");
        ReflectionTestUtils.setField(alerta, "ativa", false);
        ReflectionTestUtils.setField(alerta, "disparadoEm", AGORA);
        ReflectionTestUtils.setField(alerta, "precoNoDisparo", new BigDecimal("39.5000"));

        AlertaResponse resposta = mapper.paraResponse(alerta);

        assertThat(resposta.ativa()).isFalse();
        assertThat(resposta.disparadoEm()).isEqualTo(AGORA);
        assertThat(resposta.precoNoDisparo()).isEqualTo(new BigDecimal("39.5000"));
    }
}
