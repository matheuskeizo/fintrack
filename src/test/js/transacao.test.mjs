import assert from 'node:assert/strict';
import { test } from 'node:test';

import { lerTransacao } from '../../main/resources/static/js/transacao.js';

const HOJE = '2026-11-25';
const valida = { ticker: ' petr4 ', tipo: 'COMPRA', quantidade: '100', preco: '38,52', taxas: '4,90', data: '2026-11-20' };

test('converte os textos do formulário na transação que a API espera', () => {
  assert.deepEqual(lerTransacao(valida, HOJE), {
    transacao: { ticker: 'PETR4', tipo: 'COMPRA', quantidade: 100, preco: 38.52, taxas: 4.9, data: '2026-11-20' },
    problemas: [],
  });
});

test('taxas em branco valem zero', () => {
  assert.equal(lerTransacao({ ...valida, taxas: ' ' }, HOJE).transacao.taxas, 0);
});

test('lista todos os problemas de uma vez', () => {
  const { problemas } = lerTransacao(
    { ticker: 'X', tipo: 'COMPRA', quantidade: '1,5', preco: '0', taxas: '-1', data: '2026-11-26' }, HOJE);

  assert.equal(problemas.length, 5);
});
