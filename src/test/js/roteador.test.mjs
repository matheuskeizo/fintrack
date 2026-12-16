import assert from 'node:assert/strict';
import { test } from 'node:test';

import { analisarHash, decidirRota } from '../../main/resources/static/js/roteador.js';

const ROTAS = {
  cotacoes: { protegida: false },
  carteira: { protegida: true },
  alertas: { protegida: true },
  entrar: { protegida: false, soDeslogado: true },
};

test('separa o nome da rota e o parâmetro', () => {
  assert.deepEqual(analisarHash('#/cotacoes/PETR4'), { nome: 'cotacoes', parametro: 'PETR4' });
  assert.deepEqual(analisarHash('#/carteira'), { nome: 'carteira', parametro: null });
  assert.deepEqual(analisarHash('#/Alertas'), { nome: 'alertas', parametro: null });
});

test('hash vazio ou ausente vira rota vazia', () => {
  for (const hash of ['', '#', '#/', null, undefined]) {
    assert.deepEqual(analisarHash(hash), { nome: '', parametro: null }, JSON.stringify(hash));
  }
});

test('decodifica o parâmetro e tolera "%" malformado', () => {
  assert.equal(analisarHash('#/cotacoes/a%20b').parametro, 'a b');
  assert.equal(analisarHash('#/cotacoes/%E0%A4%A').parametro, '%E0%A4%A');
});

test('rota desconhecida ou vazia vai para as cotações', () => {
  for (const nome of ['', 'admin', 'swagger-ui']) {
    assert.deepEqual(decidirRota({ nome, parametro: null }, ROTAS, false), { acao: 'redirecionar', para: 'cotacoes' });
  }
});

test('rota protegida sem login vai para o acesso, lembrando o destino', () => {
  assert.deepEqual(
    decidirRota({ nome: 'carteira', parametro: null }, ROTAS, false),
    { acao: 'redirecionar', para: 'entrar', destino: 'carteira' });
  assert.deepEqual(
    decidirRota({ nome: 'alertas', parametro: null }, ROTAS, false),
    { acao: 'redirecionar', para: 'entrar', destino: 'alertas' });
});

test('rota protegida com login é mostrada', () => {
  assert.deepEqual(
    decidirRota({ nome: 'carteira', parametro: null }, ROTAS, true),
    { acao: 'mostrar', nome: 'carteira', parametro: null });
});

test('cotações são públicas, com ou sem login', () => {
  for (const logada of [true, false]) {
    assert.deepEqual(
      decidirRota({ nome: 'cotacoes', parametro: 'PETR4' }, ROTAS, logada),
      { acao: 'mostrar', nome: 'cotacoes', parametro: 'PETR4' });
  }
});

test('quem já está logado não vê a tela de acesso', () => {
  assert.deepEqual(decidirRota({ nome: 'entrar', parametro: null }, ROTAS, true), { acao: 'redirecionar', para: 'carteira' });
  assert.deepEqual(decidirRota({ nome: 'entrar', parametro: null }, ROTAS, false), { acao: 'mostrar', nome: 'entrar', parametro: null });
});
