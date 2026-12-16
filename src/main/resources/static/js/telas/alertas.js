// Tela "Alertas" (exige login): cria, lista e remove alertas de preço.

import { descreverErro, SESSAO_EXPIRADA } from '../api.js';
import { aviso, campo, mostrarAviso, ocupar, paginador, selo, seletor } from '../componentes.js';
import { acrescentar, el, limpar } from '../dom.js';
import {
  converterDecimalPositivo, formatarDataHora, formatarMoeda, normalizarTicker, tickerValido,
} from '../formatacao.js';

const TAMANHO_DA_PAGINA = 20;
const LIMITE_DA_CONDICAO = { ACIMA: 'igual ou acima de', ABAIXO: 'igual ou abaixo de' };

export function montarAlertas({ raiz, api }) {
  let montada = true;
  let paginaAtual = 0;

  const areaLista = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Carregando os alertas…' }));
  const areaMensagem = el('div');

  function linhaDoAlerta(alerta) {
    const botaoRemover = el('button', {
      type: 'button', classe: 'botao botao-perigo', texto: 'Remover',
      'aria-label': `Remover o alerta de ${alerta.ticker}`,
    });
    botaoRemover.addEventListener('click', async () => {
      if (!window.confirm(`Remover o alerta de ${alerta.ticker}?`)) {
        return;
      }
      ocupar(botaoRemover, true, 'Removendo…');
      try {
        await api.removerAlerta(alerta.id);
        if (!montada) {
          return;
        }
        mostrarAviso(areaMensagem, 'sucesso', `Alerta de ${alerta.ticker} removido.`);
        carregarLista(paginaAtual);
      } catch (erro) {
        ocupar(botaoRemover, false);
        mostrarErro(erro);
      }
    });

    return el('tr', {},
      el('th', { scope: 'row', texto: alerta.ticker }),
      el('td', { texto: `Preço ${LIMITE_DA_CONDICAO[alerta.condicao] ?? alerta.condicao} ${formatarMoeda(alerta.valorAlvo)}` }),
      el('td', {}, alerta.ativa
        ? selo('Ativo', 'positivo')
        : [selo('Disparado', 'neutro'), el('small', { classe: 'bloco', texto: `em ${formatarDataHora(alerta.disparadoEm)}, a ${formatarMoeda(alerta.precoNoDisparo)}` })]),
      el('td', { texto: formatarDataHora(alerta.criadoEm) }),
      el('td', { classe: 'acoes' }, botaoRemover));
  }

  async function carregarLista(pagina = 0) {
    paginaAtual = pagina;
    try {
      const resposta = await api.alertas({ pagina, tamanho: TAMANHO_DA_PAGINA });
      if (!montada) {
        return;
      }
      // Se a última linha da página foi removida, volta uma página para não mostrar uma página vazia.
      if (resposta.conteudo.length === 0 && pagina > 0) {
        carregarLista(pagina - 1);
        return;
      }
      limpar(areaLista);
      if (resposta.conteudo.length === 0) {
        acrescentar(areaLista, aviso('info', 'Você ainda não criou nenhum alerta.'));
        return;
      }
      acrescentar(areaLista,
        el('div', { classe: 'tabela-rolagem' },
          el('table', { classe: 'tabela' },
            el('caption', { classe: 'so-leitor', texto: 'Seus alertas de preço' }),
            el('thead', {}, el('tr', {},
              ['Ativo', 'Condição', 'Situação', 'Criado em', ''].map((titulo) => el('th', { scope: 'col', texto: titulo })))),
            el('tbody', {}, resposta.conteudo.map(linhaDoAlerta)))),
        paginador({ pagina: resposta.pagina, totalPaginas: resposta.totalPaginas, aoMudar: carregarLista }));
    } catch (erro) {
      if (montada && erro.codigo !== SESSAO_EXPIRADA) {
        limpar(areaLista);
        const { texto, linhas } = descreverErro(erro);
        acrescentar(areaLista, aviso('erro', texto, linhas));
      }
    }
  }

  function mostrarErro(erro) {
    if (montada && erro.codigo !== SESSAO_EXPIRADA) {
      const { texto, linhas } = descreverErro(erro);
      mostrarAviso(areaMensagem, 'erro', texto, linhas);
    }
  }

  const campoTicker = campo({
    id: 'alerta-ticker', rotulo: 'Ticker', maxlength: 20, autocomplete: 'off', autocapitalize: 'characters',
    spellcheck: 'false', required: true,
  });
  const campoCondicao = seletor({
    id: 'alerta-condicao', rotulo: 'Avisar quando o preço ficar',
    opcoes: [['ACIMA', 'igual ou acima de'], ['ABAIXO', 'igual ou abaixo de']], selecionado: 'ACIMA',
  });
  const campoValor = campo({
    id: 'alerta-valor', rotulo: 'Valor (R$)', inputmode: 'decimal', autocomplete: 'off', required: true, placeholder: 'ex.: 38,00',
  });
  const botaoCriar = el('button', { type: 'submit', classe: 'botao', texto: 'Criar alerta' });
  const formulario = el('form', { classe: 'formulario-grade', novalidate: true },
    campoTicker.raiz, campoCondicao.raiz, campoValor.raiz, el('div', { classe: 'campo campo-acao' }, botaoCriar));

  formulario.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const ticker = normalizarTicker(campoTicker.entrada.value);
    const valorAlvo = converterDecimalPositivo(campoValor.entrada.value);
    const problemas = [];
    if (!tickerValido(ticker)) problemas.push('Ticker inválido (exemplos: PETR4, HGLG11).');
    if (valorAlvo === null) problemas.push('Valor deve ser maior que zero, com até 4 casas decimais (use vírgula: 38,00).');
    if (problemas.length > 0) {
      mostrarAviso(areaMensagem, 'erro', 'Confira os campos:', problemas);
      return;
    }

    ocupar(botaoCriar, true, 'Criando…');
    try {
      const criado = await api.criarAlerta({ ticker, condicao: campoCondicao.entrada.value, valorAlvo });
      if (!montada) {
        return;
      }
      mostrarAviso(areaMensagem, 'sucesso',
        `Alerta criado: avisar quando ${criado.ticker} ficar ${LIMITE_DA_CONDICAO[criado.condicao]} ${formatarMoeda(criado.valorAlvo)}.`);
      campoValor.entrada.value = '';
      carregarLista(0);
    } catch (erro) {
      mostrarErro(erro);
    } finally {
      ocupar(botaoCriar, false);
    }
  });

  acrescentar(raiz,
    el('h1', { texto: 'Alertas de preço' }),
    el('p', { classe: 'nota', texto: 'Cada alerta dispara uma única vez. Quando o preço atinge o valor, você recebe um e-mail (no ambiente local, a mensagem aparece no Mailpit, na porta 8025). A verificação roda a cada minuto, usando a última cotação coletada.' }),
    el('section', { 'aria-labelledby': 'titulo-novo-alerta' },
      el('h2', { id: 'titulo-novo-alerta', texto: 'Novo alerta' }), formulario, areaMensagem),
    el('section', { 'aria-labelledby': 'titulo-lista-alertas' },
      el('h2', { id: 'titulo-lista-alertas', texto: 'Meus alertas' }), areaLista));

  carregarLista(0);

  return () => {
    montada = false;
  };
}
