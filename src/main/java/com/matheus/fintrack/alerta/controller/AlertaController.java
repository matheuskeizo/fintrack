package com.matheus.fintrack.alerta.controller;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.matheus.fintrack.alerta.dto.AlertaRequest;
import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.service.AlertaService;
import com.matheus.fintrack.config.OpenApiConfig;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.dto.ProblemaResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/alertas")
@Tag(name = OpenApiConfig.TAG_ALERTAS)
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_JWT)
public class AlertaController {

    private final AlertaService service;

    public AlertaController(AlertaService service) {
        this.service = service;
    }

    @Operation(
            summary = "Criar um alerta de preço",
            description = "Avisa por e-mail quando o preço do ativo chegar ao alvo (`ACIMA`: maior ou igual; "
                    + "`ABAIXO`: menor ou igual). Cada alerta dispara uma vez só e depois fica encerrado. "
                    + "A verificação roda a cada minuto sobre a última cotação coletada. Limite de 20 alertas ativos por usuário.")
    @ApiResponse(responseCode = "201", description = "Alerta criado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS, CORPO_INVALIDO ou TICKER_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ATIVO_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "422", description = "LIMITE_DE_ALERTAS_ATINGIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "503", description = "PROVEDOR_INDISPONIVEL",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AlertaResponse criar(Principal principal, @Valid @RequestBody AlertaRequest request) {
        return service.criar(usuarioId(principal), request);
    }

    @Operation(
            summary = "Listar os alertas do usuário",
            description = "Todos os alertas (ativos e já disparados), do mais recente para o mais antigo.")
    @ApiResponse(responseCode = "200", description = "Página de alertas")
    @ApiResponse(responseCode = "400", description = "PARAMETRO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping
    public PaginaResponse<AlertaResponse> listar(
            Principal principal,
            @Parameter(description = "Número da página, começando em 0")
            @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Itens por página, de 1 a 100")
            @RequestParam(defaultValue = "20") int tamanho) {
        return service.listar(usuarioId(principal), pagina, tamanho);
    }

    @Operation(
            summary = "Remover um alerta",
            description = "Remove um alerta do próprio usuário, ativo ou já disparado.")
    @ApiResponse(responseCode = "204", description = "Alerta removido")
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "404", description = "ALERTA_NAO_ENCONTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(
            Principal principal,
            @Parameter(description = "Identificador do alerta", example = "5")
            @PathVariable Long id) {
        service.remover(usuarioId(principal), id);
    }

    private Long usuarioId(Principal principal) {
        return Long.valueOf(principal.getName());
    }
}
