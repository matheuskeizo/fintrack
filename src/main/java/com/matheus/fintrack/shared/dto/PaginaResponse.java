package com.matheus.fintrack.shared.dto;

import java.util.List;

import org.springframework.data.domain.Page;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Página de resultados")
public record PaginaResponse<T>(
        @Schema(description = "Itens desta página")
        List<T> conteudo,
        @Schema(description = "Número da página, começando em 0", example = "0")
        int pagina,
        @Schema(description = "Itens por página (1 a 100)", example = "20")
        int tamanho,
        @Schema(description = "Total de itens em todas as páginas", example = "1")
        long totalElementos,
        @Schema(description = "Total de páginas", example = "1")
        int totalPaginas) {

    public static <T> PaginaResponse<T> de(Page<T> resultado) {
        return new PaginaResponse<>(
                resultado.getContent(),
                resultado.getNumber(),
                resultado.getSize(),
                resultado.getTotalElements(),
                resultado.getTotalPages());
    }
}
