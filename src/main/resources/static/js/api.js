// cliente da API: um método por endpoint. fetch e sessão entram por parâmetro, então os testes rodam sem navegador nem servidor

// erro da API (ou falha de conexão), com os campos do application/problem+json
export class ErroDaApi extends Error {
  constructor({ status, codigo, mensagem, linhas = [] }) {
    super(mensagem);
    this.name = 'ErroDaApi';
    this.status = status;
    this.codigo = codigo;
    this.linhas = linhas;
  }
}

const MENSAGEM_PADRAO = {
  0: 'Não foi possível falar com o servidor. Verifique se a API está no ar e tente de novo.',
  401: 'Sua sessão expirou. Entre novamente.',
  403: 'Você não tem permissão para fazer isso.',
  404: 'Não encontrado.',
  429: 'Muitas requisições seguidas. Espere um minuto e tente de novo.',
  500: 'Erro interno do servidor. Tente de novo em instantes.',
  503: 'Serviço temporariamente indisponível. Tente de novo em instantes.',
};

export const SESSAO_EXPIRADA = 'SESSAO_EXPIRADA';
export const SEM_CONEXAO = 'SEM_CONEXAO';

// vira { texto, linhas } pronto pra mostrar na tela
export function descreverErro(erro) {
  if (erro instanceof ErroDaApi) {
    return { texto: erro.message, linhas: erro.linhas };
  }
  return { texto: 'Algo deu errado. Tente de novo.', linhas: [] };
}

function montarConsulta(parametros) {
  const consulta = new URLSearchParams();
  for (const [nome, valor] of Object.entries(parametros ?? {})) {
    if (valor !== undefined && valor !== null && valor !== '') {
      consulta.set(nome, String(valor));
    }
  }
  const texto = consulta.toString();
  return texto ? `?${texto}` : '';
}

async function lerCorpo(resposta) {
  if (resposta.status === 204) {
    return null;
  }
  const texto = await resposta.text();
  if (!texto) {
    return null;
  }
  try {
    return JSON.parse(texto);
  } catch {
    return null;
  }
}

function erroDaResposta(status, corpo) {
  const linhas = Array.isArray(corpo?.erros)
    ? corpo.erros.map((item) => `${item.campo}: ${item.mensagem}`)
    : [];
  const mensagem = corpo?.detail || corpo?.title || MENSAGEM_PADRAO[status] || `Erro ${status}.`;
  return new ErroDaApi({ status, codigo: corpo?.codigo ?? `HTTP_${status}`, mensagem, linhas });
}

export function criarApi({ sessao, buscar = (...argumentos) => globalThis.fetch(...argumentos), aoSessaoExpirar = () => {} }) {
  function sessaoExpirada() {
    sessao.encerrar();
    aoSessaoExpirar();
    return new ErroDaApi({ status: 401, codigo: SESSAO_EXPIRADA, mensagem: MENSAGEM_PADRAO[401] });
  }

  async function requisitar(metodo, caminho, { corpo, parametros, autenticada = false } = {}) {
    const cabecalhos = { Accept: 'application/json, application/problem+json' };
    if (autenticada) {
      const token = sessao.token();
      if (!token) {
        throw sessaoExpirada();
      }
      cabecalhos.Authorization = `Bearer ${token}`;
    }
    const opcoes = { method: metodo, headers: cabecalhos };
    if (corpo !== undefined) {
      cabecalhos['Content-Type'] = 'application/json';
      opcoes.body = JSON.stringify(corpo);
    }

    let resposta;
    try {
      resposta = await buscar(`${caminho}${montarConsulta(parametros)}`, opcoes);
    } catch {
      throw new ErroDaApi({ status: 0, codigo: SEM_CONEXAO, mensagem: MENSAGEM_PADRAO[0] });
    }

    const conteudo = await lerCorpo(resposta);
    if (resposta.ok) {
      return conteudo;
    }
    if (resposta.status === 401 && autenticada) {
      throw sessaoExpirada();
    }
    throw erroDaResposta(resposta.status, conteudo);
  }

  const ticker = (valor) => encodeURIComponent(valor);

  return {
    cotacao: (simbolo) => requisitar('GET', `/cotacoes/${ticker(simbolo)}`),
    dolar: () => requisitar('GET', '/cotacoes/dolar'),
    painel: () => requisitar('GET', '/cotacoes/painel'),
    historico: (simbolo, { de, ate, pagina, tamanho } = {}) =>
      requisitar('GET', `/cotacoes/${ticker(simbolo)}/historico`, { parametros: { de, ate, pagina, tamanho } }),
    variacao: (simbolo, periodo) =>
      requisitar('GET', `/cotacoes/${ticker(simbolo)}/variacao`, { parametros: { periodo } }),

    registrar: ({ nome, email, senha }) => requisitar('POST', '/auth/register', { corpo: { nome, email, senha } }),
    async entrar({ email, senha }) {
      const resposta = await requisitar('POST', '/auth/login', { corpo: { email, senha } });
      sessao.iniciar(resposta.token);
      return resposta;
    },

    carteira: ({ pagina, tamanho } = {}) =>
      requisitar('GET', '/carteira', { autenticada: true, parametros: { pagina, tamanho } }),
    resumo: () => requisitar('GET', '/carteira/resumo', { autenticada: true }),
    registrarTransacao: (transacao) =>
      requisitar('POST', '/carteira/transacoes', { autenticada: true, corpo: transacao }),

    corrigirTransacao: (id, transacao) =>
      requisitar('PUT', `/carteira/transacoes/${encodeURIComponent(id)}`, { autenticada: true, corpo: transacao }),
    excluirTransacao: (id) =>
      requisitar('DELETE', `/carteira/transacoes/${encodeURIComponent(id)}`, { autenticada: true }),

    transacoes: ({ ticker, tipo, de, ate, pagina, tamanho } = {}) =>
      requisitar('GET', '/carteira/transacoes', { autenticada: true, parametros: { ticker, tipo, de, ate, pagina, tamanho } }),
    impostos: ({ ano } = {}) => requisitar('GET', '/carteira/impostos', { autenticada: true, parametros: { ano } }),

    alertas: ({ pagina, tamanho } = {}) =>
      requisitar('GET', '/alertas', { autenticada: true, parametros: { pagina, tamanho } }),
    criarAlerta: (alerta) => requisitar('POST', '/alertas', { autenticada: true, corpo: alerta }),
    removerAlerta: (id) => requisitar('DELETE', `/alertas/${encodeURIComponent(id)}`, { autenticada: true }),
  };
}
