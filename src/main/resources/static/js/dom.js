// monta a tela sem escrever HTML dentro do JS. Texto vindo da API nunca é interpretado como HTML:
// tudo é createElement + textContent, então um "<script>" vira texto comum (evita XSS)

const NAMESPACE_SVG = 'http://www.w3.org/2000/svg';

function aplicarAtributos(no, atributos) {
  for (const [nome, valor] of Object.entries(atributos)) {
    if (valor === undefined || valor === null || valor === false) {
      continue;
    }
    if (nome === 'style') {
      // A política de segurança da página bloqueia estilo em linha. Use classes no CSS.
      throw new Error('Use classes CSS em vez do atributo style.');
    }
    if (nome === 'classe' || nome === 'class') {
      no.setAttribute('class', valor);
    } else if (nome === 'texto') {
      no.textContent = valor;
    } else if (nome.startsWith('on') && typeof valor === 'function') {
      no.addEventListener(nome.slice(2).toLowerCase(), valor);
    } else if (valor === true) {
      no.setAttribute(nome, '');
    } else {
      no.setAttribute(nome, String(valor));
    }
  }
}

function anexar(no, filhos) {
  for (const filho of filhos) {
    if (filho === null || filho === undefined || filho === false) {
      continue;
    }
    if (Array.isArray(filho)) {
      anexar(no, filho);
    } else if (typeof filho === 'object') {
      no.append(filho);
    } else {
      no.append(String(filho));
    }
  }
}

// ex.: el('p', { classe: 'aviso' }, 'Olá, ', el('strong', { texto: nome }))
export function el(tag, atributos = {}, ...filhos) {
  const no = document.createElement(tag);
  aplicarAtributos(no, atributos);
  anexar(no, filhos);
  return no;
}

export function elSvg(tag, atributos = {}, ...filhos) {
  const no = document.createElementNS(NAMESPACE_SVG, tag);
  aplicarAtributos(no, atributos);
  anexar(no, filhos);
  return no;
}

// igual ao el(): ignora null/undefined/false, aceita lista e trata texto como texto.
// Use no lugar de elemento.append, que escreveria "false" ou "null" na tela
export function acrescentar(no, ...filhos) {
  anexar(no, filhos);
}

export function limpar(no) {
  no.replaceChildren();
}
