import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  aplicarCotacao, criarConexao, descreverPosicao, descreverStatus, deveAvancarSozinho, ESPERA_MAXIMA_MS,
  indiceDoCartao, indiceMaximo, LIMITE_SEM_SINAL_MS, proximaEspera, proximoIndice, quantidadeVisivel, urlDoSocket,
} from '../../main/resources/static/js/painel.js';

test('http vira ws e https vira wss, no mesmo servidor e na mesma porta', () => {
  assert.equal(urlDoSocket('http://localhost:8080/'), 'ws://localhost:8080/ws/cotacoes');
  assert.equal(urlDoSocket('https://fintrack.exemplo.com.br/'), 'wss://fintrack.exemplo.com.br/ws/cotacoes');
});

test('o endereço do WebSocket ignora o # e a consulta da página', () => {
  assert.equal(urlDoSocket('http://localhost:8080/?x=1#/cotacoes/PETR4'), 'ws://localhost:8080/ws/cotacoes');
});

test('página aberta como arquivo ou endereço inválido: sem WebSocket', () => {
  assert.equal(urlDoSocket('file:///tmp/index.html'), null);
  assert.equal(urlDoSocket('isto não é endereço'), null);
});

test('a espera dobra a cada falha e para em 30 segundos', () => {
  const semSorteio = { aleatorio: () => 0 };

  assert.deepEqual(
    [0, 1, 2, 3, 4, 5, 6, 10].map((tentativa) => proximaEspera(tentativa, semSorteio)),
    [1000, 2000, 4000, 8000, 16_000, 30_000, 30_000, 30_000]);
});

test('o sorteio tira no máximo 20% e nunca passa do limite', () => {
  assert.equal(proximaEspera(0, { aleatorio: () => 0.5 }), 900);
  assert.equal(proximaEspera(2, { aleatorio: () => 0.999 }), 3201);
  for (let tentativa = 0; tentativa < 30; tentativa += 1) {
    assert.ok(proximaEspera(tentativa) <= ESPERA_MAXIMA_MS);
  }
});

test('tentativa estranha vira a primeira', () => {
  const semSorteio = { aleatorio: () => 0 };

  assert.equal(proximaEspera(-3, semSorteio), 1000);
  assert.equal(proximaEspera(Number.NaN, semSorteio), 1000);
  assert.equal(proximaEspera(undefined, semSorteio), 1000);
});

test('rótulos do indicador de conexão', () => {
  assert.equal(descreverStatus('conectado').tipo, 'ligado');
  assert.match(descreverStatus('conectado').texto, /ligada/);
  assert.equal(descreverStatus('reconectando').tipo, 'aguardando');
  assert.equal(descreverStatus('conectando').tipo, 'aguardando');
  assert.equal(descreverStatus('indisponivel').tipo, 'desligado');
  assert.equal(descreverStatus('qualquer coisa').tipo, 'desligado');
});

class SocketFalso {
  constructor() {
    this.fechado = false;
    this.onopen = null;
    this.onmessage = null;
    this.onclose = null;
    this.onerror = null;
  }

  close() {
    this.fechado = true;
  }

  abrir() {
    this.onopen?.();
  }

  receber(corpo) {
    this.onmessage?.({ data: typeof corpo === 'string' ? corpo : JSON.stringify(corpo) });
  }

  cair() {
    this.onerror?.();
    this.onclose?.();
  }
}

// relógio de mentira: avancar(ms) roda o que estiver agendado até aquele instante
function montarConexao({ criar } = {}) {
  const sockets = [];
  const eventos = { status: [], cotacoes: [], reconexoes: 0 };
  let agora = 0;
  let proximoId = 1;
  const agendados = new Map();

  const conexao = criarConexao({
    criarSocket: criar ?? (() => {
      const socket = new SocketFalso();
      sockets.push(socket);
      return socket;
    }),
    aoStatus: (status) => eventos.status.push(status),
    aoCotacao: (cotacao) => eventos.cotacoes.push(cotacao),
    aoReconectar: () => { eventos.reconexoes += 1; },
    agendar: (acao, ms) => {
      const id = proximoId;
      proximoId += 1;
      agendados.set(id, { acao, quando: agora + ms });
      return id;
    },
    cancelar: (id) => agendados.delete(id),
    aleatorio: () => 0,
  });

  function avancar(ms) {
    const limite = agora + ms;
    for (;;) {
      const [id, proximo] = [...agendados.entries()].sort((a, b) => a[1].quando - b[1].quando)[0] ?? [];
      if (!proximo || proximo.quando > limite) {
        break;
      }
      agora = proximo.quando;
      agendados.delete(id);
      proximo.acao();
    }
    agora = limite;
  }

  return { conexao, sockets, eventos, avancar, pendentes: () => agendados.size };
}

