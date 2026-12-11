package com.matheus.fintrack.usuario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.matheus.fintrack.shared.excecao.EmailJaCadastradoException;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-23T13:00:00Z");

    @Mock
    private UsuarioRepository repository;

    private UsuarioService service;

    @BeforeEach
    void configurar() {
        service = new UsuarioService(repository, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveNormalizarEmailENomeAntesDeSalvar() {
        when(repository.existsByEmail("matheus@email.com")).thenReturn(false);
        when(repository.saveAndFlush(any(Usuario.class))).thenAnswer(chamada -> chamada.getArgument(0));

        service.cadastrar("  Matheus Keizo ", "  Matheus@Email.COM ", "hash-bcrypt");

        ArgumentCaptor<Usuario> salvo = ArgumentCaptor.forClass(Usuario.class);
        verify(repository).saveAndFlush(salvo.capture());
        assertThat(salvo.getValue().getNome()).isEqualTo("Matheus Keizo");
        assertThat(salvo.getValue().getEmail()).isEqualTo("matheus@email.com");
        assertThat(salvo.getValue().getSenhaHash()).isEqualTo("hash-bcrypt");
        assertThat(salvo.getValue().getCriadoEm()).isEqualTo(AGORA);
    }

    @Test
    void deveRecusarEmailJaCadastrado() {
        when(repository.existsByEmail("matheus@email.com")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar("Matheus", "MATHEUS@email.com", "hash"))
                .isInstanceOf(EmailJaCadastradoException.class);

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void deveTratarCorridaDeCadastroComoEmailJaCadastrado() {
        when(repository.existsByEmail("matheus@email.com")).thenReturn(false);
        when(repository.saveAndFlush(any(Usuario.class)))
                .thenThrow(new DataIntegrityViolationException("uk_usuario_email"));

        assertThatThrownBy(() -> service.cadastrar("Matheus", "matheus@email.com", "hash"))
                .isInstanceOf(EmailJaCadastradoException.class);
    }

    @Test
    void deveBuscarPorId() {
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", "hash", AGORA);
        when(repository.findById(7L)).thenReturn(Optional.of(usuario));

        assertThat(service.buscarPorId(7L)).contains(usuario);
    }

    @Test
    void deveDevolverVazioQuandoOIdNaoExiste() {
        when(repository.findById(8L)).thenReturn(Optional.empty());

        assertThat(service.buscarPorId(8L)).isEmpty();
    }

    @Test
    void deveBuscarPorEmailNormalizado() {
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", "hash", AGORA);
        when(repository.findByEmail("matheus@email.com")).thenReturn(Optional.of(usuario));

        assertThat(service.buscarPorEmail(" Matheus@Email.com ")).contains(usuario);
    }
}
