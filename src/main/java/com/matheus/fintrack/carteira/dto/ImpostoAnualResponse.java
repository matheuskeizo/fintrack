package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Estimativa educativa do imposto de renda sobre vendas, mês a mês, em um ano")
public record ImpostoAnualResponse(
        @Schema(description = "Ano consultado", example = "2026")
        int ano,
        @Schema(description = "Soma do imposto estimado dos meses do ano (R$)", example = "150.0000")
        BigDecimal impostoTotalNoAno,
        @Schema(description = "Meses do ano que tiveram vendas, do mais recente para o mais antigo")
        List<ImpostoMensalResponse> meses,
        @Schema(description = "Limites desta estimativa")
        String aviso) {
}
