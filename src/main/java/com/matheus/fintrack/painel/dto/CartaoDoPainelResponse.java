package com.matheus.fintrack.painel.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.matheus.fintrack.ativo.model.TipoAtivo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Um ativo do painel: cotação, estatísticas e a série do gráfico")
public record CartaoDoPainelResponse(
        @Schema(description = "Código do ativo", example = "PETR4")
        String ticker,
        @Schema(description = "Nome do ativo segundo o provedor", example = "PETROBRAS PN N2")
        String nome,
        @Schema(description = "Tipo do ativo")
        TipoAtivo tipo,
        @Schema(description = "Preço mais recente em reais (R$)", example = "38.52")
        BigDecimal preco,
        @Schema(description = "Variação percentual do dia informada pelo provedor; pode ser nula", example = "1.25", nullable = true)
        BigDecimal variacaoPercentual,
        @Schema(description = "Volume negociado no dia; pode ser nulo", example = "18234500", nullable = true)
        Long volume,
        @Schema(description = "Momento da cotação segundo o provedor (UTC)", example = "2026-11-24T17:07:00Z")
        Instant cotadoEm,
        @Schema(description = "true quando os provedores falharam e esta é a última cotação salva no banco", example = "false")
        boolean desatualizada,
        @Schema(description = "De onde vem a série do gráfico: brapi (fechamentos diários do provedor) ou coletado "
                + "(cotações que a FinTrack guardou, usado quando o histórico do provedor não está disponível)",
                example = "brapi")
        String origemDaSerie,
        @Schema(description = "Estatísticas do período do gráfico")
        EstatisticasResponse estatisticas,
        @Schema(description = "Série do gráfico, do dia mais antigo para o mais recente")
        List<PontoDaSerieResponse> serie) {
}
