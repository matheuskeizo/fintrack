// Tela "Histórico" (exige login): cada compra e venda, quanto se pagou, quanto entrou, o lucro de cada venda
// e a estimativa (educativa) do imposto de renda mês a mês.

import { descreverErro, SESSAO_EXPIRADA } from '../api.js';
import {
  aviso, campo, camposDaTransacao, cartaoMetrica, celulaDeLucro, linhaDeDado, lucroEmTexto, mostrarAviso, ocupar, paginador, selo, seletor,
} from '../componentes.js';
import { acrescentar, el, limpar } from '../dom.js';
import {
  formatarData, formatarMes, formatarMoeda, formatarNumero, hojeEmSaoPaulo, normalizarTicker,
  sentidoDaVariacao, tickerValido, TRACO,
} from '../formatacao.js';
import { modalidadesDoMes, situacaoDaModalidade } from '../imposto.js';
import { lerTransacao } from '../transacao.js';

const TAMANHO_DA_PAGINA = 20;
const ANOS_NO_SELETOR = 5;

function celulaDeDinheiro(valor) {
  return el('td', { classe: 'numero', texto: formatarMoeda(valor) });
}

export function montarHistorico({ raiz, api }) {
  let montada = true;
  let buscaDasTransacoes = 0;
  let buscaDoImposto = 0;
  let paginaAtual = 0;
  let filtro = { ticker: '', tipo: '', de: '', ate: '' };

  const areaMensagem = el('div');
  const areaResumo = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Carregando o resumo…' }));
  const areaLista = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Carregando as transações…' }));
  const areaImposto = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Calculando o imposto…' }));

  // token venceu no meio da tela: a API já avisou o app.js (vai pro login), aqui só para de desenhar
  function tratar(erro, area) {
    if (!montada || erro.codigo === SESSAO_EXPIRADA) {
      return;
    }
    limpar(area);
    const { texto, linhas } = descreverErro(erro);
    acrescentar(area, aviso('erro', texto, linhas));
  }

  function filtrando() {
    return Object.values(filtro).some((valor) => valor !== '');
  }

  function desenharResumo(resumo) {
    limpar(areaResumo);
    acrescentar(areaResumo, el('div', { classe: 'grade-metricas' },
      cartaoMetrica({
        rotulo: 'Total comprado', valor: formatarMoeda(resumo.totalComprado),
        detalhe: `${formatarNumero(resumo.compras, 0)} compra(s)`,
      }),
      cartaoMetrica({
        rotulo: 'Quanto pagou pelo que vendeu', valor: formatarMoeda(resumo.custoDasVendas),
        detalhe: `${formatarNumero(resumo.vendas, 0)} venda(s)`,
      }),
      cartaoMetrica({ rotulo: 'Total recebido nas vendas', valor: formatarMoeda(resumo.totalVendido) }),
      cartaoMetrica({
        rotulo: 'Lucro realizado', valor: formatarMoeda(resumo.lucroRealizado), sentido: sentidoDaVariacao(resumo.lucroRealizado),
      }),
      cartaoMetrica({ rotulo: 'Corretagem e taxas', valor: formatarMoeda(resumo.totalTaxas) })));
  }

  function linhaDaTransacao(transacao) {
    const venda = transacao.venda;
    return el('tr', {},
      el('th', { scope: 'row', texto: formatarData(transacao.data) }),
      el('td', {},
        el('span', { classe: 'ticker', texto: transacao.ticker }),
        ' ',
        selo(transacao.tipo === 'COMPRA' ? 'Compra' : 'Venda', transacao.tipo === 'COMPRA' ? 'primario' : 'neutro'),
        el('small', { classe: 'bloco', texto: transacao.nome })),
      el('td', { classe: 'numero', texto: formatarNumero(transacao.quantidade, 0) }),
      celulaDeDinheiro(transacao.preco),
      celulaDeDinheiro(transacao.taxas),
      venda === null
        ? celulaDeDinheiro(transacao.valorTotal)
        : el('td', { classe: 'numero' }, formatarMoeda(venda.custoDaVenda),
          el('small', { classe: 'bloco', texto: `preço médio ${formatarMoeda(venda.precoMedioPago)}` })),
      venda === null ? el('td', { classe: 'numero', texto: TRACO }) : celulaDeDinheiro(venda.valorRecebido),
      venda === null ? el('td', { classe: 'numero', texto: TRACO }) : celulaDeLucro(venda.lucro, venda.lucroPercentual),
      celulaDeAcoes(transacao));
  }

  function descrever(transacao) {
    return `${transacao.tipo === 'COMPRA' ? 'compra' : 'venda'} de ${formatarNumero(transacao.quantidade, 0)} `
      + `${transacao.ticker} em ${formatarData(transacao.data)}`;
  }

  function celulaDeAcoes(transacao) {
    const botaoExcluir = el('button', {
      type: 'button', classe: 'botao botao-perigo', texto: 'Excluir', 'aria-label': `Excluir a ${descrever(transacao)}`,
      onclick: () => excluir(transacao, botaoExcluir),
    });
    return el('td', { classe: 'acoes' }, el('div', { classe: 'acoes-botoes' },
      el('button', {
        type: 'button', classe: 'botao botao-secundario botao-pequeno', texto: 'Editar',
        'aria-label': `Editar a ${descrever(transacao)}`, onclick: () => abrirCorrecao(transacao),
      }),
      botaoExcluir));
  }

  // o lucro das outras vendas e o imposto dependem desta transação: recarrega tudo
  function atualizarDepoisDe(mensagem, pagina = paginaAtual) {
    mostrarAviso(areaMensagem, 'sucesso', mensagem);
    carregarTransacoes(pagina);
    carregarImposto(Number(campoAno.entrada.value));
  }

  async function excluir(transacao, botao) {
    if (!window.confirm(`Excluir a ${descrever(transacao)}? A posição e o lucro serão recalculados.`)) {
      return;
    }
    ocupar(botao, true, 'Excluindo…');
    try {
      await api.excluirTransacao(transacao.id);
      if (montada) {
        const eraAUltimaDaPagina = areaLista.querySelectorAll('tbody tr').length === 1;
        atualizarDepoisDe('Transação excluída.', eraAUltimaDaPagina ? Math.max(0, paginaAtual - 1) : paginaAtual);
      }
    } catch (erro) {
      tratar(erro, areaMensagem);
      ocupar(botao, false);
    }
  }

  function abrirCorrecao(transacao) {
    const campos = camposDaTransacao('correcao', transacao);
    const areaErro = el('div');
    const botaoSalvar = el('button', { type: 'submit', classe: 'botao', texto: 'Salvar' });
    const dialogo = el('dialog', { classe: 'dialogo', 'aria-labelledby': 'titulo-correcao' },
      el('h2', { id: 'titulo-correcao', texto: `Editar transação de ${transacao.ticker}` }),
      el('form', { novalidate: true, onsubmit: salvar },
        el('div', { classe: 'formulario-grade' }, campos.raizes),
        areaErro,
        el('div', { classe: 'dialogo-acoes' },
          el('button', { type: 'button', classe: 'botao botao-secundario', texto: 'Cancelar', onclick: () => dialogo.close() }),
          botaoSalvar)));

    async function salvar(evento) {
      evento.preventDefault();
      const { transacao: corrigida, problemas } = lerTransacao(campos.valores(), hojeEmSaoPaulo());
      if (problemas.length > 0) {
        mostrarAviso(areaErro, 'erro', 'Confira os campos:', problemas);
        return;
      }
      ocupar(botaoSalvar, true, 'Salvando…');
      try {
        await api.corrigirTransacao(transacao.id, corrigida);
        dialogo.close();
        if (montada) {
          atualizarDepoisDe('Transação corrigida.');
        }
      } catch (erro) {
        tratar(erro, areaErro);
        ocupar(botaoSalvar, false);
      }
    }

    dialogo.addEventListener('close', () => dialogo.remove());
    acrescentar(raiz, dialogo);
    dialogo.showModal();
  }

  function desenharLista(pagina) {
    limpar(areaLista);
    if (pagina.conteudo.length === 0) {
      acrescentar(areaLista, aviso('info', filtrando()
        ? 'Nenhuma transação encontrada com esses filtros.'
        : 'Você ainda não registrou nenhuma transação. Use a aba Carteira para registrar a primeira.'));
      return;
    }
    acrescentar(areaLista,
      el('div', { classe: 'tabela-rolagem' },
        el('table', { classe: 'tabela tabela-larga tabela-compacta' },
          el('caption', { classe: 'so-leitor', texto: 'Compras e vendas, da mais recente para a mais antiga' }),
          el('thead', {}, el('tr', {},
            ['Data', 'Ativo', 'Qtd.', 'Preço', 'Taxas', 'Pagou', 'Recebeu', 'Lucro']
              .map((titulo, indice) => el('th', { scope: 'col', classe: indice >= 2 ? 'numero' : null, texto: titulo })),
            el('th', { scope: 'col' }, el('span', { classe: 'so-leitor', texto: 'Ações' })))),
          el('tbody', {}, pagina.conteudo.map(linhaDaTransacao)))),
      el('p', { classe: 'nota so-estreito', texto: 'Deslize a tabela para o lado para ver o que pagou, o que recebeu e o lucro de cada venda.' }),
      el('p', {
        classe: 'nota',
        texto: 'Nas compras, "Pagou" é o total com taxas. Nas vendas, é o custo médio do que foi vendido; "Recebeu" já desconta as taxas da venda.',
      }),
      paginador({ pagina: pagina.pagina, totalPaginas: pagina.totalPaginas, aoMudar: carregarTransacoes }));
  }

  async function carregarTransacoes(pagina = 0) {
    buscaDasTransacoes += 1;
    const minhaBusca = buscaDasTransacoes;
    try {
      const resposta = await api.transacoes({ ...filtro, pagina, tamanho: TAMANHO_DA_PAGINA });
      if (!montada || minhaBusca !== buscaDasTransacoes) {
        return;
      }
      paginaAtual = resposta.transacoes.pagina;
      desenharResumo(resposta.resumo);
      desenharLista(resposta.transacoes);
    } catch (erro) {
      if (minhaBusca === buscaDasTransacoes) {
        tratar(erro, areaLista);
        limpar(areaResumo);
      }
    }
  }

  const campoTicker = campo({
    id: 'filtro-ticker', rotulo: 'Ticker', maxlength: 20, autocomplete: 'off', autocapitalize: 'characters',
    spellcheck: 'false', placeholder: 'todos',
  });
  const campoTipo = seletor({
    id: 'filtro-tipo', rotulo: 'Operação',
    opcoes: [['', 'Todas'], ['COMPRA', 'Compras'], ['VENDA', 'Vendas']], selecionado: '',
  });
  const campoDe = campo({ id: 'filtro-de', rotulo: 'De', tipo: 'date', max: hojeEmSaoPaulo() });
  const campoAte = campo({ id: 'filtro-ate', rotulo: 'Até', tipo: 'date', max: hojeEmSaoPaulo() });
  const botaoFiltrar = el('button', { type: 'submit', classe: 'botao', texto: 'Filtrar' });
  const botaoLimpar = el('button', { type: 'button', classe: 'botao botao-secundario', texto: 'Limpar filtros' });
  const formulario = el('form', { classe: 'formulario-grade', novalidate: true },
    campoTicker.raiz, campoTipo.raiz, campoDe.raiz, campoAte.raiz,
    el('div', { classe: 'campo campo-acao' }, botaoFiltrar),
    el('div', { classe: 'campo campo-acao' }, botaoLimpar));

  formulario.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const ticker = normalizarTicker(campoTicker.entrada.value);
    const de = campoDe.entrada.value;
    const ate = campoAte.entrada.value;

    const problemas = [];
    if (ticker !== '' && !tickerValido(ticker)) problemas.push('Ticker inválido (exemplos: PETR4, HGLG11). Deixe em branco para ver todos.');
    if (de !== '' && ate !== '' && de > ate) problemas.push('A data inicial não pode ser depois da data final.');
    if (problemas.length > 0) {
      mostrarAviso(areaMensagem, 'erro', 'Confira os filtros:', problemas);
      return;
    }
    mostrarAviso(areaMensagem, null);
    campoTicker.entrada.value = ticker;
    filtro = { ticker, tipo: campoTipo.entrada.value, de, ate };
    ocupar(botaoFiltrar, true, 'Filtrando…');
    try {
      await carregarTransacoes(0);
    } finally {
      ocupar(botaoFiltrar, false);
    }
  });

  botaoLimpar.addEventListener('click', () => {
    campoTicker.entrada.value = '';
    campoTipo.entrada.value = '';
    campoDe.entrada.value = '';
    campoAte.entrada.value = '';
    mostrarAviso(areaMensagem, null);
    filtro = { ticker: '', tipo: '', de: '', ate: '' };
    carregarTransacoes(0);
  });

  const anoAtual = Number(hojeEmSaoPaulo().slice(0, 4));
  const campoAno = seletor({
    id: 'imposto-ano', rotulo: 'Ano das vendas',
    opcoes: Array.from({ length: ANOS_NO_SELETOR }, (_, indice) => [String(anoAtual - indice), String(anoAtual - indice)]),
    selecionado: String(anoAtual),
  });
  campoAno.entrada.addEventListener('change', () => carregarImposto(Number(campoAno.entrada.value)));

  // Um bloco por modalidade (em vez de tabela): cabe em qualquer largura sem rolagem lateral.
  function blocoDaModalidade({ nome, dados }) {
    const situacao = situacaoDaModalidade(dados);
    return el('div', { classe: 'modalidade' },
      el('div', { classe: 'modalidade-topo' }, el('h4', { texto: nome }), selo(situacao.rotulo, situacao.tipo)),
      situacao.detalhe && el('p', { classe: 'nota', texto: situacao.detalhe }),
      el('dl', { classe: 'dados' },
        linhaDeDado('Vendido no mês', formatarMoeda(dados.totalVendas)),
        linhaDeDado('Lucro', lucroEmTexto(dados.lucro)),
        linhaDeDado('Imposto', formatarMoeda(dados.imposto))));
  }

  function cartaoDoMes(mes) {
    const devido = mes.impostoTotal > 0;
    return el('div', { classe: 'cartao' },
      el('div', { classe: 'cartao-topo' },
        el('h3', { texto: formatarMes(mes.mes) }),
        selo(devido ? 'Imposto a pagar' : 'Sem imposto', devido ? 'alerta' : 'positivo')),
      el('p', { classe: 'preco-grande', texto: formatarMoeda(mes.impostoTotal) }),
      el('p', { classe: 'nota', texto: 'Imposto estimado do mês (ações + FIIs).' }),
      modalidadesDoMes(mes).map(blocoDaModalidade),
      mes.possiveisDayTrades.length > 0 && aviso('alerta',
        'Possível day trade (compra e venda do mesmo ativo no mesmo dia). Day trade tem regras próprias, que esta estimativa NÃO calcula:',
        mes.possiveisDayTrades.map((dia) => `${dia.ticker} em ${formatarData(dia.data)}`)));
  }

  async function carregarImposto(ano) {
    buscaDoImposto += 1;
    const minhaBusca = buscaDoImposto;
    limpar(areaImposto);
    acrescentar(areaImposto, el('p', { classe: 'carregando', texto: 'Calculando o imposto…' }));
    try {
      const resposta = await api.impostos({ ano });
      if (!montada || minhaBusca !== buscaDoImposto) {
        return;
      }
      limpar(areaImposto);
      acrescentar(areaImposto, aviso('info', resposta.aviso));
      if (resposta.meses.length === 0) {
        acrescentar(areaImposto, aviso('info', `Nenhuma venda registrada em ${resposta.ano}.`));
        return;
      }
      acrescentar(areaImposto,
        el('p', {
          classe: 'nota',
          texto: `Soma do imposto estimado em ${resposta.ano}: ${formatarMoeda(resposta.impostoTotalNoAno)}.`,
        }),
        resposta.meses.map(cartaoDoMes),
        el('p', {
          classe: 'nota',
          texto: 'Regras usadas: ações pagam 15% sobre o lucro do mês e ficam isentas se as vendas do mês somarem até R$ 20.000; '
            + 'FIIs pagam 20%, sem isenção; prejuízo abate lucros futuros da mesma modalidade. '
            + 'Quando há imposto, o DARF (código 6015) vence no último dia útil do mês seguinte ao das vendas.',
        }));
    } catch (erro) {
      if (minhaBusca === buscaDoImposto) {
        tratar(erro, areaImposto);
      }
    }
  }

  acrescentar(raiz,
    el('h1', { texto: 'Histórico e imposto' }),
    el('section', { 'aria-labelledby': 'titulo-historico-resumo' },
      el('h2', { id: 'titulo-historico-resumo', texto: 'Resumo das transações' }), areaResumo),
    el('section', { 'aria-labelledby': 'titulo-historico' },
      el('h2', { id: 'titulo-historico', texto: 'Compras e vendas' }),
      formulario, areaMensagem, areaLista),
    el('section', { 'aria-labelledby': 'titulo-imposto' },
      el('h2', { id: 'titulo-imposto', texto: 'Imposto de renda estimado' }),
      el('div', { classe: 'formulario-linha' }, campoAno.raiz),
      areaImposto));

  carregarTransacoes(0);
  carregarImposto(anoAtual);

  return () => {
    montada = false;
  };
}
