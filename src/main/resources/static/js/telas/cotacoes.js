// Tela "Cotações": dólar, consulta de um ativo, variação por período e histórico em gráfico.
// É pública: funciona sem login (a API de cotações também é pública).

import { descreverErro } from '../api.js';
import { aviso, campo, linhaDeDado, mostrarAviso, ocupar, selo, seletor, variacaoEmTexto } from '../componentes.js';
import { acrescentar, el, limpar } from '../dom.js';
import { formatarDataHora, formatarMoeda, formatarVolume, nomeDoTipo, normalizarTicker, tickerValido } from '../formatacao.js';
import { calcularGrafico, prepararPontos, renderizarGrafico } from '../grafico.js';
import { montarPainel } from './painel.js';

const PERIODOS = [['7d', '7 dias'], ['30d', '30 dias'], ['3m', '3 meses'], ['6m', '6 meses'], ['1a', '1 ano']];
const PERIODO_INICIAL = '7d';

function selosDaCotacao(cotacao) {
  const selos = [selo(nomeDoTipo(cotacao.tipo))];
  if (cotacao.desatualizada) {
    selos.push(selo('desatualizada', 'alerta'));
  }
  return selos;
}

function notaDaFonte(cotacao) {
  if (cotacao.fonte === 'bcb-ptax') {
    return 'Cotação de referência do Banco Central (PTAX): não é em tempo real.';
  }
  if (cotacao.desatualizada) {
    return 'Os provedores estão fora do ar: este é o último preço que a API tinha guardado.';
  }
  return null;
}

