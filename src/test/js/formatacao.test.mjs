import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  contar, converterDecimalNaoNegativo, converterDecimalPositivo, converterInteiroPositivo, formatarData, formatarDataHora,
  formatarMes, formatarMoeda, formatarNumero, formatarPercentual, formatarVolume, hojeEmSaoPaulo, nomeDoTipo,
  normalizarTicker, sentidoDaVariacao, tickerValido, TRACO,
} from '../../main/resources/static/js/formatacao.js';

// O Intl usa espaço "inquebrável" entre o R$ e o número; trocamos por espaço comum para comparar.
const simples = (texto) => texto.replace(/[  ]/g, ' ');

test('formata dinheiro em reais, dólares e com 4 casas', () => {
  assert.equal(simples(formatarMoeda(1234.5)), 'R$ 1.234,50');
  assert.equal(simples(formatarMoeda(1050, 'USD')), 'US$ 1.050,00');
  assert.equal(simples(formatarMoeda(5.1234, 'BRL', { casas: 4 })), 'R$ 5,1234');
  assert.equal(simples(formatarMoeda(0)), 'R$ 0,00');
});

test('dinheiro negativo mantém o sinal, e zero arredondado não vira "-0"', () => {
  assert.match(simples(formatarMoeda(-3.2)), /^-R\$ 3,20$/);
  assert.equal(simples(formatarMoeda(-0.001)), 'R$ 0,00');
});

test('valor ausente ou inválido vira traço', () => {
  for (const valor of [null, undefined, NaN, Infinity, '12']) {
    assert.equal(formatarMoeda(valor), TRACO);
    assert.equal(formatarNumero(valor), TRACO);
    assert.equal(formatarPercentual(valor), TRACO);
    assert.equal(formatarVolume(valor), TRACO);
  }
});

test('formata percentual com vírgula e sinal opcional', () => {
  assert.equal(formatarPercentual(14.2857), '14,29%');
  assert.equal(formatarPercentual(14.2857, { sinal: true }), '+14,29%');
  assert.equal(formatarPercentual(-3.2), '-3,20%');
  assert.equal(formatarPercentual(-3.2, { sinal: true }), '-3,20%');
  assert.equal(formatarPercentual(0, { sinal: true }), '0,00%');
  assert.equal(formatarPercentual(-0.001), '0,00%');
});

test('formata números e volume com separador de milhar brasileiro', () => {
  assert.equal(formatarNumero(1234.5), '1.234,50');
  assert.equal(formatarNumero(150, 0), '150');
  assert.equal(formatarVolume(1234567), '1.234.567');
});

test('mostra data e hora no horário de Brasília', () => {
  assert.equal(formatarDataHora('2026-11-25T17:30:00Z'), '25/11/2026 14:30');
  assert.equal(formatarDataHora('2026-11-25T03:00:00Z'), '25/11/2026 00:00');
  assert.equal(formatarDataHora('2026-11-25T02:59:00Z'), '24/11/2026 23:59');
  assert.equal(formatarDataHora('2026-11-25T17:30:00-03:00'), '25/11/2026 17:30');
});

test('data ou hora inválida vira traço', () => {
  assert.equal(formatarDataHora('ontem'), TRACO);
  assert.equal(formatarDataHora(null), TRACO);
  assert.equal(formatarDataHora(undefined), TRACO);
});

test('data sem hora não "anda" um dia por causa do fuso', () => {
  assert.equal(formatarData('2026-11-20'), '20/11/2026');
  assert.equal(formatarData('2026-01-01'), '01/01/2026');
  assert.equal(formatarData('20/11/2026'), TRACO);
  assert.equal(formatarData(null), TRACO);
});

test('"hoje" é calculado no horário de Brasília, não em UTC', () => {
  assert.equal(hojeEmSaoPaulo(new Date('2026-11-26T01:30:00Z')), '2026-11-25');
  assert.equal(hojeEmSaoPaulo(new Date('2026-11-25T03:00:00Z')), '2026-11-25');
  assert.equal(hojeEmSaoPaulo(new Date('2026-11-25T02:59:00Z')), '2026-11-24');
});

