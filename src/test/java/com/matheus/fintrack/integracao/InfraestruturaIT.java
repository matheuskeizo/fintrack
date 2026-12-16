package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Sobe o schema do Flyway num Postgres de verdade e confere que o Hibernate (validate) concorda com ele
 * e que as regras do banco valem.
 */
class InfraestruturaIT extends IntegracaoBase {

    @Test
    void deveSubirComPostgresERedisReaisEReportarSaudeUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void deveAplicarTodasAsMigracoesNoPostgresReal() {
        assertThat(contar("SELECT count(*) FROM flyway_schema_history WHERE success")).isGreaterThanOrEqualTo(4);
    }

    @Test
    void deveImpedirNoBancoUmAlertaAtivoQueJaTemDataDeDisparo() {
        criarUsuarioEAtivo();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO alerta (usuario_id, ativo_id, condicao, valor_alvo, ativo, criado_em, disparado_em)
                SELECT u.id, a.id, 'ACIMA', 10, TRUE, now(), now() FROM usuario u, ativo a
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deveImpedirNoBancoUmAlertaEncerradoSemDataDeDisparo() {
        criarUsuarioEAtivo();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO alerta (usuario_id, ativo_id, condicao, valor_alvo, ativo, criado_em)
                SELECT u.id, a.id, 'ACIMA', 10, FALSE, now() FROM usuario u, ativo a
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void devePermitirAlertasCoerentesNoBanco() {
        criarUsuarioEAtivo();

        int ativo = jdbc.update("""
                INSERT INTO alerta (usuario_id, ativo_id, condicao, valor_alvo, ativo, criado_em)
                SELECT u.id, a.id, 'ACIMA', 10, TRUE, now() FROM usuario u, ativo a
                """);
        int disparado = jdbc.update("""
                INSERT INTO alerta (usuario_id, ativo_id, condicao, valor_alvo, ativo, criado_em, disparado_em, preco_no_disparo)
                SELECT u.id, a.id, 'ABAIXO', 10, FALSE, now(), now(), 9.5 FROM usuario u, ativo a
                """);

        assertThat(ativo + disparado).isEqualTo(2);
    }

    @Test
    void deveImpedirDuasPosicoesDoMesmoAtivoParaOMesmoUsuario() {
        criarUsuarioEAtivo();
        String inserir = """
                INSERT INTO posicao_carteira (usuario_id, ativo_id, quantidade, preco_medio)
                SELECT u.id, a.id, 10, 30 FROM usuario u, ativo a
                """;
        jdbc.update(inserir);

        assertThatThrownBy(() -> jdbc.update(inserir)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void criarUsuarioEAtivo() {
        jdbc.update("INSERT INTO usuario (nome, email, senha_hash, criado_em) VALUES ('Ana', 'ana@teste.com', 'x', now())");
        jdbc.update("INSERT INTO ativo (ticker, nome, tipo) VALUES ('PETR4', 'Petrobras', 'ACAO')");
    }
}
