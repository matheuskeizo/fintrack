package com.matheus.fintrack.ativo.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;

@Service
public class AtivoService {

    private final AtivoRepository repository;

    public AtivoService(AtivoRepository repository) {
        this.repository = repository;
    }

    public Ativo obterOuCriar(String ticker, String nome, TipoAtivo tipo) {
        return repository.findByTicker(ticker)
                .orElseGet(() -> criar(ticker, nome, tipo));
    }

    private Ativo criar(String ticker, String nome, TipoAtivo tipo) {
        try {
            return repository.saveAndFlush(new Ativo(ticker, nome, tipo));
        } catch (DataIntegrityViolationException e) {
            return repository.findByTicker(ticker).orElseThrow(() -> e);
        }
    }
}
