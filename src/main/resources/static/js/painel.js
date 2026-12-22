import { sentidoDaVariacao } from './formatacao.js';

export const CAMINHO_DO_SOCKET = '/ws/cotacoes';

export const INTERVALO_DO_CARROSSEL_MS = 6000;
// a coleta traz vários ativos em sequência: espera juntar antes de rebuscar o painel
export const ATRASO_DA_ATUALIZACAO_MS = 3000;

export const ESPERA_BASE_MS = 1000;
export const ESPERA_MAXIMA_MS = 30_000;
// o servidor manda PULSO a cada 25 s; sem mensagem por esse tempo a conexão é considerada morta
export const LIMITE_SEM_SINAL_MS = 70_000;

// mesmo valor do gap no CSS (1rem)
export const LACUNA_DOS_CARTOES_PX = 16;

export function urlDoSocket(enderecoDaPagina) {
  try {
    const url = new URL(CAMINHO_DO_SOCKET, enderecoDaPagina);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') {
      return null;
    }
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:';
    return url.toString();
  } catch {
    return null;
  }
}

// o sorteio de até 20% evita que todos os navegadores voltem juntos
export function proximaEspera(tentativa, { base = ESPERA_BASE_MS, maximo = ESPERA_MAXIMA_MS, aleatorio = Math.random } = {}) {
  const expoente = Math.min(Math.max(0, Math.trunc(Number(tentativa)) || 0), 20);
  const bruta = Math.min(maximo, base * 2 ** expoente);
  return Math.round(bruta * (1 - 0.2 * aleatorio()));
}

const STATUS_DA_CONEXAO = {
  conectando: { texto: 'Conectando…', tipo: 'aguardando' },
  conectado: { texto: 'Atualização automática ligada', tipo: 'ligado' },
  reconectando: { texto: 'Reconectando…', tipo: 'aguardando' },
  indisponivel: { texto: 'Atualização automática indisponível', tipo: 'desligado' },
};

export function descreverStatus(status) {
  return STATUS_DA_CONEXAO[status] ?? STATUS_DA_CONEXAO.indisponivel;
}

// criarSocket devolve null se o navegador não tem WebSocket;
// aoReconectar existe porque pode ter passado cotação enquanto a conexão estava fora
export function criarConexao({
  criarSocket,
  aoStatus = () => {},
  aoCotacao = () => {},
  aoReconectar = () => {},
  agendar = (acao, ms) => setTimeout(acao, ms),
  cancelar = (id) => clearTimeout(id),
  aleatorio = Math.random,
}) {
  let socket = null;
  let tentativas = 0;
  let encerrada = true;
  let precisaAtualizar = false;
  let temporizadorDaTentativa = null;
  let temporizadorDoSinal = null;
  let statusAtual = null;

  function mudarStatus(novo) {
    if (novo !== statusAtual) {
      statusAtual = novo;
      aoStatus(novo);
    }
  }

  function soltar(alvo) {
    if (!alvo) {
      return;
    }
    alvo.onopen = null;
    alvo.onmessage = null;
    alvo.onclose = null;
    alvo.onerror = null;
    try {
      alvo.close();
    } catch {
      // já estava fechado
    }
  }

  function vigiarSinal(alvo) {
    cancelar(temporizadorDoSinal);
    temporizadorDoSinal = agendar(() => {
      // a rede pode cair sem o navegador perceber
      if (socket === alvo) {
        tratarQueda(alvo);
      }
    }, LIMITE_SEM_SINAL_MS);
  }

  function tratarMensagem(dados) {
    if (typeof dados !== 'string') {
      return;
    }
    let mensagem;
    try {
      mensagem = JSON.parse(dados);
    } catch {
      return;
    }
    const cotacao = mensagem?.cotacao;
    if (mensagem?.tipo === 'COTACAO' && typeof cotacao?.ticker === 'string' && Number.isFinite(cotacao.preco)) {
      aoCotacao(cotacao);
    }
  }

  function agendarNovaTentativa() {
    precisaAtualizar = true;
    mudarStatus('reconectando');
    temporizadorDaTentativa = agendar(conectar, proximaEspera(tentativas, { aleatorio }));
    tentativas += 1;
  }

  function tratarQueda(alvo) {
    if (alvo !== socket) {
      return; // evento de uma conexão que já foi trocada
    }
    soltar(alvo);
    socket = null;
    cancelar(temporizadorDoSinal);
    if (!encerrada) {
      agendarNovaTentativa();
    }
  }

  function conectar() {
    temporizadorDaTentativa = null;
    if (encerrada) {
      return;
    }
    let novo;
    try {
      novo = criarSocket();
    } catch {
      agendarNovaTentativa();
      return;
    }
    if (!novo) {
      mudarStatus('indisponivel');
      return;
    }
    socket = novo;
    novo.onopen = () => {
      if (socket !== novo) {
        return;
      }
      tentativas = 0;
      mudarStatus('conectado');
      vigiarSinal(novo);
      if (precisaAtualizar) {
        precisaAtualizar = false;
        aoReconectar();
      }
    };
    novo.onmessage = (evento) => {
      if (socket !== novo) {
        return;
      }
      vigiarSinal(novo);
      tratarMensagem(evento?.data);
    };
    novo.onclose = () => tratarQueda(novo);
    novo.onerror = () => {
      // o navegador chama onclose logo em seguida; a reconexão é feita lá
    };
  }

  return {
    iniciar() {
      if (!encerrada) {
        return;
      }
      encerrada = false;
      tentativas = 0;
      mudarStatus('conectando');
      conectar();
    },
    reconectarAgora() {
      if (encerrada || temporizadorDaTentativa === null) {
        return;
      }
      cancelar(temporizadorDaTentativa);
      tentativas = 0;
      conectar();
    },
    encerrar() {
      encerrada = true;
      cancelar(temporizadorDaTentativa);
      cancelar(temporizadorDoSinal);
      temporizadorDaTentativa = null;
      const atual = socket;
      socket = null;
      soltar(atual);
    },
  };
}

