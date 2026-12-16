// ponto de entrada: liga sessão, api, roteador e telas

import { criarApi } from './api.js';
import { criarSessao } from './sessao.js';
import { analisarHash, decidirRota, ROTA_APOS_LOGIN, ROTA_DE_LOGIN, ROTA_PADRAO } from './roteador.js';
import { montarAlertas } from './telas/alertas.js';
import { montarCarteira } from './telas/carteira.js';
import { montarCotacoes } from './telas/cotacoes.js';
import { montarEntrar } from './telas/entrar.js';
import { montarHistorico } from './telas/historico.js';

const TITULOS = {
  cotacoes: 'Cotações',
  carteira: 'Carteira',
  historico: 'Histórico e imposto',
  alertas: 'Alertas',
  entrar: 'Acesso',
};

function obterArmazenamento() {
  try {
    const teste = 'fintrack.teste';
    window.sessionStorage.setItem(teste, '1');
    window.sessionStorage.removeItem(teste);
    return window.sessionStorage;
  } catch {
    return null; // modo privado/bloqueado: a sessão fica só na memória
  }
}

const principal = document.getElementById('conteudo');
const linkEntrar = document.getElementById('link-entrar');
const botaoSair = document.getElementById('botao-sair');
const menu = document.getElementById('menu');

const sessao = criarSessao({ armazenamento: obterArmazenamento() });
let desmontarTelaAtual = null;
let destinoAposLogin = null;
let motivoDoLogin = null;

const api = criarApi({
  sessao,
  aoSessaoExpirar: () => {
    motivoDoLogin = 'Sua sessão expirou. Entre novamente.';
    atualizarMenu();
    irPara(ROTA_DE_LOGIN);
  },
});

const rotas = {
  cotacoes: { protegida: false, montar: (contexto) => montarCotacoes({ ...contexto, api }) },
  carteira: { protegida: true, montar: (contexto) => montarCarteira({ ...contexto, api }) },
  historico: { protegida: true, montar: (contexto) => montarHistorico({ ...contexto, api }) },
  alertas: { protegida: true, montar: (contexto) => montarAlertas({ ...contexto, api }) },
  entrar: {
    protegida: false,
    soDeslogado: true,
    montar: (contexto) => montarEntrar({
      ...contexto,
      api,
      motivo: motivoDoLogin,
      aoEntrar: () => {
        motivoDoLogin = null;
        const destino = destinoAposLogin ?? ROTA_APOS_LOGIN;
        destinoAposLogin = null;
        atualizarMenu();
        irPara(destino);
      },
    }),
  },
};

function irPara(nome) {
  const destino = `#/${nome}`;
  if (window.location.hash === destino) {
    mostrarRotaAtual(); // mesmo endereço: o navegador não dispara "hashchange", então redesenhamos à mão
  } else {
    window.location.hash = destino;
  }
}

function atualizarMenu() {
  const logada = sessao.ativa();
  linkEntrar.hidden = logada;
  botaoSair.hidden = !logada;
  for (const link of menu.querySelectorAll('a[data-rota]')) {
    const atual = analisarHash(window.location.hash).nome === link.dataset.rota;
    if (atual) {
      link.setAttribute('aria-current', 'page');
    } else {
      link.removeAttribute('aria-current');
    }
    link.hidden = rotas[link.dataset.rota]?.protegida === true && !logada;
  }
}

function mostrarRotaAtual() {
  const pedida = analisarHash(window.location.hash);
  const decisao = decidirRota(pedida, rotas, sessao.ativa());

  if (decisao.acao === 'redirecionar') {
    if (decisao.destino) {
      destinoAposLogin = decisao.destino;
      motivoDoLogin = 'Entre para acessar essa página.';
    }
    irPara(decisao.para);
    return;
  }

  if (desmontarTelaAtual) {
    desmontarTelaAtual();
    desmontarTelaAtual = null;
  }
  principal.replaceChildren();
  desmontarTelaAtual = rotas[decisao.nome].montar({ raiz: principal, parametro: decisao.parametro });
  document.title = `${TITULOS[decisao.nome]} · FinTrack`;
  atualizarMenu();
  principal.focus({ preventScroll: true });
  window.scrollTo(0, 0);
}

botaoSair.addEventListener('click', () => {
  sessao.encerrar();
  motivoDoLogin = null;
  destinoAposLogin = null;
  atualizarMenu();
  irPara(ROTA_PADRAO);
});

window.addEventListener('hashchange', mostrarRotaAtual);
mostrarRotaAtual();
