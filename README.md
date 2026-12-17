# FinTrack API

[![CI](https://github.com/SEU-USUARIO/fintrack-api/actions/workflows/ci.yml/badge.svg)](https://github.com/SEU-USUARIO/fintrack-api/actions/workflows/ci.yml)

API REST de cotações e carteira de investimentos, feita para estudar Java e Spring Boot. Ela busca cotações de ações, FIIs e dólar em APIs gratuitas, guarda um histórico próprio, deixa cada usuário registrar compras e vendas e acompanhar a carteira, e manda um e-mail quando um preço chega no valor que a pessoa definiu.

> Projeto de estudo, sem fins comerciais. Os dados vêm de APIs gratuitas de terceiros, podem ter atraso ou erro e **não constituem recomendação de investimento**.

## O que tem

- Cotações de ações, FIIs e dólar, com cache no Redis e fallback quando um provedor cai
- Histórico próprio de cotações (coletado a cada 30 minutos no horário do pregão) e variação por período
- Cadastro e login com JWT
- Carteira: compras e vendas com corretagem opcional, preço médio, lucro realizado e não realizado, em reais e em dólares
- Histórico de transações com o lucro de cada venda e estimativa de imposto de renda mês a mês (educativa)
- Alertas de preço (acima ou abaixo de um valor) por e-mail
- Painel de ativos em carrossel, atualizado por WebSocket quando chega cotação nova
- Front-end simples servido pela própria API, e Swagger UI

Andamento: fases 0 a 6.3 prontas. Falta a 6.4 (notícias de alta e queda na aba Alertas).

## Stack

Java 25, Spring Boot 4.1, Maven, PostgreSQL 17 + Flyway, Redis 7, Spring Security (JWT), Resilience4j, MapStruct, springdoc-openapi e Docker Compose. O front é HTML, CSS e JavaScript puro (módulos ES), sem framework e sem build. Testes com JUnit 5, Mockito, Testcontainers e WireMock, e o runner do Node no front. CI no GitHub Actions.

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

Modelo de dados (migrações Flyway `V1` a `V5`):

```mermaid
erDiagram
    USUARIO ||--o{ TRANSACAO : registra
    USUARIO ||--o{ POSICAO_CARTEIRA : possui
    USUARIO ||--o{ ALERTA : cria
    ATIVO ||--o{ COTACAO : tem
    ATIVO ||--o{ TRANSACAO : "e negociado em"
    ATIVO ||--o{ POSICAO_CARTEIRA : "e mantido em"
    ATIVO ||--o{ ALERTA : "e monitorado por"

    USUARIO {
        bigint id PK
        varchar email UK
        varchar senha_hash
    }
    ATIVO {
        bigint id PK
        varchar ticker UK
        varchar tipo "ACAO, FII ou MOEDA"
    }
    COTACAO {
        bigint id PK
        bigint ativo_id FK
        numeric preco
        timestamptz cotado_em
        varchar fonte
    }
    TRANSACAO {
        bigint id PK
        bigint usuario_id FK
        bigint ativo_id FK
        varchar tipo "COMPRA ou VENDA"
        bigint quantidade
        numeric preco
        numeric taxas "corretagem e taxas, padrão 0"
        date data
    }
    POSICAO_CARTEIRA {
        bigint id PK
        bigint usuario_id FK
        bigint ativo_id FK
        bigint quantidade
        numeric preco_medio
        numeric lucro_realizado
    }
    ALERTA {
        bigint id PK
        bigint usuario_id FK
        bigint ativo_id FK
        varchar condicao "ACIMA ou ABAIXO"
        numeric valor_alvo
        boolean ativo
        timestamptz disparado_em
    }
```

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

## Testes

| Comando | O que roda | Docker? |
|---------|------------|---------|
| `mvn test` | testes unitários (`*Test`): regras de negócio, controllers e segurança | não |
| `mvn verify` | os unitários e os de integração (`*IT`) | sim |
| `node --test src/test/js/*.test.mjs` | testes do front (Node 20+) | não |

Os `*IT` sobem a aplicação inteira contra Postgres, Redis e Mailpit reais (Testcontainers) e usam WireMock no lugar da brapi, da AwesomeAPI e do Banco Central, então não acessam a internet nem gastam a cota da brapi. Cobrem migrações, cadastro e login, cotação com cache e falha de provedor, o fluxo da carteira, alertas de ponta a ponta (com o e-mail chegando no Mailpit), o painel, o WebSocket e o Swagger.

O `FrontEndEstaticoTest` lê os arquivos do front e falha se alguém usar `innerHTML`, `localStorage`, script ou estilo dentro do HTML, endereço externo ou um `import` de arquivo que não existe. O CI (`.github/workflows/ci.yml`) roda os testes do front, o `mvn verify` e o build da imagem a cada push.

## Front-end

É uma página só, em `src/main/resources/static/`, servida pela API (sem CORS e sem `node_modules`).

| Tela | Endereço | Login? | O que faz |
|------|----------|--------|-----------|
| Cotações | `#/cotacoes` | não | painel de ativos, dólar, consulta de ativo, variação e gráfico do histórico |
| Carteira | `#/carteira` | sim | resumo em reais ou dólares, posições, compras e vendas |
| Histórico | `#/historico` | sim | transações com o lucro de cada venda, filtros e imposto estimado |
| Alertas | `#/alertas` | sim | cria, lista e remove alertas |
| Acesso | `#/entrar` | não | entrar ou criar conta |

Algumas escolhas: a tela é montada com `createElement` e texto puro (nunca HTML vindo de dados); o token fica no `sessionStorage`; a página tem CSP; o gráfico é um SVG feito à mão; e as funções puras (formatação, sessão, cliente da API, rotas, gráfico) ficam separadas da tela para testar em Node. O carrossel pausa quando o mouse ou o foco está nele, quando a aba fica escondida e para quem usa `prefers-reduced-motion`.

<!--
Prints (salvar em docs/img/ e descomentar):
![Tela de cotações](docs/img/front-cotacoes.png)
![Painel de ativos](docs/img/front-painel.png)
![Carteira](docs/img/front-carteira.png)
![Histórico e imposto](docs/img/front-historico.png)
![Swagger UI](docs/img/swagger.png)
![Alerta no Mailpit](docs/img/mailpit-alerta.png)
-->

## Endpoints

| Método | Caminho | Descrição |
|--------|---------|-----------|
| POST | `/auth/register` | cadastra um usuário (nome, e-mail, senha de 8 a 72 caracteres) |
| POST | `/auth/login` | devolve um JWT `Bearer` válido por 1 hora |
| POST | `/carteira/transacoes` | registra compra ou venda, com `taxas` opcional (token) |
| GET | `/carteira/transacoes?ticker=&tipo=&de=&ate=&pagina=0&tamanho=20` | histórico com lucro de cada venda e resumo (token) |
| GET | `/carteira/impostos?ano=2026` | estimativa de imposto, mês a mês (token) |
| GET | `/carteira?pagina=0&tamanho=20` | posições abertas, valorizadas pela cotação atual (token) |
| GET | `/carteira/resumo` | totais em reais e em dólares (token) |
| POST | `/alertas` | cria um alerta de preço de ação, FII ou dólar (token) |
| GET | `/alertas?pagina=0&tamanho=20` | lista os seus alertas (token) |
| DELETE | `/alertas/{id}` | remove um alerta seu (token) |
| GET | `/cotacoes/painel` | painel: preço, gráfico de 30 pregões e estatísticas |
| WS | `/ws/cotacoes` | recebe cada cotação nova coletada (só leitura, mesma origem) |
| GET | `/cotacoes/{ticker}` | cotação atual de uma ação ou FII |
| GET | `/cotacoes/dolar` | cotação atual do dólar (USD-BRL) |
| GET | `/cotacoes/{ticker}/historico?de=&ate=&pagina=0&tamanho=20` | histórico coletado, mais recente primeiro |
| GET | `/cotacoes/{ticker}/variacao?periodo=7d` | variação no período (`7d`, `2m`, `1a`...) |
| GET | `/actuator/health` | saúde da aplicação |

São públicas `/auth/*`, `GET /cotacoes/**`, o WebSocket, o health, o Swagger e os arquivos do front. O resto exige `Authorization: Bearer <token>`.

`de` e `ate` são datas `AAAA-MM-DD` (fuso de São Paulo, `ate` inclusivo; padrão: últimos 30 dias, no máximo 366). `tamanho` vai de 1 a 100. `periodo` aceita número + `d` (até 365), `m` (até 12) ou `a` (até 5). O histórico é próprio: só existe o que a aplicação já coletou, e um ativo entra na coleta agendada depois da primeira consulta a ele. A resposta de cotação traz `fonte` e `desatualizada`.

Os erros seguem o [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) (`application/problem+json`) com os campos extras `codigo` e `timestamp`. A exceção é parâmetro de URL que nem converte (`pagina=abc`, `tipo=TROCA`), que devolve o 400 padrão do Spring.

| Status | `codigo` | Quando |
|--------|----------|--------|
| 400 | `TICKER_INVALIDO` | ticker fora do formato da B3 |
| 400 | `PARAMETRO_INVALIDO` | período, página, datas, ano ou transação inválidos (data futura, moeda, `de` depois de `ate`) |
| 400 | `DADOS_INVALIDOS` | campos do corpo inválidos (lista em `erros`) |
| 400 | `CORPO_INVALIDO` | corpo ausente, JSON malformado ou valor em formato errado |
| 401 | `NAO_AUTENTICADO` | token ausente, inválido ou expirado |
| 401 | `CREDENCIAIS_INVALIDAS` | e-mail ou senha incorretos |
| 403 | `ACESSO_NEGADO` | sem permissão para o recurso |
| 404 | `ATIVO_NAO_ENCONTRADO` | ticker que o provedor não conhece, ou sem histórico coletado |
| 404 | `ALERTA_NAO_ENCONTRADO` | alerta inexistente ou de outro usuário |
| 409 | `EMAIL_JA_CADASTRADO` | e-mail já cadastrado |
| 422 | `HISTORICO_INSUFICIENTE` | menos de duas cotações distintas para calcular a variação |
| 422 | `VENDA_ACIMA_DA_POSICAO` | a venda passa da quantidade que o usuário tinha na data |
| 422 | `LIMITE_DE_ALERTAS_ATINGIDO` | o usuário já tem 20 alertas ativos |
| 500 | `ERRO_INTERNO` | erro inesperado (a mensagem não expõe detalhes) |
| 503 | `PROVEDOR_INDISPONIVEL` | todos os provedores falharam e não há cotação salva |

## Exemplo de uso

```bash
# cadastro e login (guarde o token)
curl -X POST http://localhost:8080/auth/register -H "Content-Type: application/json" \
  -d '{"nome":"Matheus","email":"matheus@email.com","senha":"senha-forte-123"}'
curl -X POST http://localhost:8080/auth/login -H "Content-Type: application/json" \
  -d '{"email":"matheus@email.com","senha":"senha-forte-123"}'
export TOKEN="cole-aqui-o-token"

# compra de 100 PETR4 a R$ 30,00 com R$ 5,00 de taxas, e venda de 50 a R$ 45,00 com R$ 4,90
curl -X POST http://localhost:8080/carteira/transacoes -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"ticker":"PETR4","tipo":"COMPRA","quantidade":100,"preco":30.00,"taxas":5.00,"data":"2026-10-05"}'
curl -X POST http://localhost:8080/carteira/transacoes -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"ticker":"PETR4","tipo":"VENDA","quantidade":50,"preco":45.00,"taxas":4.90,"data":"2026-10-20"}'

curl http://localhost:8080/carteira/resumo -H "Authorization: Bearer $TOKEN"
curl "http://localhost:8080/carteira/impostos?ano=2026" -H "Authorization: Bearer $TOKEN"

# alerta que já está valendo (PETR4 acima de R$ 1,00): o e-mail aparece no Mailpit em até 1 minuto
curl -X POST http://localhost:8080/alertas -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"ticker":"PETR4","condicao":"ACIMA","valorAlvo":1.00}'
```

Na conta do exemplo, o preço médio fica em R$ 30,05 (a taxa da compra entra no custo), as 50 ações vendidas custaram R$ 1.502,50, entraram R$ 2.245,10 e o lucro é R$ 742,60. Como o total vendido no mês foi R$ 2.250,00, abaixo de R$ 20 mil, o mês sai como isento. Dá para fazer o mesmo pelo Swagger: faça o login, copie o `token` e use o botão **Authorize**.

## Como funciona por dentro

**Cotações.** Um job (`@Scheduled`, fuso `America/Sao_Paulo`) roda a cada 30 minutos, de segunda a sexta, das 10h às 18h30, menos nos feriados configurados. Coleta o dólar e os primeiros 20 ativos cadastrados, um de cada vez e com pausa entre as chamadas (a brapi grátis aceita uma requisição por vez); a falha de um ativo não derruba os outros. O cache no Redis dura 5 minutos para ações em horário de pregão, 1 hora fora dele e 1 minuto para o dólar; se o Redis cair, a aplicação segue e trata o cache como vazio. Cada provedor tem retry com backoff e circuit breaker próprios (Resilience4j), e só falha transitória (rede, timeout, HTTP 5xx) é repetida. O dólar tem fallback AwesomeAPI, depois BCB (PTAX). Um índice único `(ativo_id, cotado_em, fonte)` evita gravar duas vezes a mesma cotação.

Conta da cota da brapi (15.000 requisições por mês no plano grátis): 18 ciclos por dia útil × 20 ativos × 22 dias dá 7.920. O histórico do painel (12 ativos × 2 buscas por dia × 30 dias, com cache de 12 horas) soma até 720. Fica perto de 8.600, sem contar as cotações buscadas por quem visita o painel, que não têm teto próprio.

**Painel e WebSocket.** `GET /cotacoes/painel` devolve, para cada ativo, a cotação atual, os fechamentos dos últimos 30 dias e estatísticas (mínima, máxima, variação em 5 pregões e no período, volume médio). Entram primeiro os de `painel.ativos-iniciais` e depois os que o sistema já conhece, até `painel.max-ativos`. A série vem da brapi e fica 12 horas no Redis; se o histórico do provedor falhar, o painel usa as cotações que a própria aplicação coletou e marca o cartão como `coletado`. Quando a coleta traz uma cotação nova, a aplicação publica um evento e o WebSocket repassa a quem está conectado, só se o horário ou o preço mudaram. O servidor manda um `PULSO` a cada 25 segundos para proxies não derrubarem a conexão, ignora o que o navegador enviar, aceita só a mesma origem e desconecta cliente lento. O navegador reconecta sozinho (1 s, 2 s, 4 s... até 30 s).

**Carteira.** A posição de cada ativo é recalculada do zero a partir de todas as transações, em ordem de data (no mesmo dia, compras antes de vendas). Assim uma transação retroativa fica certa e uma venda maior que a posição naquela data é recusada (422) sem gravar nada. O custo da venda é a fatia do custo total (`custo total × vendidas ÷ em carteira`, 4 casas); vendendo tudo, leva o custo inteiro, então custos das vendas mais o que sobrou sempre fecham com o total comprado. Taxas de compra entram no custo e taxas de venda abatem o que foi recebido. Valores são `BigDecimal` com `HALF_UP`. O registro trava a linha da posição (`SELECT ... FOR UPDATE`) e a chamada HTTP ao provedor acontece fora da transação. Em dólares, a conversão usa o dólar de agora, não o da data da compra.

**Imposto estimado.** Modelo simples de swing trade, por mês e por modalidade. Ações: 15% sobre o lucro, isento se o total vendido no mês for até R$ 20.000. FIIs: 20%, sem isenção. Prejuízo fica guardado e só abate lucro da mesma modalidade, e mês isento não consome o prejuízo guardado. Day trade só é sinalizado. Fora do escopo: IRRF, valor mínimo do DARF, ETFs, BDRs, desdobramentos e bonificações. É educativo e não substitui o cálculo oficial nem um contador.

**Alertas.** `ACIMA` dispara quando o preço atinge ou passa do alvo, e `ABAIXO` quando atinge ou cai abaixo; cada alerta dispara uma vez e guarda `disparadoEm` e `precoNoDisparo`. Um job a cada minuto lê a última cotação salva no banco (não chama API externa), então o alerta reage à última coleta; cotações com mais de 5 dias são ignoradas. Antes do e-mail, o job reivindica o alerta com um `UPDATE ... WHERE ativo = true`, que só uma rodada consegue ganhar, e se o SMTP falhar o alerta é reativado para tentar de novo. O banco ainda confere a regra com `CHECK (ativo = (disparado_em IS NULL))`. Limite de 20 alertas ativos por usuário.

**Autenticação.** JWT HS256 validado pelo Spring Security (resource server), com o id do usuário no `sub`. O segredo vem só de variável de ambiente e a aplicação não sobe com segredo curto. Senhas ficam como hash BCrypt. O login responde igual para e-mail inexistente e senha errada, e gasta o mesmo trabalho de hash nos dois casos. Não há refresh token nem revogação.

## Decisões

- **Monólito modular** em vez de microsserviços: é um projeto de uma pessoa só, e um processo é simples de rodar e depurar.
- **Flyway com `ddl-auto: validate`**: o schema é SQL versionado e o Hibernate só confere.
- **Testes de integração com Postgres real**, não H2, porque `CHECK`, índice parcial e `TIMESTAMPTZ` se comportam diferente.
- **Histórico próprio**: as APIs gratuitas não entregam histórico, então a coleta agendada cria o da aplicação (só existe o que ela já coletou).
- **Cotação desatualizada em vez de erro**: o último preço conhecido, avisado como `desatualizada`, ajuda mais que um 503.
- **Retry só para falha transitória**, circuit breaker por provedor: repetir erro definitivo (token inválido, limite de uso) só piora.
- **Alertas leem o banco**, sem chamar API: a avaliação por minuto não gasta cota.
- **Erros em `application/problem+json`** com `codigo` estável, para o cliente tratar pelo código e não pelo texto.
- **WebSocket sem STOMP**, só do servidor para o navegador: o painel só recebe. Como as conexões ficam na memória, só funciona com uma instância.
- **Front sem framework**, com token no `sessionStorage`, CSP e nenhum `innerHTML`. Nenhum armazenamento do navegador é imune a XSS, então a defesa principal é nunca tratar dado como HTML.
- **Imposto como estimativa**, com os limites declarados, em vez de fingir precisão.

## Configuração

Propriedades em `src/main/resources/application.yml`, sob `fintrack`:

| Propriedade | Padrão | Para que serve |
|-------------|--------|----------------|
| `coleta.habilitada` | `true` | liga e desliga o job de coleta |
| `coleta.cron` | `0 0/30 10-18 * * MON-FRI` | quando o job dispara |
| `coleta.janela-inicio` / `janela-fim` | `10:00` / `18:30` | horário (São Paulo) em que a coleta vale |
| `coleta.max-ativos-por-ciclo` | `20` | teto por ciclo (protege a cota) |
| `coleta.feriados` | datas de 2026 | dias sem pregão; atualizar todo ano |
| `cache.ttl-acao-pregao` / `ttl-acao-fora-pregao` / `ttl-moeda` | `5m` / `1h` / `1m` | validade no Redis |
| `resiliencia.tentativas.maximo` / `espera-inicial` | `3` / `300ms` | retry com backoff |
| `resiliencia.disjuntor.*` | janela 10, mínimo 5, 50%, 60s | quando o circuit breaker abre |
| `painel.ativos-iniciais` | PETR4, VALE3, ITUB4, BBDC4, BBAS3, WEGE3, MGLU3, HGLG11 | ativos fixos do painel |
| `painel.max-ativos` / `dias-da-serie` / `ttl-serie` | `12` / `30` / `12h` | tamanho do painel e do gráfico |
| `painel.max-conexoes` | `100` | conexões WebSocket ao mesmo tempo |
| `seguranca.jwt.expiracao` | `1h` | validade do token |
| `alertas.cron` | `0 * * * * *` | frequência da avaliação |
| `alertas.max-por-usuario` | `20` | alertas ativos por usuário |
| `alertas.idade-maxima-da-cotacao` | `5d` | cotação mais velha não dispara alerta |

A lista de feriados é manual porque não achei uma fonte oficial gratuita e estável do calendário da B3. Quarta-feira de Cinzas, que tem horário especial, não é tratada.

## Estrutura

Em `com.matheus.fintrack`: `auth`, `usuario`, `ativo`, `cotacao`, `carteira`, `alerta`, `painel`, `config` e `shared`. Dentro de cada módulo, o código se divide em `controller`, `service`, `repository`, `dto`, `mapper` e `model`. Os testes seguem a mesma estrutura em `src/test/java`, com os `*IT` em `integracao/`.

```text
.
├── .github/workflows/ci.yml   testes e build da imagem
├── Dockerfile                 imagem da API (multi-stage)
├── docker-compose.yml         API + PostgreSQL + Redis + Mailpit
├── .env.example               modelo das variáveis
├── package.json               só configura os testes JS do front
└── src/
    ├── main/java/             código da API
    ├── main/resources/        application.yml, migrações (db/migration) e o front (static/)
    └── test/                  testes Java (java/) e do front (js/)
```

## Deploy

Não fiz deploy, então o que segue é o que eu faria, não algo que testei. A opção que mais combina com o projeto (jobs agendados, Postgres e Redis) é uma VM sempre ligada rodando o mesmo `docker compose up -d --build` (o nível "Always Free" da Oracle Cloud é uma possibilidade; confira os limites atuais na documentação deles). Antes de subir:

1. Gerar um `JWT_SECRET` e uma senha de banco novos, nunca reaproveitar os locais.
2. Abrir para a internet só a porta da API; o compose já prende Postgres, Redis e Mailpit em `127.0.0.1`.
3. Usar HTTPS. Se houver proxy reverso, ele precisa repassar o upgrade de WebSocket em `/ws/cotacoes` e manter o `Host` original (o servidor só aceita a mesma origem). Não testei com proxy.
4. O Mailpit não envia e-mail de verdade. Para alertas reais, apontar `SPRING_MAIL_*` para um SMTP de verdade (e listar essas variáveis no `environment` do serviço `app`).

O plano grátis do Render serve só para demonstração: o serviço dorme sem uso (e os jobs param), o Postgres grátis expira e a saída SMTP nas portas comuns é bloqueada.

## Limitações e próximos passos

- Os dados têm cerca de 30 minutos de atraso e não há garantia de disponibilidade. Não existe API pública e gratuita de cotações da B3 em tempo real; a interface `CotacaoProvider` permite plugar um distribuidor licenciado no futuro.
- Dois pontos do histórico do painel ainda não foram conferidos com um token real: o formato do campo `date` (o leitor aceita segundos, milissegundos e texto ISO) e se o plano grátis devolve `interval=1d`. Se não devolver, os cartões saem com o gráfico de reserva, sem erro.
- A coleta atualiza só os 20 primeiros ativos cadastrados.
- Sem refresh token, sem proventos, desdobramentos ou frações de ação, e o imposto é só uma estimativa.
- O front não tem teste de tela (end-to-end); só as funções puras são testadas.
- Próximos passos: notícias de alta e queda na aba Alertas (6.4) e, se fizer sentido, exportação da carteira e métricas com Prometheus e Grafana.
