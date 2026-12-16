import assert from 'node:assert/strict';
import { test } from 'node:test';

import { calcularGrafico, calcularSparkline, prepararPontos } from '../../main/resources/static/js/grafico.js';

// Medidas do gráfico padrão (640 x 240): área útil vai de x=72 a x=624 e de y=12 (topo) a y=216 (base).
const X_ESQUERDA = 72;
const X_DIREITA = 624;
const Y_TOPO = 12;
const Y_BASE = 216;

const ponto = (valor, isoOuData) => ({ valor, instante: new Date(isoOuData) });

test('ordena o histórico do mais antigo para o mais novo (a API devolve o contrário)', () => {
  const pontos = prepararPontos([
    { preco: 40, cotadoEm: '2026-11-03T13:00:00Z' },
    { preco: 39, cotadoEm: '2026-11-02T13:00:00Z' },
    { preco: 38, cotadoEm: '2026-11-01T13:00:00Z' },
  ]);

  assert.deepEqual(pontos.map((p) => p.valor), [38, 39, 40]);
});

test('descarta itens sem preço ou com data inválida', () => {
  const pontos = prepararPontos([
    { preco: 40, cotadoEm: '2026-11-03T13:00:00Z' },
    { preco: null, cotadoEm: '2026-11-02T13:00:00Z' },
    { preco: 39, cotadoEm: 'não é data' },
    { preco: 'abc', cotadoEm: '2026-11-01T13:00:00Z' },
  ]);

  assert.equal(pontos.length, 1);
  assert.equal(pontos[0].valor, 40);
});

test('lista ausente vira lista vazia', () => {
  assert.deepEqual(prepararPontos(undefined), []);
  assert.deepEqual(prepararPontos(null), []);
});

test('não há gráfico com menos de 2 pontos', () => {
  assert.equal(calcularGrafico([]), null);
  assert.equal(calcularGrafico([ponto(10, '2026-11-01T13:00:00Z')]), null);
  assert.equal(calcularGrafico(undefined), null);
});

test('o maior preço fica no topo e o menor na base (eixo y invertido)', () => {
  const dados = calcularGrafico([
    ponto(30, '2026-11-01T13:00:00Z'), ponto(50, '2026-11-02T13:00:00Z'), ponto(40, '2026-11-03T13:00:00Z'),
  ]);

  assert.equal(dados.minimo, 30);
  assert.equal(dados.maximo, 50);
  assert.equal(dados.pontos[0].y, Y_BASE);
  assert.equal(dados.pontos[1].y, Y_TOPO);
  assert.equal(dados.pontos[2].y, (Y_TOPO + Y_BASE) / 2);
});

test('o eixo x é proporcional ao tempo: um intervalo longo sem cotação aparece como espaço', () => {
  const dados = calcularGrafico([
    ponto(10, '2026-11-01T00:00:00Z'), ponto(11, '2026-11-02T00:00:00Z'), ponto(12, '2026-11-11T00:00:00Z'),
  ]);

  assert.equal(dados.pontos[0].x, X_ESQUERDA);
  assert.equal(dados.pontos[2].x, X_DIREITA);
  assert.ok(Math.abs(dados.pontos[1].x - (X_ESQUERDA + (X_DIREITA - X_ESQUERDA) / 10)) < 1e-9);
});

test('pontos no mesmo instante são espalhados pelo índice, sem dividir por zero', () => {
  const dados = calcularGrafico([ponto(10, '2026-11-01T00:00:00Z'), ponto(12, '2026-11-01T00:00:00Z')]);

  assert.equal(dados.pontos[0].x, X_ESQUERDA);
  assert.equal(dados.pontos[1].x, X_DIREITA);
  assert.ok(Number.isFinite(dados.pontos[1].y));
});

test('preço parado abre uma folga e a linha fica no meio', () => {
  const dados = calcularGrafico([ponto(40, '2026-11-01T00:00:00Z'), ponto(40, '2026-11-02T00:00:00Z')]);

  assert.ok(dados.minimo < 40 && dados.maximo > 40);
  assert.equal(dados.pontos[0].y, (Y_TOPO + Y_BASE) / 2);
  assert.equal(dados.pontos[1].y, (Y_TOPO + Y_BASE) / 2);
});

