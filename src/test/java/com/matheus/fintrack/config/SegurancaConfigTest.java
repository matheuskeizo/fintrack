package com.matheus.fintrack.config;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.matheus.fintrack.auth.service.TokenService;
import com.matheus.fintrack.usuario.model.Usuario;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

@SpringJUnitWebConfig(SegurancaConfigTest.Configuracao.class)
class SegurancaConfigTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes!!";
    private static final JwtProperties PROPRIEDADES = new JwtProperties(SEGREDO, Duration.ofHours(1), "fintrack");

    @Autowired
    private WebApplicationContext contexto;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void devePermitirConsultaDeCotacaoSemToken() throws Exception {
        mockMvc.perform(get("/cotacoes/PETR4"))
                .andExpect(status().isOk());
    }

    @Test
    void devePermitirCadastroELoginSemToken() throws Exception {
        mockMvc.perform(post("/auth/login")).andExpect(status().isOk());
        mockMvc.perform(post("/auth/register")).andExpect(status().isOk());
    }

    @Test
    void devePermitirHealthEDocumentacaoSemToken() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void devePermitirAbrirOFrontEndSemToken() throws Exception {
        for (String caminho : new String[] {"/", "/index.html", "/favicon.svg", "/css/estilo.css", "/js/app.js"}) {
            mockMvc.perform(get(caminho)).andExpect(status().isOk());
        }
    }

    @Test
    void deveLiberarOsArquivosDoFrontSomentePeloGet() throws Exception {
        mockMvc.perform(post("/js/app.js"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        mockMvc.perform(delete("/css/estilo.css"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void naoDeveLiberarDeGracaOQueNaoEFront() throws Exception {
        mockMvc.perform(get("/jsx/qualquer.js")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/index.html.bak")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test
    void deveExigirTokenNaCarteiraComRespostaJsonPadronizada() throws Exception {
        mockMvc.perform(get("/carteira"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void deveExigirTokenAtePeloPostSemCairEmErroDeCsrf() throws Exception {
        mockMvc.perform(post("/carteira/transacoes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void deveExigirTokenNosAlertas() throws Exception {
        mockMvc.perform(get("/alertas"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        mockMvc.perform(delete("/alertas/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deveExigirTokenEmRotasDesconhecidas() throws Exception {
        mockMvc.perform(get("/qualquer-coisa"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deveAceitarTokenValidoEExporOIdDoUsuarioComoPrincipal() throws Exception {
        mockMvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, "Bearer " + token(PROPRIEDADES, agora())))
                .andExpect(status().isOk())
                .andExpect(content().string("usuario-7"));
    }

    @Test
    void deveRecusarTokenExpirado() throws Exception {
        Clock duasHorasAtras = Clock.fixed(Instant.now().minus(2, ChronoUnit.HOURS), ZoneOffset.UTC);

        mockMvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, "Bearer " + token(PROPRIEDADES, duasHorasAtras)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void deveRecusarTokenAssinadoComOutraChave() throws Exception {
        JwtProperties outraChave = new JwtProperties(
                "outro-segredo-de-teste-com-mais-de-32-bytes", Duration.ofHours(1), "fintrack");

        mockMvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, "Bearer " + token(outraChave, agora())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void deveRecusarTokenDeOutroEmissor() throws Exception {
        JwtProperties outroEmissor = new JwtProperties(SEGREDO, Duration.ofHours(1), "outro-sistema");

        mockMvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, "Bearer " + token(outroEmissor, agora())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void deveRecusarTokenMalformado() throws Exception {
        mockMvc.perform(get("/carteira").header(HttpHeaders.AUTHORIZATION, "Bearer isto-nao-e-um-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    private static Clock agora() {
        return Clock.systemUTC();
    }

    private static String token(JwtProperties propriedades, Clock relogio) {
        Usuario usuario = new Usuario("Matheus", "matheus@email.com", "hash", Instant.parse("2026-11-23T13:00:00Z"));
        ReflectionTestUtils.setField(usuario, "id", 7L);
        TokenService tokenService = new TokenService(
                new NimbusJwtEncoder(new ImmutableSecret<>(propriedades.chave())), propriedades, relogio);
        return tokenService.emitir(usuario).token();
    }

    @Configuration
    @EnableWebMvc
    @Import({SegurancaConfig.class, ErrosDeSeguranca.class})
    static class Configuracao {

        @Bean
        JwtProperties jwtProperties() {
            return PROPRIEDADES;
        }

        @Bean
        ControladorFalso controladorFalso() {
            return new ControladorFalso();
        }
    }

    @RestController
    static class ControladorFalso {

        @GetMapping("/cotacoes/PETR4")
        String cotacao() {
            return "ok";
        }

        @PostMapping("/auth/login")
        String login() {
            return "ok";
        }

        @PostMapping("/auth/register")
        String registrar() {
            return "ok";
        }

        @GetMapping("/actuator/health")
        String saude() {
            return "ok";
        }

        @GetMapping("/v3/api-docs")
        String documentacao() {
            return "ok";
        }

        @GetMapping("/carteira")
        String carteira(Principal principal) {
            return "usuario-" + principal.getName();
        }

        @PostMapping("/carteira/transacoes")
        String transacao() {
            return "ok";
        }

        @GetMapping("/alertas")
        String alertas() {
            return "ok";
        }

        @DeleteMapping("/alertas/1")
        String removerAlerta() {
            return "ok";
        }

        @GetMapping("/qualquer-coisa")
        String qualquerCoisa() {
            return "ok";
        }

        // Caminhos do front-end estático e vizinhos que NÃO devem ser liberados (nomes parecidos).
        @GetMapping({"/", "/index.html", "/favicon.svg", "/css/estilo.css", "/js/app.js",
                "/jsx/qualquer.js", "/index.html.bak", "/actuator/env"})
        String arquivoEstatico() {
            return "ok";
        }

        @PostMapping("/js/app.js")
        String postNoArquivoEstatico() {
            return "ok";
        }

        @DeleteMapping("/css/estilo.css")
        String deleteNoArquivoEstatico() {
            return "ok";
        }
    }
}
