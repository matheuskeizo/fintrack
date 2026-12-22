import assert from 'node:assert/strict';
import { test } from 'node:test';

import { criarApi, descreverErro, ErroDaApi, SEM_CONEXAO, SESSAO_EXPIRADA } from '../../main/resources/static/js/api.js';
import { criarSessao } from '../../main/resources/static/js/sessao.js';

const AGORA = Date.parse('2026-11-25T12:00:00Z');
const TOKEN = (() => {
  const parte = (objeto) => Buffer.from(JSON.stringify(objeto)).toString('base64url');
  return `${parte({ alg: 'HS256' })}.${parte({ sub: '7', exp: Math.floor(AGORA / 1000) + 3600 })}.assinatura`;
})();

const json = (corpo, status = 200, tipo = 'application/json') =>
  new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': tipo } });

// monta a API com um fetch falso que devolve as respostas na ordem e registra as chamadas
function montar(...respostas) {
  const chamadas = [];
  const fila = [...respostas];
  const buscar = async (url, opcoes) => {
    chamadas.push({ url, opcoes });
    const proxima = fila.shift();
    if (proxima instanceof Error) {
      throw proxima;
    }
    return proxima ?? json({});
  };
  const sessao = criarSessao({ agora: () => AGORA });
  const eventos = { expirou: 0 };
  const api = criarApi({ sessao, buscar, aoSessaoExpirar: () => { eventos.expirou += 1; } });
  return { api, sessao, chamadas, eventos };
}

test('consulta cotação sem token e codifica o ticker na URL', async () => {
  const { api, chamadas } = montar(json({ ticker: 'PETR4' }));

  const cotacao = await api.cotacao('PETR4');

  assert.equal(cotacao.ticker, 'PETR4');
  assert.equal(chamadas[0].url, '/cotacoes/PETR4');
  assert.equal(chamadas[0].opcoes.method, 'GET');
  assert.equal(chamadas[0].opcoes.headers.Authorization, undefined);
  assert.match(chamadas[0].opcoes.headers.Accept, /application\/json/);
  assert.match(chamadas[0].opcoes.headers.Accept, /application\/problem\+json/);
});

test('um ticker estranho não escapa do caminho da URL', async () => {
  const { api, chamadas } = montar(json({}));

  await api.cotacao('../carteira?x=1');

  assert.equal(chamadas[0].url, '/cotacoes/..%2Fcarteira%3Fx%3D1');
});

test('monta a query string só com os parâmetros informados', async () => {
  const { api, chamadas } = montar(json({}), json({}), json({}));

  await api.historico('PETR4', { tamanho: 100 });
  await api.historico('PETR4', { de: '2026-11-01', ate: '2026-11-20', pagina: 0, tamanho: 50 });
  await api.variacao('PETR4', '7d');

  assert.equal(chamadas[0].url, '/cotacoes/PETR4/historico?tamanho=100');
  assert.equal(chamadas[1].url, '/cotacoes/PETR4/historico?de=2026-11-01&ate=2026-11-20&pagina=0&tamanho=50');
  assert.equal(chamadas[2].url, '/cotacoes/PETR4/variacao?periodo=7d');
});

test('login guarda o token na sessão e não manda Authorization', async () => {
  const { api, sessao, chamadas } = montar(json({ token: TOKEN, tipo: 'Bearer', expiraEmSegundos: 3600 }));

  await api.entrar({ email: 'a@b.com', senha: 'senha-forte-123' });

  assert.equal(sessao.token(), TOKEN);
  assert.equal(chamadas[0].url, '/auth/login');
  assert.equal(chamadas[0].opcoes.method, 'POST');
  assert.equal(chamadas[0].opcoes.headers['Content-Type'], 'application/json');
  assert.equal(chamadas[0].opcoes.headers.Authorization, undefined);
  assert.deepEqual(JSON.parse(chamadas[0].opcoes.body), { email: 'a@b.com', senha: 'senha-forte-123' });
});

test('rotas protegidas mandam o token no cabeçalho Authorization', async () => {
  const { api, sessao, chamadas } = montar(json({ conteudo: [] }), json({}), json({ id: 1 }, 201));
  sessao.iniciar(TOKEN);

  await api.carteira({ pagina: 0, tamanho: 20 });
  await api.resumo();
  await api.criarAlerta({ ticker: 'PETR4', condicao: 'ACIMA', valorAlvo: 38 });

  for (const chamada of chamadas) {
    assert.equal(chamada.opcoes.headers.Authorization, `Bearer ${TOKEN}`);
  }
  assert.equal(chamadas[0].url, '/carteira?pagina=0&tamanho=20');
  assert.equal(chamadas[2].url, '/alertas');
  assert.deepEqual(JSON.parse(chamadas[2].opcoes.body), { ticker: 'PETR4', condicao: 'ACIMA', valorAlvo: 38 });
});

