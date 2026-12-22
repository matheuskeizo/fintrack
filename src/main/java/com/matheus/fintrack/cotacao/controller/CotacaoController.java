package com.matheus.fintrack.cotacao.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.matheus.fintrack.config.OpenApiConfig;
import com.matheus.fintrack.cotacao.dto.CotacaoResponse;
import com.matheus.fintrack.cotacao.dto.VariacaoResponse;
import com.matheus.fintrack.cotacao.service.CotacaoService;
import com.matheus.fintrack.cotacao.service.HistoricoService;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.dto.ProblemaResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/cotacoes")
@Tag(name = OpenApiConfig.TAG_COTACOES)
public class CotacaoController {

    private final CotacaoService service;
    private final HistoricoService historicoService;

    public CotacaoController(CotacaoService service, HistoricoService historicoService) {
        this.service = service;
        this.historicoService = historicoService;
    }

    @Operation(
            summary = "Cotação atual do dólar",
            description = "Dólar comercial (USD-BRL). Usa a AwesomeAPI e, se ela falhar, a PTAX do Banco Central. "
                    + "Se nenhum provedor responder, devolve a última cotação salva com `desatualizada = true`.")
    @ApiResponse(responseCode = "200", description = "Cotação do dólar")
    @ApiResponse(responseCode = "503", description = "PROVEDOR_INDISPONIVEL",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/dolar")
    public CotacaoResponse dolar() {
        return service.buscarDolar();
    }

    @Operation(
            summary = "Cotação atual de uma ação ou FII",
            description = "Consulta a brapi (com cache no Redis: 5 minutos no pregão, 1 hora fora dele) e grava a cotação "
                    + "no histórico. Se a brapi falhar, devolve a última cotação salva com `desatualizada = true`.")
    @ApiResponse(responseCode = "200", description = "Cotação encontrada")
    @ApiResponse(responseCode = "400", description = "TICKER_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ATIVO_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "503", description = "PROVEDOR_INDISPONIVEL",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/{ticker}")
    public CotacaoResponse atual(
            @Parameter(description = "Código do ativo (maiúsculas ou minúsculas)", example = "PETR4")
            @PathVariable String ticker) {
        return service.buscarAtual(ticker);
    }

    @Operation(
            summary = "Histórico de cotações",
            description = "Cotações que a FinTrack já coletou do ativo, da mais recente para a mais antiga. "
                    + "Sem `de` e `ate`, devolve os últimos 30 dias. O intervalo pode ter no máximo 366 dias.")
    @ApiResponse(responseCode = "200", description = "Página do histórico")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ATIVO_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/{ticker}/historico")
    public PaginaResponse<CotacaoResponse> historico(
            @Parameter(description = "Código do ativo", example = "PETR4")
            @PathVariable String ticker,
            @Parameter(description = "Data inicial (inclusive), AAAA-MM-DD", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(description = "Data final (inclusive), AAAA-MM-DD", example = "2026-11-24")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @Parameter(description = "Número da página, começando em 0")
            @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Itens por página, de 1 a 100")
            @RequestParam(defaultValue = "20") int tamanho) {
        return historicoService.historico(ticker, de, ate, pagina, tamanho);
    }

    @Operation(
            summary = "Variação de preço em um período",
            description = "Compara a cotação mais recente com a de `periodo` atrás, usando o histórico salvo. "
                    + "Se o histórico for mais curto que o período, usa a cotação mais antiga disponível e "
                    + "marca `periodoCompleto = false`.")
    @ApiResponse(responseCode = "200", description = "Variação calculada")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ATIVO_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "422", description = "HISTORICO_INSUFICIENTE",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping("/{ticker}/variacao")
    public VariacaoResponse variacao(
            @Parameter(description = "Código do ativo", example = "PETR4")
            @PathVariable String ticker,
            @Parameter(description = "Período: número seguido de d (dias, até 365), m (meses, até 12) ou a (anos, até 5)", example = "7d")
            @RequestParam(defaultValue = "7d") String periodo) {
        return historicoService.variacao(ticker, periodo);
    }
}
