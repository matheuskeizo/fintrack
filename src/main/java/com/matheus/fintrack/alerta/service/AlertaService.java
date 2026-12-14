package com.matheus.fintrack.alerta.service;

import java.time.Clock;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.alerta.dto.AlertaRequest;
import com.matheus.fintrack.alerta.dto.AlertaResponse;
import com.matheus.fintrack.alerta.mapper.AlertaMapper;
import com.matheus.fintrack.alerta.model.Alerta;
import com.matheus.fintrack.alerta.repository.AlertaRepository;
import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.config.AlertaProperties;
import com.matheus.fintrack.cotacao.model.SimboloCotacao;
import com.matheus.fintrack.cotacao.service.ResolvedorDeAtivo;
import com.matheus.fintrack.shared.EscalaMonetaria;
import com.matheus.fintrack.shared.Paginacao;
import com.matheus.fintrack.shared.dto.PaginaResponse;
import com.matheus.fintrack.shared.excecao.AlertaNaoEncontradoException;
import com.matheus.fintrack.shared.excecao.LimiteDeAlertasException;

@Service
public class AlertaService {

    private final AlertaRepository repository;
    private final ResolvedorDeAtivo resolvedorDeAtivo;
    private final AlertaMapper mapper;
    private final AlertaProperties propriedades;
    private final Clock relogio;

    public AlertaService(
            AlertaRepository repository,
            ResolvedorDeAtivo resolvedorDeAtivo,
            AlertaMapper mapper,
            AlertaProperties propriedades,
            Clock relogio) {
        this.repository = repository;
        this.resolvedorDeAtivo = resolvedorDeAtivo;
        this.mapper = mapper;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    public AlertaResponse criar(Long usuarioId, AlertaRequest request) {
        SimboloCotacao simbolo = SimboloCotacao.de(request.ticker());
        if (repository.countByUsuarioIdAndAtivaTrue(usuarioId) >= propriedades.maxPorUsuario()) {
            throw new LimiteDeAlertasException(propriedades.maxPorUsuario());
        }
        Ativo ativo = resolvedorDeAtivo.resolver(simbolo);
        Alerta alerta = repository.save(new Alerta(
                usuarioId,
                ativo,
                request.condicao(),
                EscalaMonetaria.preco(request.valorAlvo()),
                relogio.instant()));
        return mapper.paraResponse(alerta);
    }

    public PaginaResponse<AlertaResponse> listar(Long usuarioId, int pagina, int tamanho) {
        Page<Alerta> alertas = repository.findByUsuarioId(
                usuarioId, Paginacao.solicitar(pagina, tamanho, Sort.by(Sort.Direction.DESC, "id")));
        return PaginaResponse.de(alertas.map(mapper::paraResponse));
    }

    public void remover(Long usuarioId, Long id) {
        if (repository.deleteByIdAndUsuarioId(id, usuarioId) == 0) {
            throw new AlertaNaoEncontradoException(id);
        }
    }
}
