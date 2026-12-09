package com.matheus.fintrack.shared;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;

public final class Paginacao {

    public static final int TAMANHO_MAXIMO = 100;

    private Paginacao() {
    }

    public static void validar(int pagina, int tamanho) {
        if (pagina < 0) {
            throw new ParametroInvalidoException("O parâmetro 'pagina' deve ser maior ou igual a 0.");
        }
        if (tamanho < 1 || tamanho > TAMANHO_MAXIMO) {
            throw new ParametroInvalidoException(
                    "O parâmetro 'tamanho' deve estar entre 1 e %d.".formatted(TAMANHO_MAXIMO));
        }
    }

    public static PageRequest solicitar(int pagina, int tamanho, Sort ordenacao) {
        validar(pagina, tamanho);
        return PageRequest.of(pagina, tamanho, ordenacao);
    }
}