// estatísticas e gráfico só mudam na próxima busca do painel
export function aplicarCotacao(ativos, cotacao) {
  if (cotacao?.tipo === 'MOEDA') {
    return { ativos, acao: 'ignorado' };
  }
  const indice = ativos.findIndex((ativo) => ativo.ticker === cotacao.ticker);
  if (indice < 0) {
    return { ativos, acao: 'desconhecido' };
  }
  const atual = ativos[indice];
  const maisNova = new Date(cotacao.cotadoEm).getTime();
  const mostrada = new Date(atual.cotadoEm).getTime();
  if (Number.isFinite(maisNova) && Number.isFinite(mostrada)
    && (maisNova < mostrada || (maisNova === mostrada && cotacao.preco === atual.preco))) {
    return { ativos, acao: 'ignorado' };
  }
  const atualizado = {
    ...atual,
    preco: cotacao.preco,
    variacaoPercentual: Number.isFinite(cotacao.variacaoPercentual) ? cotacao.variacaoPercentual : null,
    volume: Number.isFinite(cotacao.volume) ? cotacao.volume : null,
    cotadoEm: cotacao.cotadoEm,
    desatualizada: cotacao.desatualizada === true,
  };
  const copia = ativos.slice();
  copia[indice] = atualizado;
  return { ativos: copia, acao: 'atualizado', indice, sentido: sentidoDaVariacao(cotacao.preco - atual.preco) };
}

// passo = largura do cartão + lacuna
export function quantidadeVisivel({ larguraVisivel, passo, total, lacuna = LACUNA_DOS_CARTOES_PX }) {
  if (!(passo > 0) || !(total > 0)) {
    return 1;
  }
  return Math.min(total, Math.max(1, Math.floor((larguraVisivel + lacuna) / passo)));
}

export function indiceMaximo({ total, larguraVisivel, passo, lacuna = LACUNA_DOS_CARTOES_PX }) {
  if (!(total > 0)) {
    return 0;
  }
  return Math.max(0, total - quantidadeVisivel({ larguraVisivel, passo, total, lacuna }));
}

export function indiceDoCartao({ rolagem, passo, maximo }) {
  if (!(passo > 0) || !(maximo > 0)) {
    return 0;
  }
  return Math.min(maximo, Math.max(0, Math.round(rolagem / passo)));
}

export function proximoIndice({ atual, maximo, sentido }) {
  if (!(maximo > 0)) {
    return 0;
  }
  const alvo = atual + sentido;
  if (alvo > maximo) {
    return 0;
  }
  return alvo < 0 ? maximo : alvo;
}

export function descreverPosicao({ indice, visiveis, total }) {
  if (!(total > 0)) {
    return '';
  }
  const primeiro = indice + 1;
  const ultimo = Math.min(total, indice + Math.max(1, visiveis));
  return primeiro >= ultimo ? `${primeiro} de ${total}` : `${primeiro}–${ultimo} de ${total}`;
}

export function deveAvancarSozinho({ pausadoPelaPessoa, pausadoPorInteracao, abaVisivel, maximo }) {
  return !pausadoPelaPessoa && !pausadoPorInteracao && abaVisivel === true && maximo > 0;
}
