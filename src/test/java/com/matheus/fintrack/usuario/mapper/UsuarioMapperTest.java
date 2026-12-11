package com.matheus.fintrack.usuario.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.usuario.dto.UsuarioResponse;
import com.matheus.fintrack.usuario.model.Usuario;

class UsuarioMapperTest {

    private final UsuarioMapper mapper = new UsuarioMapperImpl();

    @Test
    void deveMapearOUsuarioSemExporOHashDaSenha() {
        Instant criadoEm = Instant.parse("2026-11-23T13:00:00Z");
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", "$2a$10$hash-secreto", criadoEm);
        ReflectionTestUtils.setField(usuario, "id", 1L);

        UsuarioResponse resposta = mapper.paraResponse(usuario);

        assertThat(resposta).isEqualTo(new UsuarioResponse(1L, "Matheus", "matheus@email.com", criadoEm));
        assertThat(resposta.toString()).doesNotContain("hash-secreto");
    }
}