test('sem token, a rota protegida nem chama o servidor e avisa que a sessão expirou', async () => {
  const { api, chamadas, eventos } = montar();

  await assert.rejects(api.resumo(), (erro) => {
    assert.ok(erro instanceof ErroDaApi);
    assert.equal(erro.codigo, SESSAO_EXPIRADA);
    return true;
  });

  assert.equal(chamadas.length, 0);
  assert.equal(eventos.expirou, 1);
});

test('401 numa rota protegida encerra a sessão e avisa o app', async () => {
  const { api, sessao, eventos } = montar(json({ codigo: 'NAO_AUTENTICADO', detail: 'x' }, 401, 'application/problem+json'));
  sessao.iniciar(TOKEN);

  await assert.rejects(api.carteira(), (erro) => erro.codigo === SESSAO_EXPIRADA);

  assert.equal(sessao.ativa(), false);
  assert.equal(eventos.expirou, 1);
});

test('401 no login (senha errada) mostra a mensagem do servidor e NÃO conta como sessão expirada', async () => {
  const { api, sessao, eventos } = montar(json(
    { codigo: 'CREDENCIAIS_INVALIDAS', detail: 'E-mail ou senha inválidos.' }, 401, 'application/problem+json'));

  await assert.rejects(api.entrar({ email: 'a@b.com', senha: 'errada-123' }), (erro) => {
    assert.equal(erro.codigo, 'CREDENCIAIS_INVALIDAS');
    assert.equal(erro.status, 401);
    assert.equal(erro.message, 'E-mail ou senha inválidos.');
    return true;
  });

  assert.equal(eventos.expirou, 0);
  assert.equal(sessao.ativa(), false);
});

test('erros de validação viram uma lista "campo: mensagem"', async () => {
  const { api } = montar(json({
    codigo: 'DADOS_INVALIDOS',
    detail: 'Há campos inválidos.',
    erros: [{ campo: 'email', mensagem: 'deve ser um e-mail válido' }, { campo: 'senha', mensagem: 'mínimo de 8 caracteres' }],
  }, 400, 'application/problem+json'));

  await assert.rejects(api.registrar({ nome: 'A', email: 'x', senha: '1' }), (erro) => {
    assert.equal(erro.codigo, 'DADOS_INVALIDOS');
    assert.deepEqual(erro.linhas, ['email: deve ser um e-mail válido', 'senha: mínimo de 8 caracteres']);
    assert.deepEqual(descreverErro(erro), { texto: 'Há campos inválidos.', linhas: erro.linhas });
    return true;
  });
});

test('o código de erro da API chega intacto (o front decide o que fazer com ele)', async () => {
  const { api } = montar(json({ codigo: 'HISTORICO_INSUFICIENTE', detail: 'Sem cotações suficientes.' }, 422, 'application/problem+json'));

  await assert.rejects(api.variacao('PETR4', '7d'), (erro) => erro.codigo === 'HISTORICO_INSUFICIENTE' && erro.status === 422);
});

test('resposta 204 (remover alerta) devolve null', async () => {
  const { api, sessao, chamadas } = montar(new Response(null, { status: 204 }));
  sessao.iniciar(TOKEN);

  const resultado = await api.removerAlerta(5);

  assert.equal(resultado, null);
  assert.equal(chamadas[0].url, '/alertas/5');
  assert.equal(chamadas[0].opcoes.method, 'DELETE');
});

test('falha de conexão vira um erro amigável', async () => {
  const { api } = montar(new TypeError('Failed to fetch'));

  await assert.rejects(api.dolar(), (erro) => {
    assert.equal(erro.codigo, SEM_CONEXAO);
    assert.equal(erro.status, 0);
    assert.match(erro.message, /API está no ar/);
    return true;
  });
});

test('erro sem corpo JSON (ex.: página de erro do servidor) usa a mensagem padrão do status', async () => {
  const { api } = montar(new Response('<html>Bad gateway</html>', { status: 503 }));

  await assert.rejects(api.dolar(), (erro) => {
    assert.equal(erro.status, 503);
    assert.equal(erro.codigo, 'HTTP_503');
    assert.match(erro.message, /indisponível/);
    return true;
  });
});

