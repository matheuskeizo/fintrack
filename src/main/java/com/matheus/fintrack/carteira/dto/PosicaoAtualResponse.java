package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Posição resumida de um ativo")
public record PosicaoAtualResponse(
        @Schema(description = "Quantidade em carteira", example = "100")
        long quantidade,
        @Schema(description = "Preço médio de compra (R$)", example = "38.5200")
        BigDecimal precoMedio,
        @Schema(description = "Lucro (ou prejuízo) já realizado com vendas (R$)", example = "0.0000")
        BigDecimal lucroRealizado) {
}
