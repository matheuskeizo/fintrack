# FinTrack

[![CI](https://github.com/matheuskeizo/fintrack/actions/workflows/ci.yml/badge.svg)](https://github.com/matheuskeizo/fintrack/actions/workflows/ci.yml)

API REST de cotações e carteira de investimentos, feita em Java e Spring Boot. Ela busca cotações de ações, FIIs e dólar em APIs gratuitas, guarda um histórico próprio, deixa cada usuário registrar compras e vendas e acompanhar a carteira, e manda um e-mail quando um preço chega no valor que a pessoa definiu.

> Projeto de estudo, sem fins comerciais. Os dados vêm de APIs gratuitas de terceiros, podem ter atraso ou erro e **não constituem recomendação de investimento**.

![Painel de cotações](docs/img/cotacoes.png)

| Carteira | Histórico |
|----------|-----------|
| ![Carteira com posições e lucro](docs/img/carteira.png) | ![Histórico com o lucro de cada venda](docs/img/historico.png) |

## O que tem

- Cotações de ações, FIIs e dólar, com cache no Redis e fallback quando um provedor cai
- Histórico próprio de cotações (coletado a cada 30 minutos no horário do pregão) e variação por período
- Cadastro e login com JWT
- Carteira: compras e vendas com corretagem opcional, preço médio, lucro realizado e não realizado, em reais e em dólares
- Correção e exclusão de transações, com a posição recalculada
- Histórico de transações com o lucro de cada venda e estimativa de imposto de renda mês a mês (educativa)
- Alertas de preço (acima ou abaixo de um valor) por e-mail
- Painel de ativos em carrossel, atualizado por WebSocket quando chega cotação nova
- Limite de requisições por IP no login e nas cotações públicas
- Front-end simples servido pela própria API, e Swagger UI

## Stack

Java 25, Spring Boot 4.1, Maven, PostgreSQL 17 + Flyway, Redis 7, Spring Security (JWT), Resilience4j, MapStruct, springdoc-openapi e Docker Compose. O front é HTML, CSS e JavaScript puro (módulos ES), sem framework e sem build. Testes com JUnit 5, Mockito, Testcontainers e WireMock, e o runner do Node no front. CI no GitHub Actions.

## Como rodar

Precisa de Docker com Compose e de um token gratuito da [brapi.dev](https://brapi.dev). Para rodar pela IDE também precisa de JDK 25 e Maven 3.9+.

Primeiro o `.env`:

```bash
cp .env.example .env
```

Edite o arquivo: troque a senha do banco, cole o token em `BRAPI_TOKEN` e coloque um `JWT_SECRET` de verdade (mínimo de 32 caracteres; `openssl rand -base64 48` gera um). Com o valor de exemplo a aplicação se recusa a subir, de propósito. O `.env` não vai para o Git nem para a imagem Docker.

**Tudo no Docker:**

```bash
docker compose up --build
```

A primeira vez demora porque a imagem da API é compilada dentro do Docker. Quando o log mostrar `Started FintrackApplication`, está no ar:

- front-end: <http://localhost:8080>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- e-mails de teste (Mailpit): <http://localhost:8025>

`docker compose down` para parar (os dados ficam) e `docker compose down -v` para parar e apagar o banco.

**Pela IDE:** sobe só a infraestrutura e roda a API pelo Maven (ou pelo play do IntelliJ). Não use as duas formas juntas, as duas querem a porta 8080.

```bash
docker compose up -d postgres redis mailpit
mvn spring-boot:run
```

Teste rápido:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/cotacoes/PETR4
curl http://localhost:8080/cotacoes/dolar
curl "http://localhost:8080/cotacoes/PETR4/variacao?periodo=7d"
```

## Arquitetura

Um monólito com um pacote por assunto (`auth`, `usuario`, `ativo`, `cotacao`, `carteira`, `alerta`, `painel`).

```mermaid
flowchart LR
    cliente["Cliente<br/>(Swagger, curl, front-end)"] -->|"HTTP + JWT"| seg

    subgraph api["FinTrack API (Spring Boot)"]
        direction TB
        seg["Spring Security<br/>valida o JWT"] --> ctrl["Controllers"] --> svc["Services"]
        jobs["Jobs agendados<br/>coleta: a cada 30 min<br/>alertas: a cada 1 min"] --> svc
        svc -.->|"cotação nova"| ws["WebSocket<br/>/ws/cotacoes"]
    end

    ws -.->|"mensagens"| cliente

    svc --> pg[("PostgreSQL<br/>usuários, carteira, alertas<br/>e histórico de cotações")]
    svc --> redis[("Redis<br/>cache de cotações<br/>e de séries do painel")]
    svc -->|"retry + circuit breaker"| brapi["brapi.dev<br/>ações e FIIs<br/>(cotação e histórico)"]
    svc -->|"retry + circuit breaker"| awesome["AwesomeAPI<br/>dólar"]
    svc -.->|"se a AwesomeAPI falhar"| bcb["Banco Central (PTAX)<br/>dólar"]
    svc -->|SMTP| mail["Mailpit (local)<br/>ou um SMTP de verdade"]
```

Uma consulta de cotação (`GET /cotacoes/PETR4`) olha o cache primeiro; se não achar, pergunta ao provedor e grava no histórico; se o provedor falhar, devolve a última cotação salva marcada como `desatualizada`. Só responde 503 se nunca houve cotação daquele ativo.

Mais detalhes: [como funciona por dentro](docs/como-funciona.md), [endpoints e códigos de erro](docs/api.md) e [deploy](docs/deploy.md).

## Decisões

- **Monólito modular** em vez de microsserviços: é um projeto de uma pessoa só, e um processo é simples de rodar e depurar.
- **Testes de integração com Postgres real**, não H2, porque `CHECK`, índice parcial e `TIMESTAMPTZ` se comportam diferente.
- **Cotação desatualizada em vez de erro**: o último preço conhecido, avisado como `desatualizada`, ajuda mais que um 503.
- **Retry só para falha transitória**, circuit breaker por provedor: repetir erro definitivo (token inválido, limite de uso) só piora.
- **Alertas leem o banco**, sem chamar API: a avaliação por minuto não gasta cota.

## Testes

| Comando | O que roda | Docker? |
|---------|------------|---------|
| `mvn test` | testes unitários (`*Test`): regras de negócio, controllers e segurança | não |
| `mvn verify` | os unitários e os de integração (`*IT`) | sim |
| `node --test src/test/js/*.test.mjs` | testes do front (Node 20+) | não |

Os `*IT` sobem a aplicação inteira contra Postgres, Redis e Mailpit reais (Testcontainers) e usam WireMock no lugar da brapi, da AwesomeAPI e do Banco Central, então não acessam a internet nem gastam a cota da brapi. Cobrem migrações, cadastro e login, cotação com cache e falha de provedor, o fluxo da carteira, alertas de ponta a ponta (com o e-mail chegando no Mailpit), o painel, o WebSocket e o Swagger.

O `FrontEndEstaticoTest` lê os arquivos do front e falha se alguém usar `innerHTML`, `localStorage`, script ou estilo dentro do HTML, endereço externo ou um `import` de arquivo que não existe. O CI (`.github/workflows/ci.yml`) roda os testes do front, o `mvn verify` e o build da imagem a cada push.

## Uso de IA

Fiz este projeto nas férias, com meus conhecimentos e com apoio de IA na escrita do código, dos testes e da documentação.

## Limitações e próximos passos

- Os dados têm cerca de 30 minutos de atraso e não há garantia de disponibilidade. Não existe API pública e gratuita de cotações da B3 em tempo real; a interface `CotacaoProvider` permite plugar um distribuidor licenciado no futuro.
- A coleta atualiza só os 20 primeiros ativos cadastrados.
- Sem refresh token, sem proventos, desdobramentos ou frações de ação, e o imposto é só uma estimativa.
- O front não tem teste de tela (end-to-end); só as funções puras são testadas.
- Próximos passos: notícias de alta e queda na aba Alertas e, se fizer sentido, exportação da carteira e métricas com Prometheus e Grafana.
