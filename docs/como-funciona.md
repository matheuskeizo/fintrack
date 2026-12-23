# Como funciona por dentro

## Cotações

A cada 30 minutos, no horário do pregão, um job coleta o dólar e os 20 primeiros ativos cadastrados. As chamadas são uma de cada vez porque a brapi grátis só aceita assim. Se um ativo falha, os outros seguem.

Consulta de cotação passa primeiro pelo Redis (5 minutos para ações com o pregão aberto, 1 hora com ele fechado, 1 minuto para o dólar). Se o Redis cair, a aplicação continua, só que sem cache. O dólar vem da AwesomeAPI e, se ela falhar, do Banco Central.

A brapi dá 15.000 requisições por mês. A coleta gasta umas 8.000 (18 por dia × 20 ativos × 22 dias) e o gráfico do painel, até 720. O resto fica para quem visita.

## Painel e WebSocket

O gráfico usa os fechamentos dos últimos 30 dias da brapi, guardados por 12 horas. Se ela não responder, usa as cotações que a própria aplicação já coletou.

Quando a coleta traz um preço novo, o WebSocket avisa os navegadores abertos. Se a conexão cai, o navegador tenta de novo sozinho, esperando cada vez mais, até 30 segundos. O servidor manda um sinal a cada 25 segundos porque proxies derrubam conexão parada.

## Carteira

A posição não é atualizada aos poucos: a cada compra, venda, correção ou exclusão, ela é recalculada do zero com todas as transações em ordem de data. Assim dá para registrar uma compra esquecida do mês passado e o preço médio sai certo. Se alguma venda ficar sem saldo, nada é gravado e a API responde 422.

A taxa da compra entra no custo e a da venda sai do que foi recebido. Quando a posição é zerada, a última venda leva todo o custo que sobrou, para não ficar centavo perdido no arredondamento.

Duas operações ao mesmo tempo no mesmo ativo esperam uma pela outra (`SELECT ... FOR UPDATE`). Os valores em dólar usam a cotação de agora, não a do dia da compra.

## Imposto estimado

Só swing trade, mês a mês. Ações pagam 15% do lucro e são isentas se as vendas do mês somarem até R$ 20.000. FIIs pagam 20%, sem isenção. Prejuízo abate lucro futuro do mesmo tipo.

Day trade é avisado, mas não calculado. Também ficaram de fora IRRF, DARF mínimo, ETFs, BDRs, desdobramentos e bonificações. Não substitui o cálculo oficial.

## Alertas

Um job olha a cada minuto a última cotação salva no banco, então o alerta só reage depois de uma coleta. Cotação com mais de 5 dias é ignorada. Cada alerta dispara uma vez.

Antes de mandar o e-mail, o alerta é marcado como disparado no banco, para não sair duas vezes. Se o envio falhar, ele volta a ficar ativo e tenta de novo no minuto seguinte.

## Login e limite de requisições

O login devolve um JWT de 1 hora e as senhas ficam com BCrypt. A resposta é igual para e-mail que não existe e senha errada, para ninguém descobrir quem tem conta. Não tem refresh token.

Por IP, são 10 requisições por minuto no login e 60 nas cotações. A contagem fica no Redis; se ele cair, as requisições passam.

## Modelo de dados

Criado pelas migrações Flyway `V1` a `V5`; o Hibernate só confere o schema (`ddl-auto: validate`).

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

Nenhum dado da API vira HTML: a tela é montada com `createElement` e texto puro. O token fica no `sessionStorage`, que some quando a aba fecha.

As conexões do WebSocket ficam na memória, então só funciona com uma instância da API.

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
