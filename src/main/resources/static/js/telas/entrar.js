// Tela de acesso: entrar ou criar conta.

import { descreverErro } from '../api.js';
import { campo, mostrarAviso, ocupar } from '../componentes.js';
import { acrescentar, el } from '../dom.js';

export function montarEntrar({ raiz, api, aoEntrar, motivo }) {
  let montada = true;
  const areaMensagem = el('div');
  if (motivo) {
    mostrarAviso(areaMensagem, 'info', motivo);
  }

  function tratarErro(erro) {
    if (montada) {
      const { texto, linhas } = descreverErro(erro);
      mostrarAviso(areaMensagem, 'erro', texto, linhas);
    }
  }

  const loginEmail = campo({ id: 'login-email', rotulo: 'E-mail', tipo: 'email', autocomplete: 'username', required: true, maxlength: 150 });
  const loginSenha = campo({ id: 'login-senha', rotulo: 'Senha', tipo: 'password', autocomplete: 'current-password', required: true, maxlength: 72 });
  const botaoEntrar = el('button', { type: 'submit', classe: 'botao', texto: 'Entrar' });
  const formularioLogin = el('form', { classe: 'formulario-coluna', 'aria-labelledby': 'titulo-login' },
    el('h2', { id: 'titulo-login', texto: 'Entrar' }), loginEmail.raiz, loginSenha.raiz, botaoEntrar);

  formularioLogin.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    ocupar(botaoEntrar, true, 'Entrando…');
    try {
      await api.entrar({ email: loginEmail.entrada.value.trim(), senha: loginSenha.entrada.value });
      aoEntrar();
    } catch (erro) {
      tratarErro(erro);
    } finally {
      ocupar(botaoEntrar, false);
    }
  });

  const cadastroNome = campo({ id: 'cadastro-nome', rotulo: 'Nome', autocomplete: 'name', required: true, maxlength: 100 });
  const cadastroEmail = campo({ id: 'cadastro-email', rotulo: 'E-mail', tipo: 'email', autocomplete: 'email', required: true, maxlength: 150 });
  const cadastroSenha = campo({
    id: 'cadastro-senha', rotulo: 'Senha (mínimo de 8 caracteres)', tipo: 'password', autocomplete: 'new-password',
    required: true, minlength: 8, maxlength: 72,
  });
  const botaoCadastrar = el('button', { type: 'submit', classe: 'botao', texto: 'Criar conta' });
  const formularioCadastro = el('form', { classe: 'formulario-coluna', 'aria-labelledby': 'titulo-cadastro' },
    el('h2', { id: 'titulo-cadastro', texto: 'Criar conta' }),
    cadastroNome.raiz, cadastroEmail.raiz, cadastroSenha.raiz, botaoCadastrar);

  formularioCadastro.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const email = cadastroEmail.entrada.value.trim();
    const senha = cadastroSenha.entrada.value;
    ocupar(botaoCadastrar, true, 'Criando…');
    try {
      await api.registrar({ nome: cadastroNome.entrada.value.trim(), email, senha });
      await api.entrar({ email, senha });
      aoEntrar();
    } catch (erro) {
      tratarErro(erro);
    } finally {
      ocupar(botaoCadastrar, false);
    }
  });

  acrescentar(raiz,
    el('h1', { texto: 'Acesso' }),
    el('p', { classe: 'nota', texto: 'Carteira e alertas são pessoais, por isso exigem login. As cotações são públicas.' }),
    areaMensagem,
    el('div', { classe: 'duas-colunas' }, el('div', { classe: 'cartao' }, formularioLogin), el('div', { classe: 'cartao' }, formularioCadastro)));

  return () => {
    montada = false;
  };
}
