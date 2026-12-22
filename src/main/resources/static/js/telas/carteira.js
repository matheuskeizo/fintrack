// Tela "Carteira" (exige login): resumo em reais ou dólares, posições e registro de transações.

import { descreverErro, SESSAO_EXPIRADA } from '../api.js';
import {
  aviso, camposDaTransacao, cartaoMetrica, celulaDeLucro, mostrarAviso, ocupar, paginador, selo,
} from '../componentes.js';
import { acrescentar, el, limpar } from '../dom.js';
import {
  formatarData, formatarMoeda, formatarNumero, formatarPercentual, hojeEmSaoPaulo, sentidoDaVariacao,
} from '../formatacao.js';
import { lerTransacao } from '../transacao.js';

const TAMANHO_DA_PAGINA = 20;

export function montarCarteira({ raiz, api }) {
  let montada = true;
  let moeda = 'BRL';
  let resumoAtual = null;

  const areaResumo = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Carregando o resumo…' }));
  const areaPosicoes = el('div', { 'aria-live': 'polite' }, el('p', { classe: 'carregando', texto: 'Carregando as posições…' }));
  const areaMensagem = el('div');

  // token venceu no meio da tela: a API já avisou o app.js (vai pro login), aqui só para de desenhar
  function tratar(erro, area) {
    if (!montada || erro.codigo === SESSAO_EXPIRADA) {
      return;
    }
    limpar(area);
    const { texto, linhas } = descreverErro(erro);
    acrescentar(area, aviso('erro', texto, linhas));
  }

  function desenharResumo() {
    limpar(areaResumo);
    const resumo = resumoAtual;
    const valores = moeda === 'USD' ? resumo.emDolares : resumo.emReais;
    const dolarDisponivel = resumo.emDolares !== null;
    const codigoDaMoeda = moeda === 'USD' ? 'USD' : 'BRL';

    const botaoMoeda = (codigo, rotulo, disponivel) => el('button', {
      type: 'button', classe: 'botao botao-secundario', 'aria-pressed': String(moeda === codigo),
      disabled: !disponivel, title: disponivel ? null : 'A cotação do dólar está indisponível agora', texto: rotulo,
      onclick: () => {
        moeda = codigo;
        desenharResumo();
      },
    });
    acrescentar(areaResumo, el('div', { classe: 'grupo-botoes', role: 'group', 'aria-label': 'Moeda do resumo' },
      botaoMoeda('BRL', 'R$ Reais', true), botaoMoeda('USD', 'US$ Dólares', dolarDisponivel)));

    if (resumo.posicoesAbertas === 0 && resumo.emReais.lucroRealizado === 0) {
      acrescentar(areaResumo, aviso('info', 'Você ainda não tem posições. Registre uma compra no formulário abaixo.'));
      return;
    }

    const dinheiro = (valor) => formatarMoeda(valor, codigoDaMoeda);
    acrescentar(areaResumo, el('div', { classe: 'grade-metricas' },
      cartaoMetrica({ rotulo: 'Total investido', valor: dinheiro(valores.totalInvestido) }),
      cartaoMetrica({ rotulo: 'Valor atual', valor: dinheiro(valores.valorAtual) }),
      cartaoMetrica({
        rotulo: 'Lucro não realizado', valor: dinheiro(valores.lucroNaoRealizado),
        sentido: sentidoDaVariacao(valores.lucroNaoRealizado),
        detalhe: valores.lucroNaoRealizadoPercentual === null ? null : formatarPercentual(valores.lucroNaoRealizadoPercentual, { sinal: true }),
      }),
      cartaoMetrica({
        rotulo: 'Lucro realizado', valor: dinheiro(valores.lucroRealizado), sentido: sentidoDaVariacao(valores.lucroRealizado),
      }),
      cartaoMetrica({
        rotulo: 'Lucro total', valor: dinheiro(valores.lucroTotal), sentido: sentidoDaVariacao(valores.lucroTotal),
      })));

    if (moeda === 'USD') {
      acrescentar(areaResumo, el('p', { classe: 'nota', texto: `Convertido ao dólar de ${formatarMoeda(resumo.cotacaoDolar, 'BRL', { casas: 4 })}.` }));
    }
    if (resumo.posicoesSemCotacao > 0) {
      acrescentar(areaResumo, aviso('alerta',
        `${resumo.posicoesSemCotacao} posição(ões) estão sem cotação no momento e ficam fora de "Total investido" e "Valor atual".`));
    }
    if (resumo.cotacoesDesatualizadas) {
      acrescentar(areaResumo, aviso('alerta', 'Algumas cotações usadas no resumo estão desatualizadas (os provedores estão instáveis).'));
    }
  }

  async function carregarResumo() {
    try {
      resumoAtual = await api.resumo();
      if (montada) {
        desenharResumo();
      }
    } catch (erro) {
      tratar(erro, areaResumo);
    }
  }

  async function carregarPosicoes(pagina = 0) {
    try {
      const resposta = await api.carteira({ pagina, tamanho: TAMANHO_DA_PAGINA });
      if (!montada) {
        return;
      }
      limpar(areaPosicoes);
      if (resposta.conteudo.length === 0) {
        acrescentar(areaPosicoes, aviso('info', 'Nenhuma posição aberta.'));
        return;
      }
      acrescentar(areaPosicoes,
        el('div', { classe: 'tabela-rolagem' },
          el('table', { classe: 'tabela' },
            el('caption', { classe: 'so-leitor', texto: 'Posições abertas da carteira' }),
            el('thead', {}, el('tr', {},
              ['Ativo', 'Quantidade', 'Preço médio', 'Preço atual', 'Valor atual', 'Lucro não realizado', 'Lucro realizado']
                .map((titulo, indice) => el('th', { scope: 'col', classe: indice > 0 ? 'numero' : null, texto: titulo })))),
            el('tbody', {}, resposta.conteudo.map((posicao) => el('tr', {},
              el('th', { scope: 'row' },
                el('span', { classe: 'ticker', texto: posicao.ticker }),
                el('small', { classe: 'bloco', texto: posicao.nome }),
                posicao.cotacaoDesatualizada && selo('desatualizada', 'alerta')),
              el('td', { classe: 'numero', texto: formatarNumero(posicao.quantidade, 0) }),
              el('td', { classe: 'numero', texto: formatarMoeda(posicao.precoMedio) }),
              el('td', { classe: 'numero', texto: formatarMoeda(posicao.precoAtual) }),
              el('td', { classe: 'numero', texto: formatarMoeda(posicao.valorAtual) }),
              celulaDeLucro(posicao.lucroNaoRealizado, posicao.lucroNaoRealizadoPercentual),
              celulaDeLucro(posicao.lucroRealizado)))))),
        paginador({ pagina: resposta.pagina, totalPaginas: resposta.totalPaginas, aoMudar: carregarPosicoes }));
    } catch (erro) {
      tratar(erro, areaPosicoes);
    }
  }

  const campos = camposDaTransacao('transacao');
  const botaoRegistrar = el('button', { type: 'submit', classe: 'botao', texto: 'Registrar transação' });
  const formulario = el('form', { classe: 'formulario-grade', novalidate: true },
    campos.raizes,
    el('div', { classe: 'campo campo-acao' }, botaoRegistrar));

  formulario.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const { transacao: nova, problemas } = lerTransacao(campos.valores(), hojeEmSaoPaulo());
    if (problemas.length > 0) {
      mostrarAviso(areaMensagem, 'erro', 'Confira os campos:', problemas);
      return;
    }

    ocupar(botaoRegistrar, true, 'Registrando…');
    try {
      const transacao = await api.registrarTransacao(nova);
      if (!montada) {
        return;
      }
      const posicao = transacao.posicaoAposTransacao;
      mostrarAviso(areaMensagem, 'sucesso',
        `${transacao.tipo === 'COMPRA' ? 'Compra' : 'Venda'} de ${formatarNumero(transacao.quantidade, 0)} ${transacao.ticker} `
        + `a ${formatarMoeda(transacao.preco)} em ${formatarData(transacao.data)} registrada.`,
        posicao.quantidade > 0
          ? [`Posição agora: ${formatarNumero(posicao.quantidade, 0)} a preço médio de ${formatarMoeda(posicao.precoMedio)}.`]
          : ['Posição encerrada.']);
      campos.limparValores();
      carregarResumo();
      carregarPosicoes(0);
    } catch (erro) {
      if (montada && erro.codigo !== SESSAO_EXPIRADA) {
        const { texto, linhas } = descreverErro(erro);
        mostrarAviso(areaMensagem, 'erro', texto, linhas);
      }
    } finally {
      ocupar(botaoRegistrar, false);
    }
  });

  acrescentar(raiz,
    el('h1', { texto: 'Carteira' }),
    el('section', { 'aria-labelledby': 'titulo-resumo' }, el('h2', { id: 'titulo-resumo', texto: 'Resumo' }), areaResumo),
    el('section', { 'aria-labelledby': 'titulo-posicoes' }, el('h2', { id: 'titulo-posicoes', texto: 'Posições' }), areaPosicoes),
    el('section', { 'aria-labelledby': 'titulo-transacao' },
      el('h2', { id: 'titulo-transacao', texto: 'Registrar transação' }),
      el('p', { classe: 'nota', texto: 'Vale compra e venda retroativas. O preço médio é recalculado a partir de todas as transações, e a corretagem entra no custo (compras) ou abate o que você recebeu (vendas). Errou alguma? Corrija ou exclua na aba Histórico.' }),
      formulario, areaMensagem));

  carregarResumo();
  carregarPosicoes(0);

  return () => {
    montada = false;
  };
}
