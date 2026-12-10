package com.matheus.fintrack.cotacao.model;

import java.time.Period;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

public record Periodo(String texto, Period duracao) {

    private static final Pattern FORMATO = Pattern.compile("([1-9][0-9]{0,2})([dma])");
    private static final int MAXIMO_DIAS = 365;
    private static final int MAXIMO_MESES = 12;
    private static final int MAXIMO_ANOS = 5;

    public static Periodo de(String informado) {
        String normalizado = informado == null ? "" : informado.strip().toLowerCase(Locale.ROOT);
        Matcher formato = FORMATO.matcher(normalizado);
        if (!formato.matches()) {
            throw new ParametroInvalidoException(
                    "Período inválido: '%s'. Use o formato 7d, 2m ou 1a.".formatted(informado));
        }
        int quantidade = Integer.parseInt(formato.group(1));
        char unidade = formato.group(2).charAt(0);
        validarLimite(normalizado, quantidade, unidade);
        return new Periodo(normalizado, duracaoDe(quantidade, unidade));
    }

    private static void validarLimite(String periodo, int quantidade, char unidade) {
        int maximo = switch (unidade) {
            case 'd' -> MAXIMO_DIAS;
            case 'm' -> MAXIMO_MESES;
            default -> MAXIMO_ANOS;
        };
        if (quantidade > maximo) {
            throw new ParametroInvalidoException(
                    "Período '%s' acima do limite: no máximo %d%s.".formatted(periodo, maximo, unidade));
        }
    }

    private static Period duracaoDe(int quantidade, char unidade) {
        return switch (unidade) {
            case 'd' -> Period.ofDays(quantidade);
            case 'm' -> Period.ofMonths(quantidade);
            default -> Period.ofYears(quantidade);
        };
    }
}
