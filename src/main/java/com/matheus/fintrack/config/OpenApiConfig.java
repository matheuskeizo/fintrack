package com.matheus.fintrack.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "FinTrack API",
                version = "1.0.0",
                description = """
                        API REST de cotações e carteira de investimentos.

                        **Como testar as rotas protegidas:** cadastre-se em `POST /auth/register`, entre em \
                        `POST /auth/login`, copie o `token` da resposta e clique em **Authorize** (cadeado) \
                        aqui no topo. Depois disso o Swagger envia o token em todas as chamadas.

                        **Erros:** todos seguem o formato `application/problem+json`, com um campo `codigo` \
                        estável (por exemplo `ATIVO_NAO_ENCONTRADO`) para o cliente tratar por programa.

                        **Aviso:** projeto exclusivamente educacional. As cotações vêm de APIs gratuitas de \
                        terceiros, podem ter atraso e erros, e **não constituem recomendação de investimento**."""),
        tags = {
                @Tag(name = OpenApiConfig.TAG_AUTENTICACAO,
                        description = "Cadastro e login. Rotas públicas; o login devolve o token JWT."),
                @Tag(name = OpenApiConfig.TAG_COTACOES,
                        description = "Cotações de ações, FIIs e do dólar, com histórico próprio. Rotas públicas."),
                @Tag(name = OpenApiConfig.TAG_CARTEIRA,
                        description = "Transações, posições e resumo da carteira do usuário autenticado."),
                @Tag(name = OpenApiConfig.TAG_ALERTAS,
                        description = "Alertas de preço do usuário autenticado, avisados por e-mail.")
        })
@SecurityScheme(
        name = OpenApiConfig.ESQUEMA_JWT,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Token devolvido por POST /auth/login")
public class OpenApiConfig {

    public static final String ESQUEMA_JWT = "bearer-jwt";

    public static final String TAG_AUTENTICACAO = "Autenticação";
    public static final String TAG_COTACOES = "Cotações";
    public static final String TAG_CARTEIRA = "Carteira";
    public static final String TAG_ALERTAS = "Alertas";
}
