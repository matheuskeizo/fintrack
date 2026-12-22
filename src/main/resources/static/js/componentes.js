// componentes de tela reaproveitados: aviso, selo, cartão, campos de formulário e paginação

import { acrescentar, el, limpar } from './dom.js';
import {
  formatarMoeda, formatarPercentual, hojeEmSaoPaulo, sentidoDaVariacao, SIMBOLO_DO_SENTIDO, TRACO,
} from './formatacao.js';

export function aviso(tipo, texto, linhas = []) {
  return el('div', { classe: `aviso aviso-${tipo}`, role: tipo === 'erro' ? 'alert' : 'status' },
    el('p', { texto }),
    linhas.length > 0 && el('ul', {}, linhas.map((linha) => el('li', { texto: linha }))));
}

export function mostrarAviso(area, tipo, texto, linhas = []) {
  limpar(area);
  if (texto) {
    acrescentar(area, aviso(tipo, texto, linhas));
  }
}

export function selo(texto, tipo = 'neutro') {
  return el('span', { classe: `selo selo-${tipo}`, texto });
}

export function cartaoMetrica({ rotulo, valor, sentido = null, detalhe = null }) {
  return el('div', { classe: 'metrica' },
    el('span', { classe: 'metrica-rotulo', texto: rotulo }),
    el('strong', { classe: `metrica-valor ${sentido ? `sentido-${sentido}` : ''}` },
      sentido && el('span', { classe: 'simbolo', 'aria-hidden': 'true', texto: `${SIMBOLO_DO_SENTIDO[sentido]} ` }),
      valor),
    detalhe && el('span', { classe: 'metrica-detalhe', texto: detalhe }));
}

export function linhaDeDado(rotulo, ...conteudo) {
  return el('div', { classe: 'dado' }, el('dt', { texto: rotulo }), el('dd', {}, ...conteudo));
}

export function variacaoEmTexto(percentual) {
  const sentido = sentidoDaVariacao(percentual);
  return el('span', { classe: `sentido-${sentido}` },
    el('span', { 'aria-hidden': 'true', texto: `${SIMBOLO_DO_SENTIDO[sentido]} ` }),
    formatarPercentual(percentual, { sinal: true }));
}

export function lucroEmTexto(valor) {
  const sentido = sentidoDaVariacao(valor);
  return el('span', { classe: `sentido-${sentido}` },
    el('span', { 'aria-hidden': 'true', texto: `${SIMBOLO_DO_SENTIDO[sentido]} ` }),
    formatarMoeda(valor));
}

export function celulaDeLucro(valor, percentual = null) {
  if (!Number.isFinite(valor)) {
    return el('td', { classe: 'numero', texto: TRACO });
  }
  const sentido = sentidoDaVariacao(valor);
  return el('td', { classe: `numero sentido-${sentido}` },
    el('span', { 'aria-hidden': 'true', texto: `${SIMBOLO_DO_SENTIDO[sentido]} ` }),
    formatarMoeda(valor),
    Number.isFinite(percentual) && el('small', { classe: 'bloco', texto: formatarPercentual(percentual, { sinal: true }) }));
}

export function campo({ id, rotulo, tipo = 'text', ...atributos }) {
  const entrada = el('input', { id, name: id, type: tipo, ...atributos });
  return { raiz: el('div', { classe: 'campo' }, el('label', { for: id, texto: rotulo }), entrada), entrada };
}

export function seletor({ id, rotulo, opcoes, selecionado }) {
  const entrada = el('select', { id, name: id },
    opcoes.map(([valor, texto]) => el('option', { value: valor, selected: valor === selecionado, texto })));
  return { raiz: el('div', { classe: 'campo' }, el('label', { for: id, texto: rotulo }), entrada), entrada };
}

// campos de compra/venda, usados para registrar (Carteira) e para corrigir (Histórico, com o ticker travado)
export function camposDaTransacao(prefixo, inicial = null) {
  const campoTicker = campo({
    id: `${prefixo}-ticker`, rotulo: 'Ticker', maxlength: 20, autocomplete: 'off', autocapitalize: 'characters',
    spellcheck: 'false', required: true,
  });
  const campoTipo = seletor({
    id: `${prefixo}-tipo`, rotulo: 'Operação', opcoes: [['COMPRA', 'Compra'], ['VENDA', 'Venda']], selecionado: 'COMPRA',
  });
  const campoQuantidade = campo({
    id: `${prefixo}-quantidade`, rotulo: 'Quantidade', inputmode: 'numeric', autocomplete: 'off', required: true,
  });
  const campoPreco = campo({
    id: `${prefixo}-preco`, rotulo: 'Preço unitário (R$)', inputmode: 'decimal', autocomplete: 'off', required: true,
    placeholder: 'ex.: 38,50',
  });
  const campoTaxas = campo({
    id: `${prefixo}-taxas`, rotulo: 'Corretagem e taxas (R$, opcional)', inputmode: 'decimal', autocomplete: 'off',
    placeholder: 'ex.: 4,90',
  });
  const campoData = campo({
    id: `${prefixo}-data`, rotulo: 'Data', tipo: 'date', max: hojeEmSaoPaulo(), value: hojeEmSaoPaulo(), required: true,
  });
  const campos = {
    ticker: campoTicker, tipo: campoTipo, quantidade: campoQuantidade, preco: campoPreco, taxas: campoTaxas, data: campoData,
  };
  if (inicial) {
    const comVirgula = (valor) => String(valor).replace('.', ',');
    campoTicker.entrada.value = inicial.ticker;
    campoTicker.entrada.readOnly = true;
    campoTipo.entrada.value = inicial.tipo;
    campoQuantidade.entrada.value = String(inicial.quantidade);
    campoQuantidade.entrada.autofocus = true; // o ticker é só leitura: o diálogo abre no primeiro campo editável
    campoPreco.entrada.value = comVirgula(inicial.preco);
    campoTaxas.entrada.value = comVirgula(inicial.taxas);
    campoData.entrada.value = inicial.data;
  }
  return {
    raizes: Object.values(campos).map(({ raiz }) => raiz),
    valores: () => Object.fromEntries(Object.entries(campos).map(([nome, { entrada }]) => [nome, entrada.value])),
    limparValores() {
      campoQuantidade.entrada.value = '';
      campoPreco.entrada.value = '';
      campoTaxas.entrada.value = '';
    },
  };
}

export function paginador({ pagina, totalPaginas, aoMudar }) {
  if (totalPaginas <= 1) {
    return el('div');
  }
  return el('nav', { classe: 'paginador', 'aria-label': 'Paginação' },
    el('button', {
      type: 'button', classe: 'botao botao-secundario', disabled: pagina <= 0, texto: 'Anterior',
      onclick: () => aoMudar(pagina - 1),
    }),
    el('span', { texto: `Página ${pagina + 1} de ${totalPaginas}` }),
    el('button', {
      type: 'button', classe: 'botao botao-secundario', disabled: pagina + 1 >= totalPaginas, texto: 'Próxima',
      onclick: () => aoMudar(pagina + 1),
    }));
}

// evita clique duplo e mostra que está enviando
export function ocupar(botao, ocupado, textoOcupado = 'Aguarde…') {
  if (ocupado) {
    botao.dataset.textoOriginal = botao.textContent;
    botao.textContent = textoOcupado;
  } else if (botao.dataset.textoOriginal) {
    botao.textContent = botao.dataset.textoOriginal;
  }
  botao.disabled = ocupado;
}
