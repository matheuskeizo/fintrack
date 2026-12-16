package com.matheus.fintrack.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.jayway.jsonpath.JsonPath;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.painel.websocket.CotacaoWebSocketHandler;
import com.matheus.fintrack.painel.websocket.PulsoDoWebSocket;

/** WebSocket /ws/cotacoes de ponta a ponta: servidor numa porta aleatória, cliente de verdade, coleta acionada pelo teste. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PainelWebSocketIT extends IntegracaoBase {

    private static final Duration LIMITE = Duration.ofSeconds(10);

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private CotacaoWebSocketHandler servidorDoSocket;

    @Autowired
    private CotacaoService cotacaoService;

    @Autowired
    private PulsoDoWebSocket pulso;

    private final List<WebSocketSession> abertas = new ArrayList<>();

    @AfterEach
    void fecharConexoes() throws Exception {
        for (WebSocketSession sessao : abertas) {
            if (sessao.isOpen()) {
                sessao.close();
            }
        }
        abertas.clear();
        esperarAte(() -> servidorDoSocket.conexoesAbertas() == 0, "as conexões fecharem");
    }

    @Test
    void deveEnviarACotacaoColetadaAQuemEstaConectadoSemPrecisarDeToken() throws Exception {
        BlockingQueue<String> recebidas = new LinkedBlockingQueue<>();
        conectar(recebidas);
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora());

        mvc.perform(get("/cotacoes/PETR4")).andExpect(status().isOk());

        String mensagem = proximaCotacao(recebidas);
        assertThat(JsonPath.<String>read(mensagem, "$.tipo")).isEqualTo("COTACAO");
        assertThat(JsonPath.<String>read(mensagem, "$.cotacao.ticker")).isEqualTo("PETR4");
        assertThat(JsonPath.<Number>read(mensagem, "$.cotacao.preco").doubleValue()).isEqualTo(40.0);
        assertThat(JsonPath.<String>read(mensagem, "$.cotacao.tipo")).isEqualTo("ACAO");
    }

    @Test
    void deveEnviarACotacaoATodosOsClientes() throws Exception {
        BlockingQueue<String> primeiro = new LinkedBlockingQueue<>();
        BlockingQueue<String> segundo = new LinkedBlockingQueue<>();
        conectar(primeiro);
        conectar(segundo);
        PROVEDORES.brapiRetorna("VALE3", "60.00", agora());

        cotacaoService.coletar("VALE3", TipoAtivo.ACAO);

        assertThat(JsonPath.<String>read(proximaCotacao(primeiro), "$.cotacao.ticker")).isEqualTo("VALE3");
        assertThat(JsonPath.<String>read(proximaCotacao(segundo), "$.cotacao.ticker")).isEqualTo("VALE3");
    }

    @Test
    void naoDeveRepetirACotacaoQueNaoMudouDesdeOUltimoEnvio() throws Exception {
        BlockingQueue<String> recebidas = new LinkedBlockingQueue<>();
        conectar(recebidas);
        PROVEDORES.brapiRetorna("PETR4", "40.00", agora().minus(10, ChronoUnit.MINUTES));

        cotacaoService.coletar("PETR4", TipoAtivo.ACAO);
        cotacaoService.coletar("PETR4", TipoAtivo.ACAO);
        PROVEDORES.brapiRetorna("PETR4", "41.00", agora());
        cotacaoService.coletar("PETR4", TipoAtivo.ACAO);

        double primeira = JsonPath.<Number>read(proximaCotacao(recebidas), "$.cotacao.preco").doubleValue();
        double segunda = JsonPath.<Number>read(proximaCotacao(recebidas), "$.cotacao.preco").doubleValue();
        assertThat(primeira).isEqualTo(40.0);
        assertThat(segunda).as("a segunda coleta, igual à primeira, não gera mensagem").isEqualTo(41.0);
    }

    @Test
    void deveEnviarOSinalDeVidaPeriodico() throws Exception {
        BlockingQueue<String> recebidas = new LinkedBlockingQueue<>();
        conectar(recebidas);

        pulso.pulsar();

        long limite = System.nanoTime() + LIMITE.toNanos();
        boolean recebeu = false;
        while (!recebeu && System.nanoTime() < limite) {
            String mensagem = recebidas.poll(200, TimeUnit.MILLISECONDS);
            recebeu = mensagem != null && "PULSO".equals(JsonPath.<String>read(mensagem, "$.tipo"));
        }
        assertThat(recebeu).as("mensagem PULSO").isTrue();
    }

    @Test
    void deveEsquecerAConexaoQuandoOClienteSai() throws Exception {
        WebSocketSession sessao = conectar(new LinkedBlockingQueue<>());
        assertThat(servidorDoSocket.conexoesAbertas()).isEqualTo(1);

        sessao.close(CloseStatus.NORMAL);

        esperarAte(() -> servidorDoSocket.conexoesAbertas() == 0, "o servidor esquecer a conexão");
    }

    @Test
    void deveRecusarConexaoVindaDeOutraOrigem() {
        WebSocketHttpHeaders cabecalhos = new WebSocketHttpHeaders();
        cabecalhos.setOrigin("http://site-malicioso.example");

        var tentativa = new StandardWebSocketClient()
                .execute(new TextWebSocketHandler(), cabecalhos, URI.create(endereco()));

        assertThatThrownBy(() -> tentativa.get(LIMITE.toSeconds(), TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
        assertThat(servidorDoSocket.conexoesAbertas()).isZero();
    }

    private String endereco() {
        return "ws://localhost:" + porta + "/ws/cotacoes";
    }

    // espera o servidor registrar a conexão (o "conectou" do cliente chega antes do registro)
    private WebSocketSession conectar(BlockingQueue<String> recebidas) throws Exception {
        int esperadas = servidorDoSocket.conexoesAbertas() + 1;
        TextWebSocketHandler cliente = new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession sessao, TextMessage mensagem) {
                recebidas.add(mensagem.getPayload());
            }
        };
        WebSocketSession sessao = new StandardWebSocketClient()
                .execute(cliente, new WebSocketHttpHeaders(), URI.create(endereco()))
                .get(LIMITE.toSeconds(), TimeUnit.SECONDS);
        abertas.add(sessao);
        esperarAte(() -> servidorDoSocket.conexoesAbertas() >= esperadas, "o servidor registrar a conexão");
        return sessao;
    }

    // próxima mensagem COTACAO; ignora os PULSO que chegarem no meio
    private String proximaCotacao(BlockingQueue<String> recebidas) throws InterruptedException {
        long limite = System.nanoTime() + LIMITE.toNanos();
        while (System.nanoTime() < limite) {
            String mensagem = recebidas.poll(200, TimeUnit.MILLISECONDS);
            if (mensagem != null && "COTACAO".equals(JsonPath.<String>read(mensagem, "$.tipo"))) {
                return mensagem;
            }
        }
        throw new AssertionError("Nenhuma mensagem COTACAO chegou em " + LIMITE.toSeconds() + "s");
    }

    private static void esperarAte(BooleanSupplier condicao, String descricao) throws InterruptedException {
        long limite = System.nanoTime() + LIMITE.toNanos();
        while (!condicao.getAsBoolean()) {
            if (System.nanoTime() > limite) {
                throw new AssertionError("Tempo esgotado esperando " + descricao);
            }
            Thread.sleep(25);
        }
    }
}
