// gráfico de linha em SVG feito à mão, sem biblioteca. A conta (calcularGrafico) é separada do desenho:
// a conta é pura e tem teste

import { elSvg } from './dom.js';
import { formatarData, formatarDataHora, formatarMoeda } from './formatacao.js';

const MARGEM = { topo: 12, direita: 16, base: 24, esquerda: 72 };

// o histórico vem do mais recente pro mais antigo; vira pontos em ordem cronológica, sem preço ou data inválidos
export function prepararPontos(itens) {
  return (itens ?? [])
    .map((item) => ({ valor: item.preco, instante: new Date(item.cotadoEm) }))
    .filter((ponto) => Number.isFinite(ponto.valor) && !Number.isNaN(ponto.instante.getTime()))
    .sort((a, b) => a.instante - b.instante);
}

// eixo x proporcional ao tempo (intervalo sem pregão vira buraco); null com menos de 2 pontos
export function calcularGrafico(pontos, { largura = 640, altura = 240 } = {}) {
  if (!Array.isArray(pontos) || pontos.length < 2) {
    return null;
  }
  const larguraUtil = largura - MARGEM.esquerda - MARGEM.direita;
  const alturaUtil = altura - MARGEM.topo - MARGEM.base;

  const valores = pontos.map((ponto) => ponto.valor);
  let minimo = Math.min(...valores);
  let maximo = Math.max(...valores);
  if (minimo === maximo) {
    // preço parado: abre uma folga para a linha ficar no meio, e não colada em cima
    const folga = Math.abs(minimo) * 0.01 || 1;
    minimo -= folga;
    maximo += folga;
  }

  const inicio = pontos[0].instante.getTime();
  const fim = pontos[pontos.length - 1].instante.getTime();
  const duracao = fim - inicio;

  const xDe = (ponto, indice) => MARGEM.esquerda
    + (duracao > 0 ? (ponto.instante.getTime() - inicio) / duracao : indice / (pontos.length - 1)) * larguraUtil;
  const yDe = (valor) => MARGEM.topo + (1 - (valor - minimo) / (maximo - minimo)) * alturaUtil;

  const posicionados = pontos.map((ponto, indice) => ({ ...ponto, x: xDe(ponto, indice), y: yDe(ponto.valor) }));
  const linha = posicionados.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
  const base = (MARGEM.topo + alturaUtil).toFixed(1);
  const ultimo = posicionados[posicionados.length - 1];
  const area = `${linha} L${ultimo.x.toFixed(1)} ${base} L${posicionados[0].x.toFixed(1)} ${base} Z`;

  const marcas = [0, 0.5, 1].map((fracao) => {
    const valor = minimo + (maximo - minimo) * fracao;
    return { valor, y: yDe(valor) };
  });

  return {
    largura, altura, minimo, maximo, linha, area, marcas, pontos: posicionados,
    inicio: pontos[0].instante, fim: pontos[pontos.length - 1].instante,
    areaUtil: { esquerda: MARGEM.esquerda, direita: largura - MARGEM.direita, base: MARGEM.topo + alturaUtil },
  };
}

