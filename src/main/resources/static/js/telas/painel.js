// painel "Ativos em destaque": carrossel de cartões no topo de Cotações. Vem de GET /cotacoes/painel; depois o
// WebSocket (/ws/cotacoes) avisa quando chega cotação nova. As cotações têm ~30 min de atraso (brapi grátis).
// A lógica sem tela (reconexão, índices, aplicar cotação) está em ../painel.js, com testes em Node.

import { descreverErro } from '../api.js';
import { aviso, linhaDeDado, mostrarAviso, selo, variacaoEmTexto } from '../componentes.js';
import { acrescentar, el, limpar } from '../dom.js';
import { formatarDataHora, formatarMoeda, formatarVolume, nomeDoTipo, sentidoDaVariacao, TRACO } from '../formatacao.js';
import { calcularSparkline, renderizarSparkline } from '../grafico.js';
import {
  aplicarCotacao, ATRASO_DA_ATUALIZACAO_MS, criarConexao, descreverPosicao, descreverStatus, deveAvancarSozinho,
  indiceDoCartao, indiceMaximo, INTERVALO_DO_CARROSSEL_MS, proximoIndice, quantidadeVisivel, urlDoSocket,
} from '../painel.js';

const AVISO_PADRAO = 'Cotações com atraso de cerca de 30 minutos. Não são dados em tempo real da B3.';

function criarSocketDoNavegador() {
  const endereco = urlDoSocket(window.location.href);
  if (!endereco || typeof window.WebSocket !== 'function') {
    return null;
  }
  return new window.WebSocket(endereco);
}

function reduzirMovimento() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

function percentualOuTraco(valor) {
  return Number.isFinite(valor) ? variacaoEmTexto(valor) : TRACO;
}

function descricaoDoGrafico(ativo, serie) {
  const primeiro = serie[0];
  const ultimo = serie[serie.length - 1];
  return `Preço de ${ativo.ticker} nos últimos ${serie.length} pregões: `
    + `de ${formatarMoeda(primeiro.fechamento)} para ${formatarMoeda(ultimo.fechamento)}.`;
}

// o cartão pisca uma vez quando o preço muda por cotação ao vivo (só reforço: o ▲/▼ e o percentual dizem o mesmo)
function cartaoDoAtivo(ativo, aoEscolher, sentidoDoPiscar = null) {
  const estatisticas = ativo.estatisticas ?? {};
  const serie = Array.isArray(ativo.serie) ? ativo.serie : [];
  const grafico = calcularSparkline(serie);
  const sentidoDoPeriodo = sentidoDaVariacao(estatisticas.variacaoPeriodo);
  const classes = ['cartao', 'cartao-ativo'];
  if (sentidoDoPiscar === 'positivo' || sentidoDoPiscar === 'negativo') {
    classes.push(`piscar-${sentidoDoPiscar}`);
  }

  return el('li', { classe: classes.join(' '), 'data-ticker': ativo.ticker },
    el('div', { classe: 'cartao-topo' },
      el('h3', { classe: 'ticker', texto: ativo.ticker }),
      selo(nomeDoTipo(ativo.tipo)),
      ativo.desatualizada && selo('desatualizada', 'alerta')),
    el('p', { classe: 'nota ativo-nome', texto: ativo.nome }),
    el('p', { classe: 'preco-ativo', texto: formatarMoeda(ativo.preco) }),
    el('p', { classe: 'variacao-ativo' },
      Number.isFinite(ativo.variacaoPercentual)
        ? [variacaoEmTexto(ativo.variacaoPercentual), ' no dia']
        : 'Variação do dia indisponível'),
    grafico
      ? renderizarSparkline(grafico, descricaoDoGrafico(ativo, serie), sentidoDoPeriodo)
      : el('p', { classe: 'nota ativo-sem-grafico', texto: 'Ainda não há pregões suficientes para desenhar o gráfico.' }),
    serie.length > 0 && el('p', { classe: 'nota ativo-periodo', texto: `Últimos ${serie.length} pregões` }),
    el('dl', { classe: 'dados dados-compactos' },
      linhaDeDado('Mínima', Number.isFinite(estatisticas.minima) ? formatarMoeda(estatisticas.minima) : TRACO),
      linhaDeDado('Máxima', Number.isFinite(estatisticas.maxima) ? formatarMoeda(estatisticas.maxima) : TRACO),
      linhaDeDado('Em 5 pregões', percentualOuTraco(estatisticas.variacaoSemana)),
      linhaDeDado('No período', percentualOuTraco(estatisticas.variacaoPeriodo)),
      linhaDeDado('Volume médio', formatarVolume(estatisticas.volumeMedio))),
    ativo.origemDaSerie === 'coletado'
      && el('p', { classe: 'nota', texto: 'Gráfico montado só com as cotações que a FinTrack já coletou: o histórico do provedor não respondeu.' }),
    el('p', { classe: 'nota', texto: `Cotado em ${formatarDataHora(ativo.cotadoEm)}` }),
    el('button', {
      type: 'button',
      classe: 'botao botao-secundario',
      'aria-label': `Ver detalhes de ${ativo.ticker}`,
      texto: 'Ver detalhes',
      onclick: () => aoEscolher(ativo.ticker),
    }));
}

