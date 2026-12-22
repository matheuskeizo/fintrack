package com.matheus.fintrack.config;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import com.matheus.fintrack.shared.dto.ProblemaResponse;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "FinTrack API",
                version = "1.0.0",
                description = """
                        API REST de cotações e carteira de investimentos.

                        Para usar as rotas protegidas, cadastre-se em `POST /auth/register`, faça o login em \
                        `POST /auth/login` e cole o `token` da resposta no botão Authorize.

                        Os erros vêm em `application/problem+json`, com um `codigo` que não muda \
                        (por exemplo `ATIVO_NAO_ENCONTRADO`).

                        Projeto de estudo: as cotações vêm de APIs gratuitas, podem ter atraso ou erro e \
                        não constituem recomendação de investimento."""),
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

    // toda resposta 4xx e 5xx documentada nos controllers usa o mesmo corpo de erro
    @Bean
    OpenApiCustomizer corpoDosErros() {
        return api -> {
            ModelConverters.getInstance(true).readAll(ProblemaResponse.class).forEach(api::schema);
            api.getPaths().values().stream()
                    .flatMap(caminho -> caminho.readOperations().stream())
                    .flatMap(operacao -> operacao.getResponses().entrySet().stream())
                    .filter(resposta -> resposta.getKey().startsWith("4") || resposta.getKey().startsWith("5"))
                    .forEach(resposta -> resposta.getValue().setContent(new Content().addMediaType(
                            MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            new io.swagger.v3.oas.models.media.MediaType()
                                    .schema(new Schema<>().$ref("ProblemaResponse")))));
        };
    }
}