// descricao é lida por leitores de tela
export function renderizarGrafico(dados, descricao) {
  const svg = elSvg('svg', {
    class: 'grafico',
    viewBox: `0 0 ${dados.largura} ${dados.altura}`,
    role: 'img',
    'aria-label': descricao,
  }, elSvg('title', { texto: descricao }));

  for (const marca of dados.marcas) {
    svg.append(
      elSvg('line', {
        class: 'grafico-grade', x1: dados.areaUtil.esquerda, x2: dados.areaUtil.direita, y1: marca.y.toFixed(1), y2: marca.y.toFixed(1),
      }),
      elSvg('text', {
        class: 'grafico-rotulo', x: dados.areaUtil.esquerda - 8, y: (marca.y + 4).toFixed(1), 'text-anchor': 'end',
        texto: formatarMoeda(marca.valor),
      }),
    );
  }

  svg.append(
    elSvg('path', { class: 'grafico-area', d: dados.area }),
    elSvg('path', { class: 'grafico-linha', d: dados.linha }),
    elSvg('text', {
      class: 'grafico-rotulo', x: dados.areaUtil.esquerda, y: dados.altura - 6, 'text-anchor': 'start',
      texto: formatarDataHora(dados.inicio).slice(0, 10),
    }),
    elSvg('text', {
      class: 'grafico-rotulo', x: dados.areaUtil.direita, y: dados.altura - 6, 'text-anchor': 'end',
      texto: formatarDataHora(dados.fim).slice(0, 10),
    }),
  );

  // um círculo por cotação: o "title" vira a dica ao passar o mouse
  for (const ponto of dados.pontos) {
    svg.append(elSvg('circle', { class: 'grafico-ponto', cx: ponto.x.toFixed(1), cy: ponto.y.toFixed(1), r: 3 },
      elSvg('title', { texto: `${formatarDataHora(ponto.instante)}: ${formatarMoeda(ponto.valor)}` })));
  }
  return svg;
}

const SPARKLINE_PADRAO = { largura: 280, altura: 84, margem: 6 };

// sparkline: eixo por pregão (não por tempo), pra fim de semana e feriado não abrirem buraco;
// null com menos de 2 pontos válidos
export function calcularSparkline(serie, { largura = SPARKLINE_PADRAO.largura, altura = SPARKLINE_PADRAO.altura, margem = SPARKLINE_PADRAO.margem } = {}) {
  const validos = (Array.isArray(serie) ? serie : [])
    .filter((ponto) => typeof ponto?.data === 'string' && Number.isFinite(ponto.fechamento))
    .sort((a, b) => (a.data < b.data ? -1 : a.data > b.data ? 1 : 0));
  if (validos.length < 2) {
    return null;
  }

  const valores = validos.map((ponto) => ponto.fechamento);
  let minimo = Math.min(...valores);
  let maximo = Math.max(...valores);
  if (minimo === maximo) {
    const folga = Math.abs(minimo) * 0.01 || 1;
    minimo -= folga;
    maximo += folga;
  }

  const passo = (largura - 2 * margem) / (validos.length - 1);
  const alturaUtil = altura - 2 * margem;
  const pontos = validos.map((ponto, indice) => ({
    data: ponto.data,
    valor: ponto.fechamento,
    x: margem + indice * passo,
    y: margem + (1 - (ponto.fechamento - minimo) / (maximo - minimo)) * alturaUtil,
  }));

  const linha = pontos.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
  const base = (margem + alturaUtil).toFixed(1);
  const ultimo = pontos[pontos.length - 1];
  const area = `${linha} L${ultimo.x.toFixed(1)} ${base} L${pontos[0].x.toFixed(1)} ${base} Z`;

  return { largura, altura, minimo, maximo, linha, area, pontos, ultimo };
}

// a cor nunca é a única pista: o cartão também mostra ▲/▼ e o percentual
export function renderizarSparkline(dados, descricao, sentido = 'neutro') {
  const svg = elSvg('svg', {
    class: `sparkline sentido-${sentido}`,
    viewBox: `0 0 ${dados.largura} ${dados.altura}`,
    role: 'img',
    'aria-label': descricao,
  }, elSvg('title', { texto: descricao }));

  svg.append(
    elSvg('path', { class: 'sparkline-area', d: dados.area }),
    elSvg('path', { class: 'sparkline-linha', d: dados.linha }),
    elSvg('circle', { class: 'sparkline-ultimo', cx: dados.ultimo.x.toFixed(1), cy: dados.ultimo.y.toFixed(1), r: 3.5 }),
  );

  // alvos invisíveis para a dica ao passar o mouse: "25/11/2026: R$ 40,00"
  for (const ponto of dados.pontos) {
    svg.append(elSvg('circle', { class: 'sparkline-ponto', cx: ponto.x.toFixed(1), cy: ponto.y.toFixed(1), r: 5 },
      elSvg('title', { texto: `${formatarData(ponto.data)}: ${formatarMoeda(ponto.valor)}` })));
  }
  return svg;
}
