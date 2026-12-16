import assert from 'node:assert/strict';
import { test } from 'node:test';

import { modalidadesDoMes, situacaoDaModalidade } from '../../main/resources/static/js/imposto.js';

// O Intl usa espaço "inquebrável" entre o R$ e o número; trocamos por espaço comum para comparar.
const simples = (texto) => texto.replace(/[\u00a0\u202f]/g, ' ');

const modalidade = (campos = {}) => ({
  totalVendas: 0, lucro: 0, isento: false, limiteDeIsencao: null, aliquotaPercentual: 15,
  prejuizoCompensado: 0, baseDeCalculo: 0, imposto: 0, prejuizoAcumulado: 0, ...campos,
});

test('só as modalidades com venda no mês ganham linha', () => {
  const mes = { acoes: modalidade({ totalVendas: 1000 }), fiis: modalidade() };
  assert.deepEqual(modalidadesDoMes(mes).map((item) => item.nome), ['Ações']);

  const ambas = { acoes: modalidade({ totalVendas: 1 }), fiis: modalidade({ totalVendas: 2 }) };
  assert.deepEqual(modalidadesDoMes(ambas).map((item) => item.chave), ['acoes', 'fiis']);

  assert.deepEqual(modalidadesDoMes({ acoes: modalidade(), fiis: modalidade() }), []);
});

test('mês isento mostra o limite da isenção', () => {
  const situacao = situacaoDaModalidade(modalidade({ totalVendas: 15000, lucro: 3000, isento: true, limiteDeIsencao: 20000 }));

  assert.equal(situacao.rotulo, 'Isento');
  assert.equal(situacao.tipo, 'positivo');
  assert.equal(simples(situacao.detalhe), 'Vendas de até R$ 20.000,00 no mês.');
});

test('prejuízo fica guardado e mostra quanto já se acumulou', () => {
  const situacao = situacaoDaModalidade(modalidade({ totalVendas: 5000, lucro: -500, prejuizoAcumulado: 1500 }));

  assert.equal(situacao.rotulo, 'Prejuízo');
  assert.equal(situacao.tipo, 'negativo');
  assert.match(simples(situacao.detalhe), /R\$ 1\.500,00 no total/);
});

test('prejuízo em mês dentro do limite de isenção continua aparecendo como prejuízo, porque fica guardado', () => {
  const situacao = situacaoDaModalidade(modalidade({
    totalVendas: 700, lucro: -100, isento: true, limiteDeIsencao: 20000, prejuizoAcumulado: 100,
  }));

  assert.equal(situacao.rotulo, 'Prejuízo');
  assert.match(simples(situacao.detalhe), /R\$ 100,00 no total/);
});

test('mês sem lucro nem prejuízo é neutro', () => {
  const situacao = situacaoDaModalidade(modalidade({ totalVendas: 30000, lucro: 0 }));

  assert.deepEqual(situacao, { rotulo: 'Sem lucro', tipo: 'neutro', detalhe: null });
});

test('lucro tributado mostra a alíquota e não inventa detalhe quando não há prejuízo', () => {
  const situacao = situacaoDaModalidade(modalidade({ totalVendas: 25000, lucro: 5000, baseDeCalculo: 5000, imposto: 750 }));

  assert.deepEqual(situacao, { rotulo: 'Tributado a 15%', tipo: 'alerta', detalhe: null });
});

test('lucro abatido em parte por prejuízo antigo explica o abatimento e a sobra', () => {
  const situacao = situacaoDaModalidade(modalidade({
    totalVendas: 40000, lucro: 20000, prejuizoCompensado: 10000, baseDeCalculo: 10000, imposto: 1500, prejuizoAcumulado: 0,
  }));
  assert.equal(situacao.rotulo, 'Tributado a 15%');
  assert.match(simples(situacao.detalhe), /Abateu R\$ 10\.000,00 de prejuízo anterior; base de cálculo de R\$ 10\.000,00\./);

  const comSobra = situacaoDaModalidade(modalidade({
    totalVendas: 40000, lucro: 1000, prejuizoCompensado: 400, baseDeCalculo: 600, imposto: 90, prejuizoAcumulado: 300,
  }));
  assert.match(simples(comSobra.detalhe), /Ainda restam R\$ 300,00 de prejuízo para abater\./);
});

test('lucro totalmente abatido por prejuízo antigo fica sem imposto', () => {
  const situacao = situacaoDaModalidade(modalidade({
    totalVendas: 40000, lucro: 800, prejuizoCompensado: 800, baseDeCalculo: 0, imposto: 0, prejuizoAcumulado: 200,
  }));

  assert.equal(situacao.rotulo, 'Sem imposto');
  assert.equal(situacao.tipo, 'positivo');
  assert.match(simples(situacao.detalhe), /Todo o lucro foi abatido por prejuízo anterior \(R\$ 800,00\)\./);
});

test('FII mostra a alíquota de 20%', () => {
  const situacao = situacaoDaModalidade(modalidade({ totalVendas: 1100, lucro: 100, baseDeCalculo: 100, imposto: 20, aliquotaPercentual: 20 }));

  assert.equal(situacao.rotulo, 'Tributado a 20%');
});