test('descreverErro não vaza detalhes de erros que não são da API', () => {
  assert.deepEqual(descreverErro(new Error('segredo interno')), { texto: 'Algo deu errado. Tente de novo.', linhas: [] });
  assert.deepEqual(descreverErro(undefined), { texto: 'Algo deu errado. Tente de novo.', linhas: [] });
});

test('histórico de transações manda o token e só os filtros informados', async () => {
  const { api, sessao, chamadas } = montar(json({}), json({}), json({}));
  sessao.iniciar(TOKEN);

  await api.transacoes();
  await api.transacoes({ ticker: 'PETR4', tipo: 'VENDA', de: '2026-11-01', ate: '2026-11-30', pagina: 1, tamanho: 20 });
  await api.transacoes({ ticker: '', tipo: '', de: '', ate: '', pagina: 0, tamanho: 20 });

  assert.equal(chamadas[0].url, '/carteira/transacoes');
  assert.equal(chamadas[1].url, '/carteira/transacoes?ticker=PETR4&tipo=VENDA&de=2026-11-01&ate=2026-11-30&pagina=1&tamanho=20');
  assert.equal(chamadas[2].url, '/carteira/transacoes?pagina=0&tamanho=20');
  for (const chamada of chamadas) {
    assert.equal(chamada.opcoes.method, 'GET');
    assert.equal(chamada.opcoes.headers.Authorization, `Bearer ${TOKEN}`);
  }
});

test('imposto estimado manda o ano e o token', async () => {
  const { api, sessao, chamadas } = montar(json({}), json({}));
  sessao.iniciar(TOKEN);

  await api.impostos({ ano: 2025 });
  await api.impostos();

  assert.equal(chamadas[0].url, '/carteira/impostos?ano=2025');
  assert.equal(chamadas[1].url, '/carteira/impostos');
  assert.equal(chamadas[0].opcoes.headers.Authorization, `Bearer ${TOKEN}`);
});

test('histórico e imposto sem login nem chamam o servidor', async () => {
  const { api, chamadas, eventos } = montar();

  await assert.rejects(api.transacoes(), (erro) => erro.codigo === SESSAO_EXPIRADA);
  await assert.rejects(api.impostos({ ano: 2026 }), (erro) => erro.codigo === SESSAO_EXPIRADA);

  assert.equal(chamadas.length, 0);
  assert.equal(eventos.expirou, 2);
});

test('a transação com taxas vai para a API como número', async () => {
  const { api, sessao, chamadas } = montar(json({ id: 1 }, 201));
  sessao.iniciar(TOKEN);

  await api.registrarTransacao({ ticker: 'PETR4', tipo: 'COMPRA', quantidade: 100, preco: 38.5, taxas: 4.9, data: '2026-11-20' });

  assert.deepEqual(JSON.parse(chamadas[0].opcoes.body),
    { ticker: 'PETR4', tipo: 'COMPRA', quantidade: 100, preco: 38.5, taxas: 4.9, data: '2026-11-20' });
});

test('o painel de ativos é público: não envia token', async () => {
  const { api, chamadas } = montar(json({ aviso: 'x', ativos: [] }));

  const painel = await api.painel();

  assert.deepEqual(painel.ativos, []);
  assert.equal(chamadas[0].url, '/cotacoes/painel');
  assert.equal(chamadas[0].opcoes.method, 'GET');
  assert.equal(chamadas[0].opcoes.headers.Authorization, undefined);
});

test('corrige e exclui transação com token, pelo id', async () => {
  const { api, sessao, chamadas } = montar(json({ id: 10 }), new Response(null, { status: 204 }));
  sessao.iniciar(TOKEN);

  await api.corrigirTransacao(10, { ticker: 'PETR4', quantidade: 5 });
  assert.equal(await api.excluirTransacao(10), null);

  assert.deepEqual(chamadas.map(({ url, opcoes }) => [opcoes.method, url]), [
    ['PUT', '/carteira/transacoes/10'], ['DELETE', '/carteira/transacoes/10'],
  ]);
  assert.equal(chamadas[0].opcoes.body, '{"ticker":"PETR4","quantidade":5}');
  assert.equal(chamadas[1].opcoes.headers.Authorization, `Bearer ${TOKEN}`);
});
