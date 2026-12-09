package com.matheus.fintrack.shared.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Só descreve o erro no Swagger; a resposta de verdade é montada pelo TratadorGlobalDeExcecoes. */
@Schema(description = "Formato padrão de erro da API (application/problem+json)")
public record ProblemaResponse(
        @Schema(description = "Identifica o tipo do problema", example = "about:blank")
        String type,
        @Schema(description = "Resumo curto do erro", example = "Ativo não encontrado")
        String title,
        @Schema(description = "Código de status HTTP", example = "404")
        int status,
        @Schema(description = "Explicação específica desta ocorrência", example = "Ativo não encontrado: ABCD3")
        String detail,
        @Schema(description = "Caminho da requisição que gerou o erro", example = "/cotacoes/ABCD3")
        String instance,
        @Schema(description = "Código estável, próprio para o cliente tratar o erro por programa", example = "ATIVO_NAO_ENCONTRADO")
        String codigo,
        @Schema(description = "Momento do erro (UTC)", example = "2026-11-24T17:08:12Z")
        Instant timestamp,
        @Schema(description = "Campos inválidos. Só aparece no erro DADOS_INVALIDOS", nullable = true)
        List<ErroDeCampo> erros) {

    @Schema(description = "Um campo da requisição que não passou na validação")
    public record ErroDeCampo(
            @Schema(description = "Nome do campo", example = "ticker")
            String campo,
            @Schema(description = "O que está errado", example = "não deve estar em branco")
            String mensagem) {
    }
}
