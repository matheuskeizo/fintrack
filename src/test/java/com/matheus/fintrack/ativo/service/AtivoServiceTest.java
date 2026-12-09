package com.matheus.fintrack.ativo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.matheus.fintrack.ativo.model.Ativo;
import com.matheus.fintrack.ativo.model.TipoAtivo;
import com.matheus.fintrack.ativo.repository.AtivoRepository;

@ExtendWith(MockitoExtension.class)
class AtivoServiceTest {

    @Mock
    private AtivoRepository repository;

    @InjectMocks
    private AtivoService service;

    @Test
    void deveRetornarAtivoExistenteSemCriarOutro() {
        Ativo existente = new Ativo("PETR4", "Petrobras", TipoAtivo.ACAO);
        when(repository.findByTicker("PETR4")).thenReturn(Optional.of(existente));

        Ativo resultado = service.obterOuCriar("PETR4", "Petrobras", TipoAtivo.ACAO);

        assertThat(resultado).isSameAs(existente);
        verify(repository, never()).saveAndFlush(any(Ativo.class));
    }

    @Test
    void deveCriarAtivoQuandoNaoExiste() {
        when(repository.findByTicker("VALE3")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(Ativo.class))).thenAnswer(invocacao -> invocacao.getArgument(0));

        Ativo resultado = service.obterOuCriar("VALE3", "Vale", TipoAtivo.ACAO);

        assertThat(resultado.getTicker()).isEqualTo("VALE3");
        assertThat(resultado.getNome()).isEqualTo("Vale");
        assertThat(resultado.getTipo()).isEqualTo(TipoAtivo.ACAO);
    }

    @Test
    void deveRecuperarAtivoCriadoPorOutraRequisicaoNoMesmoInstante() {
        Ativo criadoPorOutra = new Ativo("HGLG11", "CSHG Logistica", TipoAtivo.FII);
        when(repository.findByTicker("HGLG11")).thenReturn(Optional.empty(), Optional.of(criadoPorOutra));
        when(repository.saveAndFlush(any(Ativo.class))).thenThrow(new DataIntegrityViolationException("duplicado"));

        Ativo resultado = service.obterOuCriar("HGLG11", "CSHG Logistica", TipoAtivo.FII);

        assertThat(resultado).isSameAs(criadoPorOutra);
    }
}
