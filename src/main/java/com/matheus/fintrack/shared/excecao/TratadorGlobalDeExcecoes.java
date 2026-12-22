package com.matheus.fintrack.shared.excecao;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class TratadorGlobalDeExcecoes extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(TratadorGlobalDeExcecoes.class);
    private static final int STATUS_422 = 422;

    @ExceptionHandler(TickerInvalidoException.class)
    public ProblemDetail tratar(TickerInvalidoException e) {
        return problema(HttpStatus.BAD_REQUEST, "TICKER_INVALIDO", "Ticker inválido", e.getMessage());
    }

    @ExceptionHandler(AtivoNaoEncontradoException.class)
    public ProblemDetail tratar(AtivoNaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "ATIVO_NAO_ENCONTRADO", "Ativo não encontrado", e.getMessage());
    }

    @ExceptionHandler(ProviderIndisponivelException.class)
    public ProblemDetail tratar(ProviderIndisponivelException e) {
        log.warn("Provedores de cotação indisponíveis: {}", e.getMessage(), e);
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "PROVEDOR_INDISPONIVEL", "Provedor indisponível",
                "Não foi possível obter a cotação no momento. Tente novamente em instantes.");
    }

    @ExceptionHandler(ParametroInvalidoException.class)
    public ProblemDetail tratar(ParametroInvalidoException e) {
        return problema(HttpStatus.BAD_REQUEST, "PARAMETRO_INVALIDO", "Parâmetro inválido", e.getMessage());
    }

    @ExceptionHandler(HistoricoInsuficienteException.class)
    public ProblemDetail tratar(HistoricoInsuficienteException e) {
        return problema(HttpStatusCode.valueOf(STATUS_422), "HISTORICO_INSUFICIENTE", "Histórico insuficiente",
                e.getMessage());
    }

    @ExceptionHandler(EmailJaCadastradoException.class)
    public ProblemDetail tratar(EmailJaCadastradoException e) {
        return problema(HttpStatus.CONFLICT, "EMAIL_JA_CADASTRADO", "E-mail já cadastrado", e.getMessage());
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ProblemDetail tratar(CredenciaisInvalidasException e) {
        return problema(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "Credenciais inválidas", e.getMessage());
    }

    @ExceptionHandler(VendaAcimaDaPosicaoException.class)
    public ProblemDetail tratar(VendaAcimaDaPosicaoException e) {
        return problema(HttpStatusCode.valueOf(STATUS_422), "VENDA_ACIMA_DA_POSICAO", "Venda acima da posição",
                e.getMessage());
    }

    @ExceptionHandler(AlertaNaoEncontradoException.class)
    public ProblemDetail tratar(AlertaNaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "ALERTA_NAO_ENCONTRADO", "Alerta não encontrado", e.getMessage());
    }

    @ExceptionHandler(LimiteDeAlertasException.class)
    public ProblemDetail tratar(LimiteDeAlertasException e) {
        return problema(HttpStatusCode.valueOf(STATUS_422), "LIMITE_DE_ALERTAS_ATINGIDO",
                "Limite de alertas atingido", e.getMessage());
    }

    @ExceptionHandler(TransacaoNaoEncontradaException.class)
    public ProblemDetail tratar(TransacaoNaoEncontradaException e) {
        return problema(HttpStatus.NOT_FOUND, "TRANSACAO_NAO_ENCONTRADA", "Transação não encontrada", e.getMessage());
    }

    @ExceptionHandler(LimiteDeRequisicoesException.class)
    public ProblemDetail tratar(LimiteDeRequisicoesException e) {
        return problema(HttpStatus.TOO_MANY_REQUESTS, "LIMITE_DE_REQUISICOES", "Muitas requisições", e.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", "Dados inválidos",
                "Um ou mais campos da requisição são inválidos.");
        List<Map<String, String>> erros = e.getBindingResult().getFieldErrors().stream()
                .map(erro -> Map.of(
                        "campo", erro.getField(),
                        "mensagem", Objects.requireNonNullElse(erro.getDefaultMessage(), "valor inválido")))
                .toList();
        problema.setProperty("erros", erros);
        return handleExceptionInternal(e, problema, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "CORPO_INVALIDO", "Corpo da requisição inválido",
                "O corpo da requisição está ausente, malformado ou contém valores de formato inválido.");
        return handleExceptionInternal(e, problema, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail tratarInesperado(Exception e) {
        log.error("Erro inesperado", e);
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", "Erro interno",
                "Ocorreu um erro inesperado. Tente novamente mais tarde.");
    }

    private ProblemDetail problema(HttpStatusCode status, String codigo, String titulo, String detalhe) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo);
        problema.setProperty("codigo", codigo);
        problema.setProperty("timestamp", Instant.now());
        return problema;
    }
}
