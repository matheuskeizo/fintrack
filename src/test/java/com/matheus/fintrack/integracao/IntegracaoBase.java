package com.matheus.fintrack.integracao;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.jayway.jsonpath.JsonPath;
import com.matheus.fintrack.shared.Fuso;

/**
 * Base dos ITs: Spring inteiro contra Postgres, Redis e Mailpit em containers, com um WireMock no lugar
 * das APIs externas. Os containers sobem uma vez por execução; banco e cache são limpos entre os testes.
 */
@SpringBootTest
@SuppressWarnings("rawtypes")
abstract class IntegracaoBase {

    private static final String SEGREDO_JWT = "segredo-de-integracao-com-mais-de-32-bytes-ok";

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
    private static final GenericContainer REDIS =
            new GenericContainer(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    private static final GenericContainer MAILPIT =
            new GenericContainer(DockerImageName.parse("axllent/mailpit:latest")).withExposedPorts(1025, 8025);

    protected static final ProvedoresFalsos PROVEDORES = new ProvedoresFalsos();

    static {
        POSTGRES.start();
        REDIS.start();
        MAILPIT.start();
        PROVEDORES.iniciar();
    }

    @DynamicPropertySource
    static void configurarAmbiente(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);

        registro.add("spring.data.redis.host", REDIS::getHost);
        registro.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));

        registro.add("spring.mail.host", MAILPIT::getHost);
        registro.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));

        registro.add("fintrack.provedores.brapi.base-url", PROVEDORES::urlBase);
        registro.add("fintrack.provedores.brapi.token", () -> ProvedoresFalsos.TOKEN_DA_BRAPI);
        registro.add("fintrack.provedores.awesome-api.base-url", PROVEDORES::urlBase);
        registro.add("fintrack.provedores.bcb.base-url", PROVEDORES::urlBase);

        registro.add("fintrack.seguranca.jwt.segredo", () -> SEGREDO_JWT);

        // agendamentos desligados: os testes chamam coleta e avaliação direto, sem depender do relógio
        registro.add("fintrack.coleta.habilitada", () -> "false");
        registro.add("fintrack.alertas.habilitada", () -> "false");

        // tentativas rápidas pros testes de falha não esperarem
        registro.add("fintrack.resiliencia.tentativas.espera-inicial", () -> "10ms");
    }

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private DataSource dataSource;

    @Autowired
    protected StringRedisTemplate redis;

    protected MockMvc mvc;
    protected JdbcTemplate jdbc;

    @BeforeEach
    void prepararAmbiente() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("TRUNCATE TABLE alerta, posicao_carteira, transacao, cotacao, usuario, ativo RESTART IDENTITY CASCADE");
        limparCache();
        PROVEDORES.limpar();
    }

    protected void limparCache() {
        Set<String> chaves = redis.keys("fintrack:*");
        if (chaves != null && !chaves.isEmpty()) {
            redis.delete(chaves);
        }
    }

    protected static Instant agora() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    protected static LocalDate hoje() {
        return LocalDate.now(Fuso.SAO_PAULO);
    }

    // e-mail diferente a cada chamada: a caixa do Mailpit é compartilhada entre os testes
    protected static String emailUnico() {
        return "usuario-" + UUID.randomUUID() + "@teste.com";
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected String cadastrarEEntrar(String email) throws Exception {
        mvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Usuario de Teste","email":"%s","senha":"senha-forte-123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        MvcResult login = mvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"senha-forte-123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();

        return JsonPath.read(login.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.token");
    }

    protected long contar(String sql) {
        Long total = jdbc.queryForObject(sql, Long.class);
        return total == null ? 0 : total;
    }

    protected String mensagensDoMailpit() {
        String url = "http://%s:%d/api/v1/messages".formatted(MAILPIT.getHost(), MAILPIT.getMappedPort(8025));
        return RestClient.create().get().uri(url).retrieve().body(String.class);
    }
}
