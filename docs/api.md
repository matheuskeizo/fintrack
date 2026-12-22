# API

A documentação interativa fica no Swagger UI (`/swagger-ui.html`). Aqui está o resumo.

## Endpoints

| Método | Caminho | Descrição |
|--------|---------|-----------|
| POST | `/auth/register` | cadastra um usuário (nome, e-mail, senha de 8 a 72 caracteres) |
| POST | `/auth/login` | devolve um JWT `Bearer` válido por 1 hora |
| POST | `/carteira/transacoes` | registra compra ou venda, com `taxas` opcional (token) |
| PUT | `/carteira/transacoes/{id}` | corrige uma transação, sem trocar o ativo (token) |
| DELETE | `/carteira/transacoes/{id}` | exclui uma transação (token) |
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
| 404 | `TRANSACAO_NAO_ENCONTRADA` | transação inexistente ou de outro usuário |
| 409 | `EMAIL_JA_CADASTRADO` | e-mail já cadastrado |
| 422 | `HISTORICO_INSUFICIENTE` | menos de duas cotações distintas para calcular a variação |
| 422 | `VENDA_ACIMA_DA_POSICAO` | a venda passa da quantidade que o usuário tinha na data, ou a correção/exclusão deixaria uma venda sem saldo |
| 422 | `LIMITE_DE_ALERTAS_ATINGIDO` | o usuário já tem 20 alertas ativos |
| 429 | `LIMITE_DE_REQUISICOES` | muitas requisições do mesmo IP no minuto (o cabeçalho `Retry-After` diz quanto esperar) |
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
