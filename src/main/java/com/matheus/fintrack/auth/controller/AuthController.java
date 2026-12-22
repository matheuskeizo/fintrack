package com.matheus.fintrack.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.matheus.fintrack.auth.dto.LoginRequest;
import com.matheus.fintrack.auth.dto.RegistroRequest;
import com.matheus.fintrack.auth.dto.TokenResponse;
import com.matheus.fintrack.auth.service.AuthService;
import com.matheus.fintrack.config.OpenApiConfig;
import com.matheus.fintrack.shared.dto.ProblemaResponse;
import com.matheus.fintrack.usuario.dto.UsuarioResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth")
@Tag(name = OpenApiConfig.TAG_AUTENTICACAO)
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @Operation(
            summary = "Cadastrar usuário",
            description = "Cria a conta. O e-mail é guardado em minúsculas e a senha, com BCrypt.")
    @ApiResponse(responseCode = "201", description = "Usuário criado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS ou CORPO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "409", description = "EMAIL_JA_CADASTRADO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse registrar(@Valid @RequestBody RegistroRequest request) {
        return service.registrar(request);
    }

    @Operation(
            summary = "Entrar e obter o token JWT",
            description = "Devolve um token válido por 1 hora (veja `expiraEmSegundos`). "
                    + "Envie-o no cabeçalho `Authorization: Bearer <token>` nas rotas protegidas.")
    @ApiResponse(responseCode = "200", description = "Login feito")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS ou CORPO_INVALIDO",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "401", description = "CREDENCIAIS_INVALIDAS",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @ApiResponse(responseCode = "429", description = "LIMITE_DE_REQUISICOES",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemaResponse.class)))
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }
}
