package com.matheus.fintrack.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class PainelPropertiesTest {

    private static final Duration TTL = Duration.ofHours(12);

    @Test
    void deveAceitarValoresValidosECopiarAListaDeAtivos() {
        List<String> ativos = new ArrayList<>(List.of("PETR4", "VALE3"));

        PainelProperties propriedades = new PainelProperties(ativos, 12, 30, TTL, 100);
        ativos.add("ITUB4");

        assertThat(propriedades.ativosIniciais()).containsExactly("PETR4", "VALE3");
    }

    @Test
    void deveTratarListaAusenteComoVazia() {
        assertThat(new PainelProperties(null, 12, 30, TTL, 100).ativosIniciais()).isEmpty();
    }

    @Test
    void deveRecusarLimitesInvalidos() {
        assertThatThrownBy(() -> new PainelProperties(List.of(), 0, 30, TTL, 100)).hasMessageContaining("max-ativos");
        assertThatThrownBy(() -> new PainelProperties(List.of(), 12, 0, TTL, 100)).hasMessageContaining("dias-da-serie");
        assertThatThrownBy(() -> new PainelProperties(List.of(), 12, 94, TTL, 100)).hasMessageContaining("dias-da-serie");
        assertThatThrownBy(() -> new PainelProperties(List.of(), 12, 30, Duration.ZERO, 100)).hasMessageContaining("ttl-serie");
        assertThatThrownBy(() -> new PainelProperties(List.of(), 12, 30, null, 100)).hasMessageContaining("ttl-serie");
        assertThatThrownBy(() -> new PainelProperties(List.of(), 12, 30, TTL, 0)).hasMessageContaining("max-conexoes");
    }
}
