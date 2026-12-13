package com.matheus.fintrack.carteira.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.matheus.fintrack.carteira.model.TipoTransacao;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Schema(description = "Compra ou venda a registrar na carteira")
public record TransacaoRequest(
        @Schema(description = "Código da ação ou FII (moedas não são aceitas)", example = "PETR4")
        @NotBlank @Size(max = 20) String ticker,
        @Schema(description = "COMPRA ou VENDA")
        @NotNull TipoTransacao tipo,
        @Schema(description = "Quantidade de cotas ou ações (número inteiro, maior que zero)", example = "100")
        @NotNull @Positive @Max(1_000_000_000) Long quantidade,
        @Schema(description = "Preço unitário pago ou recebido (R$), com até 4 casas decimais", example = "38.52")
        @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal preco,
        @Schema(description = "Corretagem e taxas da operação (R$), com até 4 casas decimais. Opcional: sem ele, vale 0", example = "4.90")
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal taxas,
        @Schema(description = "Data da operação, no formato AAAA-MM-DD. Não pode ser futura", example = "2026-11-20")
        @NotNull LocalDate data) {
}
