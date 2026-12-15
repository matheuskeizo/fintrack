package com.matheus.fintrack.painel.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Painel de ativos (alimenta o carrossel do front-end)")
public record PainelResponse(
        @Schema(description = "Momento em que o painel foi montado (UTC)", example = "2026-11-24T17:08:12Z")
        Instant geradoEm,
        @Schema(description = "Aviso sobre a defasagem dos dados, para exibir ao usuário")
        String aviso,
        @Schema(description = "Ativos do painel. Um ativo cuja cotação não pôde ser obtida fica de fora")
        List<CartaoDoPainelResponse> ativos) {
}
