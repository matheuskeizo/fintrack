package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class AutenticacaoIT extends IntegracaoBase {

    private static final String CADASTRO = """
            {"nome":"Matheus Keizo","email":"Matheus@Email.COM","senha":"senha-forte-123"}
            """;

    @Test
    void deveCadastrarComEmailNormalizadoESenhaEmBcrypt() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(CADASTRO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.nome").value("Matheus Keizo"))
                .andExpect(jsonPath("$.email").value("matheus@email.com"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());

        String hash = jdbc.queryForObject("SELECT senha_hash FROM usuario WHERE email = ?", String.class, "matheus@email.com");
        assertThat(hash).startsWith("$2").doesNotContain("senha-forte-123");
    }

    @Test
    void deveRecusarEmailJaCadastradoMesmoComOutraCaixa() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(CADASTRO))
                .andExpect(status().isCreated());

        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(CADASTRO.replace("Matheus@Email.COM", "MATHEUS@email.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EMAIL_JA_CADASTRADO"));

        assertThat(contar("SELECT count(*) FROM usuario")).isEqualTo(1);
    }

    @Test
    void deveRecusarCadastroComDadosInvalidos() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"\",\"email\":\"nao-e-email\",\"senha\":\"curta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("DADOS_INVALIDOS"));

        assertThat(contar("SELECT count(*) FROM usuario")).isZero();
    }

    @Test
    void deveEmitirTokenBearerNoLoginComEmailEmQualquerCaixa() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(CADASTRO))
                .andExpect(status().isCreated());

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"MATHEUS@email.com\",\"senha\":\"senha-forte-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiraEmSegundos").value(3600));
    }

    @Test
    void deveRecusarSenhaErradaEEmailInexistenteComAMesmaResposta() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(CADASTRO))
                .andExpect(status().isCreated());

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"matheus@email.com\",\"senha\":\"senha-errada-123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ninguem@email.com\",\"senha\":\"senha-forte-123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    void deveExigirTokenNasRotasProtegidas() throws Exception {
        mvc.perform(get("/carteira"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        mvc.perform(get("/alertas"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void deveAceitarOTokenEmitidoNoLoginERecusarTokenAdulterado() throws Exception {
        String token = cadastrarEEntrar(emailUnico());

        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        mvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, bearer(token + "x")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }
}
