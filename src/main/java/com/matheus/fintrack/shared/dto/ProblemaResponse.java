package com.matheus.fintrack.shared.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Só descreve o erro no Swagger; a resposta de verdade é montada pelo TratadorGlobalDeExcecoes. */
@Schema(description = "Formato padrão de erro da API (application/problem+json)")
public record ProblemaResponse(
        @Schema(example = "about:blank")
        String type,
        @Schema(example = "Ativo não encontrado")
        String title,
        @Schema(example = "404")
        int status,
        @Schema(example = "Ativo não encontrado: ABCD3")
        String detail,
        @Schema(example = "/cotacoes/ABCD3")
        String instance,
        @Schema(description = "Código estável, próprio para o cliente tratar o erro por programa", example = "ATIVO_NAO_ENCONTRADO")
        String codigo,
        @Schema(example = "2026-11-24T17:08:12Z")
        Instant timestamp,
        @Schema(description = "Campos inválidos. Só aparece no erro DADOS_INVALIDOS", nullable = true)
        List<ErroDeCampo> erros) {

    public record ErroDeCampo(
            @Schema(example = "ticker")
            String campo,
            @Schema(example = "não deve estar em branco")
            String mensagem) {
    }
}
