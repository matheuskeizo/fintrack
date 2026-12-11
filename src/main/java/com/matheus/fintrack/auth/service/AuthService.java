package com.matheus.fintrack.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.auth.dto.LoginRequest;
import com.matheus.fintrack.auth.dto.RegistroRequest;
import com.matheus.fintrack.auth.dto.TokenResponse;
import com.matheus.fintrack.shared.excecao.CredenciaisInvalidasException;
import com.matheus.fintrack.shared.excecao.ParametroInvalidoException;
import com.matheus.fintrack.usuario.dto.UsuarioResponse;
import com.matheus.fintrack.usuario.mapper.UsuarioMapper;
import com.matheus.fintrack.usuario.model.Usuario;
import com.matheus.fintrack.usuario.service.UsuarioService;

@Service
public class AuthService {

    private static final int TAMANHO_MAXIMO_DA_SENHA_EM_BYTES = 72;

    private final UsuarioService usuarioService;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final UsuarioMapper usuarioMapper;
    private final String hashParaUsuarioInexistente;

    public AuthService(
            UsuarioService usuarioService,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            UsuarioMapper usuarioMapper) {
        this.usuarioService = usuarioService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.usuarioMapper = usuarioMapper;
        this.hashParaUsuarioInexistente = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public UsuarioResponse registrar(RegistroRequest request) {
        if (request.senha().getBytes(StandardCharsets.UTF_8).length > TAMANHO_MAXIMO_DA_SENHA_EM_BYTES) {
            throw new ParametroInvalidoException(
                    "A senha deve ter no máximo %d bytes.".formatted(TAMANHO_MAXIMO_DA_SENHA_EM_BYTES));
        }
        Usuario usuario = usuarioService.cadastrar(
                request.nome(), request.email(), passwordEncoder.encode(request.senha()));
        return usuarioMapper.paraResponse(usuario);
    }

    public TokenResponse login(LoginRequest request) {
        Usuario usuario = usuarioService.buscarPorEmail(request.email()).orElse(null);
        String hash = usuario != null ? usuario.getSenhaHash() : hashParaUsuarioInexistente;
        boolean senhaConfere = passwordEncoder.matches(request.senha(), hash);
        if (usuario == null || !senhaConfere) {
            throw new CredenciaisInvalidasException();
        }
        return tokenService.emitir(usuario);
    }
}
