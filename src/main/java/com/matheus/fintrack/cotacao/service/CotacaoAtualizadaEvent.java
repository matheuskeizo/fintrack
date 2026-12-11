package com.matheus.fintrack.cotacao.service;

import com.matheus.fintrack.cotacao.dto.CotacaoResponse;

/** Publicado a cada coleta bem-sucedida. O WebSocket do painel escuta isso sem o serviço de cotações conhecê-lo. */
public record CotacaoAtualizadaEvent(CotacaoResponse cotacao) {
}
