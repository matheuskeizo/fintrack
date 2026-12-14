package com.matheus.fintrack.alerta;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.model.CondicaoAlerta;
import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.usuario.model.Usuario;

public final class AlertaFixtures {

    public static final Long USUARIO_ID = 7L;
    public static final Instant AGORA = Instant.parse("2026-11-24T17:00:00Z");

    private AlertaFixtures() {
    }

    public static Alerta alerta(long id, Ativo ativo, CondicaoAlerta condicao, String valorAlvo) {
        Alerta alerta = new Alerta(
                USUARIO_ID, ativo, condicao, EscalaMonetaria.preco(new BigDecimal(valorAlvo)), AGORA.minusSeconds(3600));
        ReflectionTestUtils.setField(alerta, "id", id);
        return alerta;
    }

    public static Usuario usuario() {
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", "hash", AGORA.minusSeconds(86_400));
        ReflectionTestUtils.setField(usuario, "id", USUARIO_ID);
        return usuario;
    }
}
