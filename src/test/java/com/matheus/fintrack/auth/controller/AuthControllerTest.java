package com.matheus.fintrack.auth.controller;

import static org.hamcrest.Matchers.hasItems;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.matheus.fintrack.auth.dto.LoginRequest;
import com.matheus.fintrack.auth.dto.RegistroRequest;
import com.matheus.fintrack.auth.dto.TokenResponse;
import com.matheus.fintrack.auth.service.AuthService;
import com.matheus.fintrack.shared.excecao.CredenciaisInvalidasException;
import com.matheus.fintrack.shared.excecao.EmailJaCadastradoException;
import com.matheus.fintrack.shared.excecao.TratadorGlobalDeExcecoes;
import com.matheus.fintrack.usuario.dto.UsuarioResponse;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String REGISTRO_VALIDO =
            "{\"nome\":\"Matheus\",\"email\":\"matheus@email.com\",\"senha\":\"senha-forte-123\"}";
    private static final String LOGIN_VALIDO = "{\"email\":\"matheus@email.com\",\"senha\":\"senha-forte-123\"}";

    @Mock
    private AuthService service;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(service))
                .setControllerAdvice(new TratadorGlobalDeExcecoes())
                .build();
    }

    @Test
    void deveCadastrarUsuarioERetornar201SemSenha() throws Exception {
        when(service.registrar(new RegistroRequest("Matheus", "matheus@email.com", "senha-forte-123")))
                .thenReturn(new UsuarioResponse(1L, "Matheus", "matheus@email.com", Instant.parse("2026-11-23T13:00:00Z")));

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTRO_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nome").value("Matheus"))
                .andExpect(jsonPath("$.email").value("matheus@email.com"))
                .andExpect(jsonPath("$.criadoEm").exists())
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
    }

    @Test
    void deveListarOsCamposInvalidosNoCadastro() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"\",\"email\":\"nao-e-email\",\"senha\":\"curta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros[*].campo", hasItems("nome", "email", "senha")));

        verifyNoInteractions(service);
    }

    @Test
    void deveRecusarCadastroSemCorpo() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));

        verifyNoInteractions(service);
    }

    @Test
    void deveRecusarCadastroComJsonMalformado() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{\"nome\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));
    }

    @Test
    void deveRetornar409QuandoOEmailJaEstaCadastrado() throws Exception {
        when(service.registrar(new RegistroRequest("Matheus", "matheus@email.com", "senha-forte-123")))
                .thenThrow(new EmailJaCadastradoException());

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTRO_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EMAIL_JA_CADASTRADO"));
    }

    @Test
    void deveRetornarOTokenNoLogin() throws Exception {
        when(service.login(new LoginRequest("matheus@email.com", "senha-forte-123")))
                .thenReturn(new TokenResponse("Bearer", "jwt-de-teste", 3600));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.token").value("jwt-de-teste"))
                .andExpect(jsonPath("$.expiraEmSegundos").value(3600));
    }

    @Test
    void deveRetornar401QuandoAsCredenciaisSaoInvalidas() throws Exception {
        when(service.login(new LoginRequest("matheus@email.com", "senha-forte-123")))
                .thenThrow(new CredenciaisInvalidasException());

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_VALIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    void deveRecusarLoginSemOsCampos() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.erros[*].campo", hasItems("email", "senha")));

        verifyNoInteractions(service);
    }
}
