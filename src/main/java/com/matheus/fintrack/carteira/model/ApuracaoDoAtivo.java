package com.matheus.fintrack.carteira.model;

import java.util.List;

public record ApuracaoDoAtivo(ResultadoPosicao posicao, List<VendaApurada> vendas) {
}