// monta o painel em `raiz` e devolve a função que desmonta (fecha o WebSocket e cancela os timers)
export function montarPainel({ raiz, api, aoEscolher = () => {} }) {
  let montada = true;
  let ativos = [];
  let sequencia = 0;
  let indiceAtual = 0;
  let atrasoDaAtualizacao = null;
  let temporizadorDoCarrossel = null;
  let rolagemPendente = false;
  const pausa = { pelaPessoa: reduzirMovimento(), porInteracao: false };

  const status = el('p', { classe: 'painel-status', role: 'status' });
  const textoDoAviso = el('p', { classe: 'nota painel-aviso', texto: AVISO_PADRAO });
  const areaMensagem = el('div');
  const posicao = el('span', { classe: 'painel-posicao' });
  const botaoAnterior = el('button', {
    type: 'button', classe: 'botao botao-secundario', 'aria-label': 'Ativos anteriores', texto: '‹',
    onclick: () => navegar(-1),
  });
  const botaoProximo = el('button', {
    type: 'button', classe: 'botao botao-secundario', 'aria-label': 'Próximos ativos', texto: '›',
    onclick: () => navegar(1),
  });
  const botaoPausa = el('button', { type: 'button', classe: 'botao botao-secundario', onclick: alternarPausa });
  const controles = el('div', { classe: 'painel-controles', hidden: true },
    botaoAnterior, botaoPausa, botaoProximo, posicao);
  const trilho = el('ul', { classe: 'carrossel', role: 'list', tabindex: '0', 'aria-label': 'Carrossel de ativos', 'aria-live': 'off' });
  const secao = el('section', { classe: 'painel', 'aria-labelledby': 'titulo-painel', 'aria-roledescription': 'carrossel' },
    el('div', { classe: 'painel-topo' }, el('h2', { id: 'titulo-painel', texto: 'Ativos em destaque' }), status),
    textoDoAviso, areaMensagem, controles, trilho);

  function atualizarStatus(valor) {
    const { texto, tipo } = descreverStatus(valor);
    limpar(status);
    acrescentar(status, el('span', { classe: `painel-ponto painel-ponto-${tipo}`, 'aria-hidden': 'true' }), texto);
  }

  function atualizarBotaoDePausa() {
    botaoPausa.textContent = pausa.pelaPessoa ? 'Retomar' : 'Pausar';
    botaoPausa.setAttribute('aria-label', pausa.pelaPessoa ? 'Retomar a rotação automática' : 'Pausar a rotação automática');
    // enquanto gira sozinho, o leitor de tela não deve narrar cada troca; parado, pode
    trilho.setAttribute('aria-live', pausa.pelaPessoa || pausa.porInteracao ? 'polite' : 'off');
  }

  function medidas() {
    const cartoes = [...trilho.children];
    if (cartoes.length === 0) {
      return null;
    }
    const passo = cartoes.length > 1 ? cartoes[1].offsetLeft - cartoes[0].offsetLeft : cartoes[0].offsetWidth;
    const larguraVisivel = trilho.clientWidth;
    return {
      cartoes,
      passo,
      maximo: indiceMaximo({ total: cartoes.length, larguraVisivel, passo }),
      visiveis: quantidadeVisivel({ larguraVisivel, passo, total: cartoes.length }),
    };
  }

  function atualizarPosicao() {
    const m = medidas();
    if (!m) {
      posicao.textContent = '';
      return;
    }
    indiceAtual = indiceDoCartao({ rolagem: trilho.scrollLeft, passo: m.passo, maximo: m.maximo });
    posicao.textContent = descreverPosicao({ indice: indiceAtual, visiveis: m.visiveis, total: m.cartoes.length });
  }

  function irParaIndice(indice) {
    const m = medidas();
    if (!m) {
      return;
    }
    const alvo = m.cartoes[Math.min(Math.max(indice, 0), m.maximo)];
    trilho.scrollTo({ left: alvo.offsetLeft, behavior: reduzirMovimento() ? 'auto' : 'smooth' });
  }

  function navegar(sentido) {
    const m = medidas();
    if (!m) {
      return;
    }
    irParaIndice(proximoIndice({ atual: indiceAtual, maximo: m.maximo, sentido }));
    agendarRotacao(); // quem navega à mão ganha um tempo inteiro antes da próxima troca automática
  }

  function alternarPausa() {
    pausa.pelaPessoa = !pausa.pelaPessoa;
    atualizarBotaoDePausa();
  }

  function agendarRotacao() {
    window.clearTimeout(temporizadorDoCarrossel);
    temporizadorDoCarrossel = window.setTimeout(() => {
      if (!montada) {
        return;
      }
      const m = medidas();
      if (m && deveAvancarSozinho({
        pausadoPelaPessoa: pausa.pelaPessoa,
        pausadoPorInteracao: pausa.porInteracao,
        abaVisivel: document.visibilityState !== 'hidden',
        maximo: m.maximo,
      })) {
        irParaIndice(proximoIndice({ atual: indiceAtual, maximo: m.maximo, sentido: 1 }));
      }
      agendarRotacao();
    }, INTERVALO_DO_CARROSSEL_MS);
  }

  function desenharTodos() {
    const rolagem = trilho.scrollLeft;
    limpar(trilho);
    if (ativos.length === 0) {
      controles.hidden = true;
      mostrarAviso(areaMensagem, 'info',
        'Ainda não há ativos para mostrar. Consulte um ativo logo abaixo e ele passa a aparecer aqui.');
      return;
    }
    mostrarAviso(areaMensagem, null);
    controles.hidden = false;
    acrescentar(trilho, ativos.map((ativo) => cartaoDoAtivo(ativo, aoEscolher)));
    trilho.scrollTo({ left: rolagem, behavior: 'instant' });
    atualizarPosicao();
  }

  function desenharCartao(indice, sentidoDoPiscar) {
    const antigo = trilho.children[indice];
    if (!antigo) {
      return;
    }
    const tinhaFoco = antigo.contains(document.activeElement);
    const novo = cartaoDoAtivo(ativos[indice], aoEscolher, sentidoDoPiscar);
    antigo.replaceWith(novo);
    if (tinhaFoco) {
      novo.querySelector('button')?.focus({ preventScroll: true });
    }
  }

  async function carregar({ silencioso = false } = {}) {
    sequencia += 1;
    const minha = sequencia;
    if (!silencioso) {
      limpar(trilho);
      controles.hidden = true;
      mostrarAviso(areaMensagem, 'info', 'Carregando os ativos…');
    }
    try {
      const painel = await api.painel();
      if (!montada || minha !== sequencia) {
        return; // saiu da tela, ou já existe uma resposta mais nova
      }
      ativos = Array.isArray(painel?.ativos) ? painel.ativos : [];
      textoDoAviso.textContent = painel?.aviso || AVISO_PADRAO;
      desenharTodos();
    } catch (erro) {
      if (!montada || minha !== sequencia || silencioso) {
        return; // numa atualização em segundo plano, mantém o que já está na tela
      }
      limpar(areaMensagem);
      const { texto, linhas } = descreverErro(erro);
      acrescentar(areaMensagem,
        aviso('erro', texto, linhas),
        el('button', { type: 'button', classe: 'botao botao-secundario', texto: 'Tentar de novo', onclick: () => carregar() }));
    }
  }

  function agendarAtualizacao() {
    window.clearTimeout(atrasoDaAtualizacao);
    atrasoDaAtualizacao = window.setTimeout(() => carregar({ silencioso: true }), ATRASO_DA_ATUALIZACAO_MS);
  }

  function receberCotacao(cotacao) {
    const resultado = aplicarCotacao(ativos, cotacao);
    if (resultado.acao === 'atualizado') {
      ativos = resultado.ativos;
      desenharCartao(resultado.indice, resultado.sentido === 'neutro' ? null : resultado.sentido);
      agendarAtualizacao();
    } else if (resultado.acao === 'desconhecido') {
      agendarAtualizacao();
    }
  }

  const conexao = criarConexao({
    criarSocket: criarSocketDoNavegador,
    aoStatus: atualizarStatus,
    aoCotacao: receberCotacao,
    aoReconectar: () => carregar({ silencioso: true }),
  });

  function aoMudarVisibilidade() {
    if (document.visibilityState === 'visible') {
      conexao.reconectarAgora();
    }
  }
  const aoVoltarAInternet = () => conexao.reconectarAgora();

  secao.addEventListener('pointerenter', () => { pausa.porInteracao = true; atualizarBotaoDePausa(); });
  secao.addEventListener('pointerleave', () => { pausa.porInteracao = false; atualizarBotaoDePausa(); });
  secao.addEventListener('focusin', () => { pausa.porInteracao = true; atualizarBotaoDePausa(); });
  secao.addEventListener('focusout', (evento) => {
    if (!secao.contains(evento.relatedTarget)) {
      pausa.porInteracao = false;
      atualizarBotaoDePausa();
    }
  });
  trilho.addEventListener('scroll', () => {
    if (!rolagemPendente) {
      rolagemPendente = true;
      window.requestAnimationFrame(() => {
        rolagemPendente = false;
        if (montada) {
          atualizarPosicao();
        }
      });
    }
  }, { passive: true });
  document.addEventListener('visibilitychange', aoMudarVisibilidade);
  window.addEventListener('online', aoVoltarAInternet);

  acrescentar(raiz, secao);
  atualizarStatus('conectando');
  atualizarBotaoDePausa();
  carregar();
  conexao.iniciar();
  agendarRotacao();

  return () => {
    montada = false;
    conexao.encerrar();
    window.clearTimeout(atrasoDaAtualizacao);
    window.clearTimeout(temporizadorDoCarrossel);
    document.removeEventListener('visibilitychange', aoMudarVisibilidade);
    window.removeEventListener('online', aoVoltarAInternet);
  };
}
