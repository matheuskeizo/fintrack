package com.matheus.fintrack.cotacao.provider.brapi;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.matheus.fintrack.cotacao.model.FechamentoDiario;
import com.matheus.fintrack.cotacao.provider.SerieHistoricaProvider;
import com.matheus.fintrack.cotacao.provider.TradutorDeFalhasHttp;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.excecao.AtivoNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.ProviderIndisponivelException;

/** Fechamentos diários pela brapi. Plano grátis: 1 ticker por chamada e até 3 meses de histórico. */
@Component
public class BrapiSerieHistoricaProvider implements SerieHistoricaProvider {

    private static final String NOME = "brapi-historico";
    // acima disso o plano grátis da brapi não entrega
    static final int MAXIMO_DE_DIAS = 93;
    private static final long LIMITE_DE_SEGUNDOS = 100_000_000_000L;

    private final RestClient restClient;

    public BrapiSerieHistoricaProvider(@Qualifier("brapiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public List<FechamentoDiario> buscarFechamentos(String simbolo, int dias) {
        if (dias < 1 || dias > MAXIMO_DE_DIAS) {
            throw new IllegalArgumentException("O período deve ter de 1 a %d dias.".formatted(MAXIMO_DE_DIAS));
        }
        List<BrapiHistoricoDto.Ponto> pontos = extrairPontos(consultar(simbolo, faixaPara(dias)), simbolo);
        List<FechamentoDiario> fechamentos = converter(pontos);
        if (fechamentos.isEmpty()) {
            throw new ProviderIndisponivelException("Resposta da brapi sem fechamentos válidos para " + simbolo);
        }
        LocalDate ultimo = fechamentos.getLast().data();
        LocalDate corte = ultimo.minusDays(dias);
        return fechamentos.stream().filter(fechamento -> fechamento.data().isAfter(corte)).toList();
    }

    // o menor range da brapi que cobre o período
    static String faixaPara(int dias) {
        if (dias <= 7) {
            return "7d";
        }
        return dias <= 31 ? "1mo" : "3mo";
    }

    private BrapiHistoricoDto consultar(String simbolo, String faixa) {
        try {
            return restClient.get()
                    .uri("/api/v2/stocks/historical?symbols={simbolo}&range={faixa}&interval=1d&sortOrder=asc",
                            simbolo, faixa)
                    .retrieve()
                    .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (requisicao, resposta) -> {
                        throw new AtivoNaoEncontradoException(simbolo);
                    })
                    .body(BrapiHistoricoDto.class);
        } catch (RestClientException e) {
            throw TradutorDeFalhasHttp.traduzir(NOME, e);
        }
    }

    private List<BrapiHistoricoDto.Ponto> extrairPontos(BrapiHistoricoDto resposta, String simbolo) {
        if (resposta == null || resposta.results() == null || resposta.results().isEmpty()) {
            throw new AtivoNaoEncontradoException(simbolo);
        }
        BrapiHistoricoDto.Dados dados = resposta.results().getFirst().data();
        if (dados == null || dados.historicalDataPrice() == null) {
            throw new ProviderIndisponivelException("Resposta da brapi sem histórico para " + simbolo);
        }
        return dados.historicalDataPrice();
    }

    // descarta ponto sem data ou sem fechamento, resolve data repetida e ordena
    private List<FechamentoDiario> converter(List<BrapiHistoricoDto.Ponto> pontos) {
        Map<LocalDate, FechamentoDiario> porData = new TreeMap<>();
        for (BrapiHistoricoDto.Ponto ponto : pontos) {
            LocalDate data = dataDe(ponto.date());
            if (data == null || ponto.close() == null || ponto.close().signum() <= 0) {
                continue;
            }
            porData.put(data, new FechamentoDiario(data, EscalaMonetaria.preco(ponto.close()), volumeDe(ponto.volume())));
        }
        return new ArrayList<>(porData.values());
    }

    private Long volumeDe(BigDecimal volume) {
        return volume == null || volume.signum() < 0 ? null : volume.longValue();
    }

    // aceita segundos Unix, milissegundos Unix e texto ISO. Número vira data em UTC (certa tanto pra
    // carimbo à meia-noite de Brasília quanto às 10h). Devolve null se não entender o formato.
    static LocalDate dataDe(Object bruto) {
        try {
            if (bruto instanceof Number numero) {
                return dataDoEpoch(numero.longValue());
            }
            if (bruto instanceof String texto) {
                return dataDoTexto(texto.strip());
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
        return null;
    }

    private static LocalDate dataDoEpoch(long valor) {
        Instant instante = Math.abs(valor) < LIMITE_DE_SEGUNDOS
                ? Instant.ofEpochSecond(valor)
                : Instant.ofEpochMilli(valor);
        return instante.atOffset(ZoneOffset.UTC).toLocalDate();
    }

    private static LocalDate dataDoTexto(String texto) {
        if (texto.isEmpty()) {
            return null;
        }
        if (texto.chars().allMatch(Character::isDigit)) {
            return dataDoEpoch(Long.parseLong(texto));
        }
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            // não é só data: tenta com horário
        }
        try {
            return OffsetDateTime.parse(texto).toLocalDate();
        } catch (DateTimeParseException e) {
            // sem deslocamento de fuso
        }
        try {
            return LocalDateTime.parse(texto).toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
