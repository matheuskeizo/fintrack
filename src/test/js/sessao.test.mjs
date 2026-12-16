import assert from 'node:assert/strict';
import { test } from 'node:test';

import { criarSessao, lerPayload } from '../../main/resources/static/js/sessao.js';

const AGORA = Date.parse('2026-11-25T12:00:00Z');
const emSegundos = (milissegundos) => Math.floor(milissegundos / 1000);

function criarJwt(payload) {
  const parte = (objeto) => Buffer.from(JSON.stringify(objeto)).toString('base64url');
  return `${parte({ alg: 'HS256' })}.${parte(payload)}.assinatura`;
}

function armazenamentoFalso() {
  const itens = new Map();
  return {
    itens,
    getItem: (chave) => (itens.has(chave) ? itens.get(chave) : null),
    setItem: (chave, valor) => itens.set(chave, String(valor)),
    removeItem: (chave) => itens.delete(chave),
  };
}

const armazenamentoQuebrado = () => {
  const falha = () => {
    throw new Error('armazenamento bloqueado');
  };
  return { getItem: falha, setItem: falha, removeItem: falha };
};

test('lê o conteúdo do JWT, inclusive com caracteres base64url', () => {
  const payload = lerPayload(criarJwt({ sub: '7', exp: 123, nome: '??>>' }));
  assert.equal(payload.sub, '7');
  assert.equal(payload.exp, 123);
  assert.equal(payload.nome, '??>>');
});

test('devolve null para token malformado', () => {
  for (const ruim of ['', 'abc', 'a.b', 'a.%%%.c', null, undefined]) {
    assert.equal(lerPayload(ruim), null, `deveria recusar ${JSON.stringify(ruim)}`);
  }
});

test('guarda o token e o devolve enquanto estiver válido', () => {
  const armazenamento = armazenamentoFalso();
  const sessao = criarSessao({ armazenamento, agora: () => AGORA });
  const token = criarJwt({ exp: emSegundos(AGORA) + 3600 });

  assert.equal(sessao.ativa(), false);
  sessao.iniciar(token);

  assert.equal(sessao.token(), token);
  assert.equal(sessao.ativa(), true);
  assert.equal(armazenamento.itens.get('fintrack.token'), token);
});

test('recupera o token guardado ao recarregar a página (nova sessão, mesmo armazenamento)', () => {
  const armazenamento = armazenamentoFalso();
  const token = criarJwt({ exp: emSegundos(AGORA) + 3600 });
  criarSessao({ armazenamento, agora: () => AGORA }).iniciar(token);

  const recarregada = criarSessao({ armazenamento, agora: () => AGORA });

  assert.equal(recarregada.token(), token);
});

test('descarta o token vencido e o remove do armazenamento', () => {
  const armazenamento = armazenamentoFalso();
  const sessao = criarSessao({ armazenamento, agora: () => AGORA });
  sessao.iniciar(criarJwt({ exp: emSegundos(AGORA) - 1 }));

  assert.equal(sessao.token(), null);
  assert.equal(sessao.ativa(), false);
  assert.equal(armazenamento.itens.size, 0);
});

test('trata como vencido o token que expira em menos de 5 segundos', () => {
  const sessao = criarSessao({ armazenamento: armazenamentoFalso(), agora: () => AGORA });
  sessao.iniciar(criarJwt({ exp: emSegundos(AGORA) + 4 }));
  assert.equal(sessao.ativa(), false);

  sessao.iniciar(criarJwt({ exp: emSegundos(AGORA) + 10 }));
  assert.equal(sessao.ativa(), true);
});

test('recusa token sem data de expiração ou ilegível', () => {
  const sessao = criarSessao({ armazenamento: armazenamentoFalso(), agora: () => AGORA });

  sessao.iniciar(criarJwt({ sub: '7' }));
  assert.equal(sessao.ativa(), false);

  sessao.iniciar('isto-nao-e-um-jwt');
  assert.equal(sessao.ativa(), false);
});

test('encerrar apaga o token da memória e do armazenamento', () => {
  const armazenamento = armazenamentoFalso();
  const sessao = criarSessao({ armazenamento, agora: () => AGORA });
  sessao.iniciar(criarJwt({ exp: emSegundos(AGORA) + 3600 }));

  sessao.encerrar();

  assert.equal(sessao.ativa(), false);
  assert.equal(armazenamento.itens.size, 0);
});

test('funciona só em memória quando não há armazenamento', () => {
  const sessao = criarSessao({ armazenamento: null, agora: () => AGORA });
  const token = criarJwt({ exp: emSegundos(AGORA) + 3600 });

  sessao.iniciar(token);
  assert.equal(sessao.token(), token);

  sessao.encerrar();
  assert.equal(sessao.token(), null);
});

test('funciona só em memória quando o navegador bloqueia o armazenamento', () => {
  const sessao = criarSessao({ armazenamento: armazenamentoQuebrado(), agora: () => AGORA });
  const token = criarJwt({ exp: emSegundos(AGORA) + 3600 });

  assert.doesNotThrow(() => sessao.iniciar(token));
  assert.equal(sessao.token(), token);
  assert.doesNotThrow(() => sessao.encerrar());
  assert.equal(sessao.token(), null);
});