test('preço parado em zero também não quebra', () => {
  const dados = calcularGrafico([ponto(0, '2026-11-01T00:00:00Z'), ponto(0, '2026-11-02T00:00:00Z')]);

  assert.ok(dados.minimo < dados.maximo);
  assert.ok(Number.isFinite(dados.pontos[0].y));
});

test('gera a linha e a área fechada para o desenho', () => {
  const dados = calcularGrafico([ponto(10, '2026-11-01T00:00:00Z'), ponto(20, '2026-11-02T00:00:00Z')]);

  assert.match(dados.linha, /^M72\.0 216\.0 L624\.0 12\.0$/);
  assert.ok(dados.area.startsWith(dados.linha));
  assert.ok(dados.area.endsWith('Z'));
  assert.equal(dados.marcas.length, 3);
  assert.equal(dados.marcas[0].valor, dados.minimo);
  assert.equal(dados.marcas[2].valor, dados.maximo);
});

const fechamento = (data, valor) => ({ data, fechamento: valor });

test('sparkline: o menor fechamento fica embaixo e o maior em cima, com um ponto por pregão', () => {
  const dados = calcularSparkline([
    fechamento('2026-11-24', 40),
    fechamento('2026-11-25', 38),
    fechamento('2026-11-26', 39),
  ]);

  assert.equal(dados.minimo, 38);
  assert.equal(dados.maximo, 40);
  assert.deepEqual(dados.pontos.map((p) => [p.x, p.y]), [[6, 6], [140, 78], [274, 42]]);
  assert.equal(dados.ultimo, dados.pontos[2]);
  assert.equal(dados.linha, 'M6.0 6.0 L140.0 78.0 L274.0 42.0');
  assert.ok(dados.area.startsWith(dados.linha));
  assert.ok(dados.area.endsWith('Z'));
});

test('sparkline: o eixo é por pregão, então um fim de semana não abre buraco', () => {
  const dados = calcularSparkline([
    fechamento('2026-11-20', 10), // sexta
    fechamento('2026-11-23', 11), // segunda
    fechamento('2026-11-24', 12),
  ]);

  assert.deepEqual(dados.pontos.map((p) => p.x), [6, 140, 274]);
});

test('sparkline: ordena por data, mesmo que a série venha embaralhada', () => {
  const dados = calcularSparkline([
    fechamento('2026-11-26', 3),
    fechamento('2026-11-24', 1),
    fechamento('2026-11-25', 2),
  ]);

  assert.deepEqual(dados.pontos.map((p) => p.data), ['2026-11-24', '2026-11-25', '2026-11-26']);
});

test('sparkline: precisa de pelo menos 2 pontos válidos', () => {
  assert.equal(calcularSparkline(undefined), null);
  assert.equal(calcularSparkline([]), null);
  assert.equal(calcularSparkline([fechamento('2026-11-24', 10)]), null);
  assert.equal(calcularSparkline([fechamento('2026-11-24', 10), fechamento('2026-11-25', null)]), null);
  assert.equal(calcularSparkline([fechamento('2026-11-24', 10), { data: 20261125, fechamento: 11 }]), null);
});

test('sparkline: ignora pontos inválidos e desenha o resto', () => {
  const dados = calcularSparkline([
    fechamento('2026-11-24', 10),
    fechamento('2026-11-25', 'abc'),
    fechamento('2026-11-26', 12),
  ]);

  assert.equal(dados.pontos.length, 2);
});

test('sparkline: preço parado fica no meio da altura', () => {
  const dados = calcularSparkline([fechamento('2026-11-24', 40), fechamento('2026-11-25', 40)]);

  assert.ok(dados.minimo < 40 && dados.maximo > 40);
  assert.equal(dados.pontos[0].y, 42);
  assert.equal(dados.pontos[1].y, 42);
});

test('sparkline: aceita outro tamanho', () => {
  const dados = calcularSparkline(
    [fechamento('2026-11-24', 1), fechamento('2026-11-25', 2)],
    { largura: 100, altura: 50, margem: 10 });

  assert.deepEqual(dados.pontos.map((p) => [p.x, p.y]), [[10, 40], [90, 10]]);
});
