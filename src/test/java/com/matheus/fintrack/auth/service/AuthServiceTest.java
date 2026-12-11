package com.matheus.fintrack.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.matheus.fintrack.auth.dto.LoginRequest;
import com.matheus.fintrack.auth.dto.RegistroRequest;
import com.matheus.fintrack.auth.dto.TokenResponse;
import com.matheus.fintrack.shared.excecao.CredenciaisInvalidasException;
import com.matheus.fintrack.shared.excecao.EmailJaCadastradoException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.usuario.dto.UsuarioResponse;
import com.matheus.fintrack.usuario.mapper.UsuarioMapperImpl;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant CRIADO_EM = Instant.parse("2026-11-23T13:00:00Z");
    private static final String SENHA = "senha-forte-123";

    @Mock
    private UsuarioService usuarioService;

    @Mock
    private TokenService tokenService;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private AuthService service;

    @BeforeEach
    void configurar() {
        service = new AuthService(usuarioService, encoder, tokenService, new UsuarioMapperImpl());
    }

    @Test
    void deveGuardarSomenteOHashDaSenha() {
        Usuario criado = usuario(encoder.encode(SENHA));
        when(usuarioService.cadastrar(eq("Matheus"), eq("matheus@email.com"), anyString())).thenReturn(criado);

        UsuarioResponse resposta = service.registrar(new RegistroRequest("Matheus", "matheus@email.com", SENHA));

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(usuarioService).cadastrar(eq("Matheus"), eq("matheus@email.com"), hash.capture());
        assertThat(hash.getValue()).isNotEqualTo(SENHA).startsWith("$2");
        assertThat(encoder.matches(SENHA, hash.getValue())).isTrue();
        assertThat(resposta.id()).isEqualTo(1L);
        assertThat(resposta.email()).isEqualTo("matheus@email.com");
    }

    @Test
    void naoDeveExporOHashDaSenhaNaResposta() {
        when(usuarioService.cadastrar(anyString(), anyString(), anyString())).thenReturn(usuario("hash-secreto"));

        UsuarioResponse resposta = service.registrar(new RegistroRequest("Matheus", "matheus@email.com", SENHA));

        assertThat(resposta.toString()).doesNotContain("hash-secreto");
    }

    @Test
    void deveRecusarSenhaComMaisDe72Bytes() {
        RegistroRequest request = new RegistroRequest("Matheus", "matheus@email.com", "é".repeat(40));

        assertThatThrownBy(() -> service.registrar(request)).isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(usuarioService);
    }

    @Test
    void devePropagarEmailJaCadastrado() {
        when(usuarioService.cadastrar(anyString(), anyString(), anyString()))
                .thenThrow(new EmailJaCadastradoException());

        assertThatThrownBy(() -> service.registrar(new RegistroRequest("Matheus", "matheus@email.com", SENHA)))
                .isInstanceOf(EmailJaCadastradoException.class);
    }

    @Test
    void deveEmitirTokenQuandoAsCredenciaisConferem() {
        Usuario usuario = usuario(encoder.encode(SENHA));
        TokenResponse token = new TokenResponse("Bearer", "jwt", 3600);
        when(usuarioService.buscarPorEmail("matheus@email.com")).thenReturn(Optional.of(usuario));
        when(tokenService.emitir(usuario)).thenReturn(token);

        assertThat(service.login(new LoginRequest("matheus@email.com", SENHA))).isSameAs(token);
    }

    @Test
    void deveRecusarSenhaIncorreta() {
        when(usuarioService.buscarPorEmail("matheus@email.com"))
                .thenReturn(Optional.of(usuario(encoder.encode(SENHA))));

        assertThatThrownBy(() -> service.login(new LoginRequest("matheus@email.com", "senha-errada-999")))
                .isInstanceOf(CredenciaisInvalidasException.class);

        verify(tokenService, never()).emitir(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deveRecusarEmailInexistenteComAMesmaMensagemDaSenhaIncorreta() {
        when(usuarioService.buscarPorEmail("matheus@email.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("matheus@email.com", SENHA)))
                .isInstanceOf(CredenciaisInvalidasException.class)
                .hasMessage(new CredenciaisInvalidasException().getMessage());

        verifyNoInteractions(tokenService);
    }

    private Usuario usuario(String senhaHash) {
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", senhaHash, CRIADO_EM);
        ReflectionTestUtils.setField(usuario, "id", 1L);
        return usuario;
    }
}