export function montarCotacoes({ raiz, api, parametro }) {
  let montada = true;

  const areaDolar = el('div', { classe: 'cartao' }, el('p', { classe: 'carregando', texto: 'Carregando o dólar…' }));

  async function carregarDolar() {
    try {
      const dolar = await api.dolar();
      if (!montada) {
        return;
      }
      limpar(areaDolar);
      const nota = notaDaFonte(dolar);
      acrescentar(areaDolar,
        el('div', { classe: 'cartao-topo' }, el('h3', { texto: 'Dólar comercial (USD/BRL)' }), ...selosDaCotacao(dolar)),
        el('p', { classe: 'preco-grande', texto: formatarMoeda(dolar.preco, 'BRL', { casas: 4 }) }),
        el('dl', { classe: 'dados' },
          dolar.variacaoPercentual !== null && linhaDeDado('Variação do dia', variacaoEmTexto(dolar.variacaoPercentual)),
          linhaDeDado('Cotado em', formatarDataHora(dolar.cotadoEm)),
          linhaDeDado('Fonte', dolar.fonte)),
        nota && el('p', { classe: 'nota', texto: nota }));
    } catch (erro) {
      if (!montada) {
        return;
      }
      limpar(areaDolar);
      const { texto, linhas } = descreverErro(erro);
      acrescentar(areaDolar, el('h3', { texto: 'Dólar comercial (USD/BRL)' }), aviso('erro', texto, linhas));
    }
  }

  const areaMensagem = el('div');
  const areaResultado = el('div', { 'aria-live': 'polite' });
  const campoTicker = campo({
    id: 'ticker', rotulo: 'Ticker (ex.: PETR4, VALE3, HGLG11)', maxlength: 20, autocomplete: 'off',
    autocapitalize: 'characters', spellcheck: 'false', required: true,
  });
  const botaoConsultar = el('button', { type: 'submit', classe: 'botao', texto: 'Consultar' });
  const formulario = el('form', { classe: 'formulario-linha', novalidate: true },
    campoTicker.raiz, botaoConsultar);

  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    consultar(campoTicker.entrada.value);
  });

  async function consultar(texto) {
    const simbolo = normalizarTicker(texto);
    campoTicker.entrada.value = simbolo;
    limpar(areaResultado);
    if (!tickerValido(simbolo)) {
      mostrarAviso(areaMensagem, 'erro', 'Ticker inválido. Use 4 letras/números seguidos de 1 ou 2 dígitos, como PETR4 ou HGLG11.');
      return;
    }
    mostrarAviso(areaMensagem, 'info', `Consultando ${simbolo}…`);
    ocupar(botaoConsultar, true, 'Consultando…');
    try {
      const cotacao = await api.cotacao(simbolo);
      if (!montada) {
        return;
      }
      mostrarAviso(areaMensagem, null);
      history.replaceState(null, '', `#/cotacoes/${encodeURIComponent(simbolo)}`);
      mostrarAtivo(cotacao);
    } catch (erro) {
      if (!montada) {
        return;
      }
      const { texto: mensagem, linhas } = descreverErro(erro);
      mostrarAviso(areaMensagem, 'erro', mensagem, linhas);
    } finally {
      ocupar(botaoConsultar, false);
    }
  }

  function mostrarAtivo(cotacao) {
    const nota = notaDaFonte(cotacao);
    const areaVariacao = el('div', { 'aria-live': 'polite' });
    const areaGrafico = el('div');

    const periodo = seletor({ id: 'periodo', rotulo: 'Período', opcoes: PERIODOS, selecionado: PERIODO_INICIAL });
    periodo.entrada.addEventListener('change', () => carregarVariacao(cotacao.ticker, periodo.entrada.value, areaVariacao));

    limpar(areaResultado);
    acrescentar(areaResultado,
      el('div', { classe: 'cartao' },
        el('div', { classe: 'cartao-topo' },
          el('h3', { texto: `${cotacao.ticker} · ${cotacao.nome}` }), ...selosDaCotacao(cotacao)),
        el('p', { classe: 'preco-grande', texto: formatarMoeda(cotacao.preco) }),
        el('dl', { classe: 'dados' },
          cotacao.variacaoPercentual !== null && linhaDeDado('Variação do dia', variacaoEmTexto(cotacao.variacaoPercentual)),
          cotacao.volume !== null && linhaDeDado('Volume', formatarVolume(cotacao.volume)),
          linhaDeDado('Cotado em', formatarDataHora(cotacao.cotadoEm)),
          linhaDeDado('Fonte', cotacao.fonte)),
        nota && el('p', { classe: 'nota', texto: nota })),
      el('div', { classe: 'cartao' },
        el('div', { classe: 'cartao-topo' }, el('h3', { texto: 'Variação no período' }), periodo.raiz),
        areaVariacao),
      el('div', { classe: 'cartao' },
        el('h3', { texto: 'Histórico de cotações' }),
        areaGrafico));

    carregarVariacao(cotacao.ticker, PERIODO_INICIAL, areaVariacao);
    carregarHistorico(cotacao.ticker, areaGrafico);
  }

  async function carregarVariacao(ticker, periodo, area) {
    limpar(area);
    acrescentar(area, el('p', { classe: 'carregando', texto: 'Calculando…' }));
    try {
      const variacao = await api.variacao(ticker, periodo);
      if (!montada) {
        return;
      }
      limpar(area);
      acrescentar(area,
        el('p', { classe: 'variacao-resumo' },
          `De ${formatarMoeda(variacao.precoInicial)} para ${formatarMoeda(variacao.precoFinal)}: `,
          variacaoEmTexto(variacao.variacaoPercentual),
          ` (${formatarMoeda(variacao.variacaoAbsoluta)})`),
        !variacao.periodoCompleto && aviso('info',
          `O histórico ainda não cobre o período inteiro: o cálculo parte da cotação mais antiga disponível (${formatarDataHora(variacao.inicioEm)}).`));
    } catch (erro) {
      if (!montada) {
        return;
      }
      limpar(area);
      const { texto, linhas } = descreverErro(erro);
      // HISTORICO_INSUFICIENTE não é falha: só significa que a API ainda não coletou cotações suficientes
      acrescentar(area, aviso(erro.codigo === 'HISTORICO_INSUFICIENTE' ? 'info' : 'erro', texto, linhas));
    }
  }

  async function carregarHistorico(ticker, area) {
    acrescentar(area, el('p', { classe: 'carregando', texto: 'Carregando o histórico…' }));
    try {
      const pagina = await api.historico(ticker, { tamanho: 100 });
      if (!montada) {
        return;
      }
      limpar(area);
      // Desenha o SVG na largura real do cartão (1 unidade = 1 pixel), para o texto não encolher no celular.
      const largura = Math.max(300, Math.min(720, Math.round(area.clientWidth)));
      const dados = calcularGrafico(prepararPontos(pagina.conteudo), { largura, altura: largura < 480 ? 210 : 240 });
      if (!dados) {
        acrescentar(area, aviso('info',
          'Ainda não há cotações suficientes guardadas para desenhar o gráfico. A coleta automática roda a cada 30 minutos, no horário do pregão.'));
        return;
      }
      const quantidade = dados.pontos.length;
      const legenda = pagina.totalElementos > quantidade
        ? `Mostrando as ${quantidade} cotações mais recentes dos últimos 30 dias (de ${pagina.totalElementos}).`
        : `${quantidade} cotações guardadas nos últimos 30 dias.`;
      acrescentar(area,
        renderizarGrafico(dados, `Gráfico do preço de ${ticker}: ${legenda}`),
        el('p', { classe: 'nota', texto: legenda }));
    } catch (erro) {
      if (!montada) {
        return;
      }
      limpar(area);
      const { texto, linhas } = descreverErro(erro);
      acrescentar(area, aviso('erro', texto, linhas));
    }
  }

  const areaPainel = el('div');

  acrescentar(raiz,
    el('h1', { texto: 'Cotações' }),
    areaPainel,
    el('section', { 'aria-labelledby': 'titulo-dolar' },
      el('h2', { id: 'titulo-dolar', texto: 'Dólar' }), areaDolar),
    el('section', { 'aria-labelledby': 'titulo-consulta' },
      el('h2', { id: 'titulo-consulta', texto: 'Consultar um ativo' }),
      formulario, areaMensagem, areaResultado));

  const desmontarPainel = montarPainel({
    raiz: areaPainel,
    api,
    aoEscolher: (ticker) => {
      campoTicker.entrada.value = ticker;
      consultar(ticker);
      formulario.scrollIntoView({ block: 'start' });
    },
  });

  carregarDolar();
  if (parametro) {
    campoTicker.entrada.value = normalizarTicker(parametro);
    consultar(parametro);
  }

  // O roteador chama esta função ao sair da tela: respostas que chegarem depois são ignoradas.
  return () => {
    montada = false;
    desmontarPainel();
  };
}