test('lê decimais digitados em português', () => {
  assert.equal(converterDecimalPositivo('38,50'), 38.5);
  assert.equal(converterDecimalPositivo('38.5'), 38.5);
  assert.equal(converterDecimalPositivo('  12  '), 12);
  assert.equal(converterDecimalPositivo('0,0001'), 0.0001);
  assert.equal(converterDecimalPositivo('999999999'), 999999999);
});

test('recusa decimais inválidos, zero, negativos e com precisão demais', () => {
  for (const texto of ['0', '0,00', '-1', '', '   ', 'abc', '1.234,56', '1,2,3', '1,23456', '1234567890', '1e5', '+5', null, undefined]) {
    assert.equal(converterDecimalPositivo(texto), null, `deveria recusar ${JSON.stringify(texto)}`);
  }
});

test('lê quantidades inteiras positivas', () => {
  assert.equal(converterInteiroPositivo('100'), 100);
  assert.equal(converterInteiroPositivo(' 7 '), 7);
  assert.equal(converterInteiroPositivo('1000000000'), 1_000_000_000);
  for (const texto of ['0', '-3', '1,5', '1.5', 'dez', '', '1000000001', null]) {
    assert.equal(converterInteiroPositivo(texto), null, `deveria recusar ${JSON.stringify(texto)}`);
  }
});

test('normaliza e valida o ticker no mesmo formato da API', () => {
  assert.equal(normalizarTicker('  petr4 '), 'PETR4');
  for (const bom of ['PETR4', 'VALE3', 'HGLG11', 'BOVA11', 'ITUB4']) {
    assert.equal(tickerValido(bom), true, bom);
  }
  for (const ruim of ['petr4', 'PETR', 'PETR444', 'USDBRL', '1ETR4', 'PE-R4', '', 'A1B3']) {
    assert.equal(tickerValido(ruim), false, ruim);
  }
});

test('classifica o sentido da variação', () => {
  assert.equal(sentidoDaVariacao(1.2), 'positivo');
  assert.equal(sentidoDaVariacao(-0.5), 'negativo');
  assert.equal(sentidoDaVariacao(0), 'neutro');
  assert.equal(sentidoDaVariacao(null), 'neutro');
  assert.equal(sentidoDaVariacao(NaN), 'neutro');
});

test('lê decimais que podem ser zero (taxas) e recusa o resto', () => {
  assert.equal(converterDecimalNaoNegativo('0'), 0);
  assert.equal(converterDecimalNaoNegativo('0,00'), 0);
  assert.equal(converterDecimalNaoNegativo('4,90'), 4.9);
  assert.equal(converterDecimalNaoNegativo(' 12.5 '), 12.5);
  for (const texto of ['', '   ', '-1', 'abc', '1.234,56', '1,23456', '1e5', '+5', null, undefined]) {
    assert.equal(converterDecimalNaoNegativo(texto), null, `deveria recusar ${JSON.stringify(texto)}`);
  }
});

test('escreve o mês por extenso, com os nomes fixos no código', () => {
  assert.equal(formatarMes('2026-01'), 'janeiro de 2026');
  assert.equal(formatarMes('2026-03'), 'março de 2026');
  assert.equal(formatarMes('2025-12'), 'dezembro de 2025');
  for (const invalido of ['2026-00', '2026-13', '2026', '26-11', '2026-11-05', '', null, undefined]) {
    assert.equal(formatarMes(invalido), TRACO, `deveria recusar ${JSON.stringify(invalido)}`);
  }
});

test('mostra o tipo do ativo em português, sem mexer em tipo desconhecido', () => {
  assert.equal(nomeDoTipo('ACAO'), 'Ação');
  assert.equal(nomeDoTipo('FII'), 'FII');
  assert.equal(nomeDoTipo('MOEDA'), 'Moeda');
  assert.equal(nomeDoTipo('ETF'), 'ETF');
});

test('conta no singular e no plural', () => {
  assert.equal(contar(0, 'venda'), '0 vendas');
  assert.equal(contar(1, 'venda'), '1 venda');
  assert.equal(contar(1200, 'venda'), '1.200 vendas');
  assert.equal(contar(2, 'posição', 'posições'), '2 posições');
});
