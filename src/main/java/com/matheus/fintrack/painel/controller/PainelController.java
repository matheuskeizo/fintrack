package com.matheus.fintrack.painel.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.matheus.fintrack.config.OpenApiConfig;
import com.matheus.fintrack.painel.dto.PainelResponse;
import com.matheus.fintrack.painel.service.PainelService;
import com.matheus.fintrack.shared.dto.ProblemaResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/cotacoes/painel")
@Tag(name = OpenApiConfig.TAG_COTACOES)
public class PainelController {

    private final PainelService service;

    public PainelController(PainelService service) {
        this.service = service;
    }

    @Operation(
            summary = "Painel de ativos (carrossel)",
            description = "Ativos iniciais configurados mais os já usados no sistema, cada um com a cotação atual, "
                    + "estatísticas e a série de fechamentos do gráfico. Os dados têm cerca de 30 minutos de atraso "
                    + "(plano gratuito da brapi). Um ativo cuja cotação não puder ser obtida fica de fora. "
                    + "Para receber as atualizações sem consultar de novo, conecte-se ao WebSocket `/ws/cotacoes`.")
    @ApiResponse(responseCode = "200", description = "Painel montado")
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @GetMapping
    public PainelResponse painel() {
        return service.montar();
    }
}
