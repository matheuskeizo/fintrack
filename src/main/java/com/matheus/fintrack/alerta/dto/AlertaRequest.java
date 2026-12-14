package com.matheus.fintrack.alerta.dto;

import java.math.BigDecimal;

import com.matheus.fintrack.alerta.model.CondicaoAlerta;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "Alerta de preço a criar")
public record AlertaRequest(
        @Schema(description = "Código da ação, FII ou USD-BRL", example = "PETR4")
        @NotBlank @Size(max = 20) String ticker,
        @Schema(description = "ACIMA dispara quando o preço é maior ou igual ao alvo; ABAIXO, quando é menor ou igual")
        @NotNull CondicaoAlerta condicao,
        @Schema(description = "Preço que dispara o alerta (R$), com até 4 casas decimais", example = "40.00")
        @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal valorAlvo) {
}
