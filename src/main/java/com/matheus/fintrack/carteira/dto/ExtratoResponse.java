package com.matheus.fintrack.carteira.dto;

import com.matheus.fintrack.shared.dto.PaginaResponse;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Histórico de transações, da mais recente para a mais antiga, com os totais do filtro")
public record ExtratoResponse(
        ResumoDoExtratoResponse resumo,
        PaginaResponse<LinhaDoExtratoResponse> transacoes) {
}