const cotacao = (ticker, preco, extra = {}) => ({
  ticker, nome: `${ticker} SA`, tipo: 'ACAO', preco, variacaoPercentual: 1.5, volume: 1000,
  cotadoEm: '2026-11-26T17:00:00Z', fonte: 'brapi', desatualizada: false, ...extra,
});

test('conecta ao iniciar e avisa quando abre', () => {
  const { conexao, sockets, eventos } = montarConexao();

  conexao.iniciar();
  assert.deepEqual(eventos.status, ['conectando']);
  assert.equal(sockets.length, 1);

  sockets[0].abrir();
  assert.deepEqual(eventos.status, ['conectando', 'conectado']);
  assert.equal(eventos.reconexoes, 0, 'primeira conexão não é "reconexão"');
});

test('repassa a cotação das mensagens COTACAO e ignora o PULSO', () => {
  const { conexao, sockets, eventos } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  sockets[0].receber({ tipo: 'PULSO' });
  sockets[0].receber({ tipo: 'COTACAO', cotacao: cotacao('PETR4', 40) });

  assert.equal(eventos.cotacoes.length, 1);
  assert.equal(eventos.cotacoes[0].ticker, 'PETR4');
});

test('mensagem estranha não derruba nada', () => {
  const { conexao, sockets, eventos } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  sockets[0].receber('isto não é JSON');
  sockets[0].receber('null');
  sockets[0].receber({ tipo: 'COTACAO' });
  sockets[0].receber({ tipo: 'COTACAO', cotacao: { ticker: 'PETR4', preco: 'caro' } });
  sockets[0].receber({ tipo: 'COTACAO', cotacao: { ticker: 7, preco: 40 } });
  sockets[0].receber({ tipo: 'OUTRA', cotacao: cotacao('PETR4', 40) });
  sockets[0].onmessage({ data: new Uint8Array([1, 2, 3]) });
  sockets[0].onmessage({});

  assert.deepEqual(eventos.cotacoes, []);
});

