// rotas no "#" pra o F5 funcionar sem o servidor conhecer as rotas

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
