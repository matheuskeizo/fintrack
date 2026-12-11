package com.matheus.fintrack.usuario.service;

import java.time.Clock;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.shared.excecao.EmailJaCadastradoException;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.repository.UsuarioRepository;

@Service
public class UsuarioService {

    private final UsuarioRepository repository;
    private final Clock relogio;

    public UsuarioService(UsuarioRepository repository, Clock relogio) {
        this.repository = repository;
        this.relogio = relogio;
    }

    public Usuario cadastrar(String nome, String email, String senhaHash) {
        String emailNormalizado = normalizar(email);
        if (repository.existsByEmail(emailNormalizado)) {
            throw new EmailJaCadastradoException();
        }
        try {
            return repository.saveAndFlush(
                    new Usuario(nome.trim(), emailNormalizado, senhaHash, relogio.instant()));
        } catch (DataIntegrityViolationException e) {
            throw new EmailJaCadastradoException();
        }
    }

    public Optional<Usuario> buscarPorEmail(String email) {
        return repository.findByEmail(normalizar(email));
    }

    public Optional<Usuario> buscarPorId(Long id) {
        return repository.findById(id);
    }

    private String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