test('quando cai, tenta de novo com espera crescente e, ao voltar, pede para atualizar o painel', () => {
  const { conexao, sockets, eventos, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  sockets[0].cair();
  assert.deepEqual(eventos.status, ['conectando', 'conectado', 'reconectando']);
  assert.equal(sockets.length, 1);

  avancar(999);
  assert.equal(sockets.length, 1, 'ainda esperando 1 s');
  avancar(1);
  assert.equal(sockets.length, 2);

  sockets[1].cair(); // a segunda tentativa também falha: espera 2 s
  avancar(1999);
  assert.equal(sockets.length, 2);
  avancar(1);
  assert.equal(sockets.length, 3);

  sockets[2].abrir();
  assert.equal(eventos.status.at(-1), 'conectado');
  assert.equal(eventos.reconexoes, 1);
});

test('depois de reconectar, a próxima queda volta a esperar 1 segundo', () => {
  const { conexao, sockets, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].cair();
  avancar(1000);
  sockets[1].cair();
  avancar(2000);
  sockets[2].abrir();

  sockets[2].cair();
  avancar(1000);

  assert.equal(sockets.length, 4);
});

test('se o servidor estava fora do ar desde o começo, a primeira conexão também pede atualização', () => {
  const { conexao, sockets, eventos, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].cair();
  avancar(1000);

  sockets[1].abrir();

  assert.equal(eventos.reconexoes, 1);
});

test('um socket antigo não interfere no novo', () => {
  const { conexao, sockets, eventos, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();
  const antigo = sockets[0];
  antigo.cair();
  avancar(1000);
  sockets[1].abrir();

  antigo.onclose?.();
  antigo.onmessage?.({ data: JSON.stringify({ tipo: 'COTACAO', cotacao: cotacao('PETR4', 1) }) });

  assert.equal(sockets.length, 2);
  assert.deepEqual(eventos.cotacoes, []);
  assert.equal(eventos.status.at(-1), 'conectado');
  assert.equal(antigo.fechado, true);
});

test('sem sinal por mais de 70 segundos, troca a conexão (ela pode ter morrido sem avisar)', () => {
  const { conexao, sockets, eventos, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  avancar(LIMITE_SEM_SINAL_MS - 1);
  assert.equal(sockets.length, 1);
  avancar(1);

  assert.equal(sockets[0].fechado, true);
  assert.equal(eventos.status.at(-1), 'reconectando');
  avancar(1000);
  assert.equal(sockets.length, 2);
});

test('cada mensagem (inclusive o PULSO) renova o prazo do sinal', () => {
  const { conexao, sockets, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  for (let i = 0; i < 6; i += 1) {
    avancar(25_000);
    sockets[0].receber({ tipo: 'PULSO' });
  }

  assert.equal(sockets.length, 1);
  assert.equal(sockets[0].fechado, false);
});

test('encerrar fecha o socket e cancela tudo: nada de reconectar depois', () => {
  const { conexao, sockets, eventos, avancar, pendentes } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  conexao.encerrar();
  sockets[0].onclose?.();
  avancar(10 * 60_000);

  assert.equal(sockets[0].fechado, true);
  assert.equal(sockets.length, 1);
  assert.equal(pendentes(), 0);
  assert.equal(eventos.status.at(-1), 'conectado', 'depois de encerrar não há novos avisos');
});

test('encerrar no meio da espera cancela a nova tentativa', () => {
  const { conexao, sockets, avancar, pendentes } = montarConexao();
  conexao.iniciar();
  sockets[0].cair();

  conexao.encerrar();
  avancar(60_000);

  assert.equal(sockets.length, 1);
  assert.equal(pendentes(), 0);
});

test('reconectarAgora pula a espera e zera a contagem', () => {
  const { conexao, sockets, avancar } = montarConexao();
  conexao.iniciar();
  sockets[0].cair();
  avancar(1000);
  sockets[1].cair();

  conexao.reconectarAgora();
  assert.equal(sockets.length, 3);

  sockets[2].cair();
  avancar(1000);
  assert.equal(sockets.length, 4, 'a espera voltou a ser de 1 s');
});

test('reconectarAgora não faz nada se já está conectado ou encerrado', () => {
  const { conexao, sockets } = montarConexao();
  conexao.iniciar();
  sockets[0].abrir();

  conexao.reconectarAgora();
  assert.equal(sockets.length, 1);

  conexao.encerrar();
  conexao.reconectarAgora();
  assert.equal(sockets.length, 1);
});

test('navegador sem WebSocket: fica indisponível e não insiste', () => {
  const { conexao, eventos, avancar, pendentes } = montarConexao({ criar: () => null });

  conexao.iniciar();
  avancar(5 * 60_000);

  assert.deepEqual(eventos.status, ['conectando', 'indisponivel']);
  assert.equal(pendentes(), 0);
});

test('se criar o socket lança erro, tenta de novo mais tarde', () => {
  let tentativas = 0;
  const sockets = [];
  const { conexao, eventos, avancar } = montarConexao({
    criar: () => {
      tentativas += 1;
      if (tentativas === 1) {
        throw new Error('endereço inválido');
      }
      const socket = new SocketFalso();
      sockets.push(socket);
      return socket;
    },
  });

  conexao.iniciar();
  assert.equal(eventos.status.at(-1), 'reconectando');
  avancar(1000);
  sockets[0].abrir();

  assert.equal(eventos.status.at(-1), 'conectado');
});

test('iniciar duas vezes não abre dois sockets', () => {
  const { conexao, sockets } = montarConexao();

  conexao.iniciar();
  conexao.iniciar();

  assert.equal(sockets.length, 1);
});

const painel = () => [
  { ticker: 'PETR4', preco: 40, variacaoPercentual: 0.5, volume: 10, cotadoEm: '2026-11-26T16:00:00Z', desatualizada: true, serie: [1], estatisticas: { pregoes: 1 } },
  { ticker: 'VALE3', preco: 60, variacaoPercentual: -1, volume: 20, cotadoEm: '2026-11-26T16:00:00Z', desatualizada: false },
];

test('atualiza só o cartão do ativo e devolve uma lista nova', () => {
  const antes = painel();

  const resultado = aplicarCotacao(antes, cotacao('PETR4', 41, { variacaoPercentual: 2.5, volume: 99 }));

  assert.equal(resultado.acao, 'atualizado');
  assert.equal(resultado.indice, 0);
  assert.equal(resultado.sentido, 'positivo');
  assert.equal(resultado.ativos[0].preco, 41);
  assert.equal(resultado.ativos[0].variacaoPercentual, 2.5);
  assert.equal(resultado.ativos[0].volume, 99);
  assert.equal(resultado.ativos[0].cotadoEm, '2026-11-26T17:00:00Z');
  assert.equal(resultado.ativos[0].desatualizada, false);
  assert.deepEqual(resultado.ativos[0].serie, [1], 'gráfico e estatísticas continuam até a próxima busca');
  assert.equal(resultado.ativos[1], antes[1]);
  assert.equal(antes[0].preco, 40, 'a lista original não muda');
  assert.notEqual(resultado.ativos, antes);
});

test('o sentido da mudança de preço: positivo, negativo ou neutro', () => {
  assert.equal(aplicarCotacao(painel(), cotacao('PETR4', 39)).sentido, 'negativo');
  assert.equal(aplicarCotacao(painel(), cotacao('PETR4', 40)).sentido, 'neutro');
});

test('campos ausentes na cotação viram nulos no cartão', () => {
  const resultado = aplicarCotacao(painel(), cotacao('PETR4', 41, { variacaoPercentual: null, volume: undefined }));

  assert.equal(resultado.ativos[0].variacaoPercentual, null);
  assert.equal(resultado.ativos[0].volume, null);
});

test('ativo que o painel não mostra: pede para buscar o painel de novo', () => {
  const antes = painel();

  const resultado = aplicarCotacao(antes, cotacao('ITUB4', 35));

  assert.equal(resultado.acao, 'desconhecido');
  assert.equal(resultado.ativos, antes);
});

test('o dólar não entra no painel e não pede busca nova', () => {
  const resultado = aplicarCotacao(painel(), cotacao('USD-BRL', 5.4, { tipo: 'MOEDA' }));

  assert.equal(resultado.acao, 'ignorado');
});

test('cotação mais velha que a do cartão é ignorada (mensagens fora de ordem)', () => {
  const resultado = aplicarCotacao(painel(), cotacao('PETR4', 10, { cotadoEm: '2026-11-26T15:00:00Z' }));

  assert.equal(resultado.acao, 'ignorado');
});

test('cotação com o mesmo horário, mas preço diferente, é aceita (o preço pode ter sido corrigido)', () => {
  const resultado = aplicarCotacao(painel(), cotacao('PETR4', 41, { cotadoEm: '2026-11-26T16:00:00Z' }));

  assert.equal(resultado.acao, 'atualizado');
});

test('cotação idêntica à que o cartão já mostra não troca nada nem pede busca nova', () => {
  const antes = painel();

  const resultado = aplicarCotacao(antes, cotacao('PETR4', 40, { cotadoEm: '2026-11-26T16:00:00Z' }));

  assert.equal(resultado.acao, 'ignorado');
  assert.equal(resultado.ativos, antes);
});

// Cartões de 320 px com 16 px de lacuna: passo de 336.
const PASSO = 336;

test('quantos cartões cabem inteiros na área visível', () => {
  assert.equal(quantidadeVisivel({ larguraVisivel: 358, passo: PASSO, total: 8 }), 1);
  assert.equal(quantidadeVisivel({ larguraVisivel: 688, passo: PASSO, total: 8 }), 2);
  assert.equal(quantidadeVisivel({ larguraVisivel: 1008, passo: PASSO, total: 8 }), 3);
  assert.equal(quantidadeVisivel({ larguraVisivel: 5000, passo: PASSO, total: 2 }), 2, 'nunca mais que o total');
  assert.equal(quantidadeVisivel({ larguraVisivel: 100, passo: PASSO, total: 8 }), 1, 'no mínimo um');
  assert.equal(quantidadeVisivel({ larguraVisivel: 1000, passo: 0, total: 8 }), 1);
});

test('maior índice da ponta esquerda: os últimos cartões já aparecem', () => {
  assert.equal(indiceMaximo({ total: 8, larguraVisivel: 1008, passo: PASSO }), 5);
  assert.equal(indiceMaximo({ total: 8, larguraVisivel: 358, passo: PASSO }), 7);
  assert.equal(indiceMaximo({ total: 2, larguraVisivel: 1008, passo: PASSO }), 0, 'tudo cabe: não há o que girar');
  assert.equal(indiceMaximo({ total: 0, larguraVisivel: 1008, passo: PASSO }), 0);
});

test('índice do cartão pela posição da rolagem, sem passar do máximo', () => {
  assert.equal(indiceDoCartao({ rolagem: 0, passo: PASSO, maximo: 5 }), 0);
  assert.equal(indiceDoCartao({ rolagem: 340, passo: PASSO, maximo: 5 }), 1);
  assert.equal(indiceDoCartao({ rolagem: 1000, passo: PASSO, maximo: 5 }), 3);
  assert.equal(indiceDoCartao({ rolagem: 99_999, passo: PASSO, maximo: 5 }), 5);
  assert.equal(indiceDoCartao({ rolagem: -50, passo: PASSO, maximo: 5 }), 0);
  assert.equal(indiceDoCartao({ rolagem: 500, passo: 0, maximo: 5 }), 0);
  assert.equal(indiceDoCartao({ rolagem: 500, passo: PASSO, maximo: 0 }), 0);
});

test('próximo e anterior dão a volta nas pontas', () => {
  assert.equal(proximoIndice({ atual: 0, maximo: 5, sentido: 1 }), 1);
  assert.equal(proximoIndice({ atual: 4, maximo: 5, sentido: 1 }), 5);
  assert.equal(proximoIndice({ atual: 5, maximo: 5, sentido: 1 }), 0, 'passou do último: volta ao primeiro');
  assert.equal(proximoIndice({ atual: 0, maximo: 5, sentido: -1 }), 5, 'antes do primeiro: vai ao último');
  assert.equal(proximoIndice({ atual: 3, maximo: 5, sentido: -1 }), 2);
  assert.equal(proximoIndice({ atual: 0, maximo: 0, sentido: 1 }), 0);
});

test('texto da posição do carrossel', () => {
  assert.equal(descreverPosicao({ indice: 0, visiveis: 3, total: 8 }), '1–3 de 8');
  assert.equal(descreverPosicao({ indice: 5, visiveis: 3, total: 8 }), '6–8 de 8');
  assert.equal(descreverPosicao({ indice: 2, visiveis: 1, total: 8 }), '3 de 8');
  assert.equal(descreverPosicao({ indice: 0, visiveis: 3, total: 2 }), '1–2 de 2');
  assert.equal(descreverPosicao({ indice: 0, visiveis: 3, total: 1 }), '1 de 1');
  assert.equal(descreverPosicao({ indice: 0, visiveis: 3, total: 0 }), '');
});

test('o carrossel só gira sozinho se ninguém pausou, ninguém usa, a aba está à vista e há o que girar', () => {
  const livre = { pausadoPelaPessoa: false, pausadoPorInteracao: false, abaVisivel: true, maximo: 5 };

  assert.equal(deveAvancarSozinho(livre), true);
  assert.equal(deveAvancarSozinho({ ...livre, pausadoPelaPessoa: true }), false);
  assert.equal(deveAvancarSozinho({ ...livre, pausadoPorInteracao: true }), false);
  assert.equal(deveAvancarSozinho({ ...livre, abaVisivel: false }), false);
  assert.equal(deveAvancarSozinho({ ...livre, maximo: 0 }), false);
});
