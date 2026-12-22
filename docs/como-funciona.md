# Como funciona por dentro

**Cotações.** Um job (`@Scheduled`, fuso `America/Sao_Paulo`) roda a cada 30 minutos, de segunda a sexta, das 10h às 18h30, menos nos feriados configurados. Coleta o dólar e os primeiros 20 ativos cadastrados, um de cada vez e com pausa entre as chamadas (a brapi grátis aceita uma requisição por vez); a falha de um ativo não derruba os outros. O cache no Redis dura 5 minutos para ações em horário de pregão, 1 hora fora dele e 1 minuto para o dólar; se o Redis cair, a aplicação segue e trata o cache como vazio. Cada provedor tem retry com backoff e circuit breaker próprios (Resilience4j), e só falha transitória (rede, timeout, HTTP 5xx) é repetida. O dólar tem fallback AwesomeAPI, depois BCB (PTAX). Um índice único `(ativo_id, cotado_em, fonte)` evita gravar duas vezes a mesma cotação.

Conta da cota da brapi (15.000 requisições por mês no plano grátis): 18 ciclos por dia útil × 20 ativos × 22 dias dá 7.920. O histórico do painel (12 ativos × 2 buscas por dia × 30 dias, com cache de 12 horas) soma até 720. Fica perto de 8.600, sem contar as cotações buscadas por quem visita o painel, que só têm o limite por IP descrito abaixo.

**Painel e WebSocket.** `GET /cotacoes/painel` devolve, para cada ativo, a cotação atual, os fechamentos dos últimos 30 dias e estatísticas (mínima, máxima, variação em 5 pregões e no período, volume médio). Entram primeiro os de `painel.ativos-iniciais` e depois os que o sistema já conhece, até `painel.max-ativos`. A série vem da brapi e fica 12 horas no Redis; se o histórico do provedor falhar, o painel usa as cotações que a própria aplicação coletou e marca o cartão como `coletado`. Quando a coleta traz uma cotação nova, a aplicação publica um evento e o WebSocket repassa a quem está conectado, só se o horário ou o preço mudaram. O servidor manda um `PULSO` a cada 25 segundos para proxies não derrubarem a conexão, ignora o que o navegador enviar, aceita só a mesma origem e desconecta cliente lento. O navegador reconecta sozinho (1 s, 2 s, 4 s... até 30 s).

**Carteira.** A posição de cada ativo é recalculada do zero a partir de todas as transações, em ordem de data (no mesmo dia, compras antes de vendas). Assim uma transação retroativa fica certa e uma venda maior que a posição naquela data é recusada (422) sem gravar nada. O custo da venda é a fatia do custo total (`custo total × vendidas ÷ em carteira`, 4 casas); vendendo tudo, leva o custo inteiro, então custos das vendas mais o que sobrou sempre fecham com o total comprado. Taxas de compra entram no custo e taxas de venda abatem o que foi recebido. Valores são `BigDecimal` com `HALF_UP`. O registro trava a linha da posição (`SELECT ... FOR UPDATE`) e a chamada HTTP ao provedor acontece fora da transação. Em dólares, a conversão usa o dólar de agora, não o da data da compra.

Corrigir ou excluir uma transação segue o mesmo caminho: trava a posição, muda a transação e recalcula tudo. Se alguma venda ficar sem saldo, a operação inteira é desfeita (422).

**Imposto estimado.** Modelo simples de swing trade, por mês e por modalidade. Ações: 15% sobre o lucro, isento se o total vendido no mês for até R$ 20.000. FIIs: 20%, sem isenção. Prejuízo fica guardado e só abate lucro da mesma modalidade, e mês isento não consome o prejuízo guardado. Day trade só é sinalizado. Fora do escopo: IRRF, valor mínimo do DARF, ETFs, BDRs, desdobramentos e bonificações. É educativo e não substitui o cálculo oficial nem um contador.

**Alertas.** `ACIMA` dispara quando o preço atinge ou passa do alvo, e `ABAIXO` quando atinge ou cai abaixo; cada alerta dispara uma vez e guarda `disparadoEm` e `precoNoDisparo`. Um job a cada minuto lê a última cotação salva no banco (não chama API externa), então o alerta reage à última coleta; cotações com mais de 5 dias são ignoradas. Antes do e-mail, o job reivindica o alerta com um `UPDATE ... WHERE ativo = true`, que só uma rodada consegue ganhar, e se o SMTP falhar o alerta é reativado para tentar de novo. O banco ainda confere a regra com `CHECK (ativo = (disparado_em IS NULL))`. Limite de 20 alertas ativos por usuário.

**Autenticação.** JWT HS256 validado pelo Spring Security (resource server), com o id do usuário no `sub`. O segredo vem só de variável de ambiente e a aplicação não sobe com segredo curto. Senhas ficam como hash BCrypt. O login responde igual para e-mail inexistente e senha errada, e gasta o mesmo trabalho de hash nos dois casos. Não há refresh token nem revogação.

**Limite de requisições.** Por IP e por minuto do relógio: 10 em `/auth/**` (dificulta adivinhar senha) e 60 em `/cotacoes/**` (protege a cota da brapi). A contagem fica no Redis e, se ele cair, as requisições passam. Não é um teto global: muitos IPs juntos ainda podem gastar a cota.

## Modelo de dados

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

## Front-end

É uma página só, em `src/main/resources/static/`, servida pela API (sem CORS e sem `node_modules`).

| Tela | Endereço | Login? | O que faz |
|------|----------|--------|-----------|
| Cotações | `#/cotacoes` | não | painel de ativos, dólar, consulta de ativo, variação e gráfico do histórico |
| Carteira | `#/carteira` | sim | resumo em reais ou dólares, posições, compras e vendas |
| Histórico | `#/historico` | sim | transações com o lucro de cada venda, filtros, edição e exclusão, e imposto estimado |
| Alertas | `#/alertas` | sim | cria, lista e remove alertas |
| Acesso | `#/entrar` | não | entrar ou criar conta |

Algumas escolhas: a tela é montada com `createElement` e texto puro (nunca HTML vindo de dados); o token fica no `sessionStorage`; a página tem CSP; o gráfico é um SVG feito à mão; e as funções puras (formatação, sessão, cliente da API, rotas, gráfico) ficam separadas da tela para testar em Node. O carrossel pausa quando o mouse ou o foco está nele, quando a aba fica escondida e para quem usa `prefers-reduced-motion`.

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
| `limites.autenticacao-por-minuto` / `cotacoes-por-minuto` | `10` / `60` | requisições por IP a cada minuto |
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

## Outras decisões

- **Flyway com `ddl-auto: validate`**: o schema é SQL versionado e o Hibernate só confere.
- **Histórico próprio**: as APIs gratuitas não entregam histórico, então a coleta agendada cria o da aplicação (só existe o que ela já coletou).
- **Erros em `application/problem+json`** com `codigo` estável, para o cliente tratar pelo código e não pelo texto.
- **WebSocket sem STOMP**, só do servidor para o navegador: o painel só recebe. Como as conexões ficam na memória, só funciona com uma instância.
- **Front sem framework**, com token no `sessionStorage`, CSP e nenhum `innerHTML`. Nenhum armazenamento do navegador é imune a XSS, então a defesa principal é nunca tratar dado como HTML.
- **Imposto como estimativa**, com os limites declarados, em vez de fingir precisão.
