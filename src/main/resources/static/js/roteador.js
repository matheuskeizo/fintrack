// rotas pelo "#" da URL (#/carteira): a página é uma só, então o servidor não precisa conhecer as rotas e o F5 funciona

export function analisarHash(hash) {
  const texto = String(hash ?? '').replace(/^#\/?/, '');
  const [nome = '', ...resto] = texto.split('/');
  let parametro = resto.length > 0 ? resto.join('/') : null;
  if (parametro !== null) {
    try {
      parametro = decodeURIComponent(parametro);
    } catch {
      // mantém o texto como veio se o "%" estiver malformado
    }
  }
  return { nome: nome.toLowerCase(), parametro };
}

export const ROTA_PADRAO = 'cotacoes';
export const ROTA_DE_LOGIN = 'entrar';
export const ROTA_APOS_LOGIN = 'carteira';

// rota desconhecida vai pra padrão; protegida sem login vai pro login (guardando o destino);
// quem já entrou e abre o login vai pra carteira
export function decidirRota({ nome, parametro }, rotas, sessaoAtiva) {
  const rota = rotas[nome];
  if (!rota) {
    return { acao: 'redirecionar', para: ROTA_PADRAO };
  }
  if (rota.protegida && !sessaoAtiva) {
    return { acao: 'redirecionar', para: ROTA_DE_LOGIN, destino: nome };
  }
  if (rota.soDeslogado && sessaoAtiva) {
    return { acao: 'redirecionar', para: ROTA_APOS_LOGIN };
  }
  return { acao: 'mostrar', nome, parametro };
}
