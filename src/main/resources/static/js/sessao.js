// sessionStorage porque some quando a aba fecha; se o navegador bloquear, o token fica só na memória

const CHAVE = 'fintrack.token';
const MARGEM_EM_MS = 5000; // para não mandar um token que vence no caminho

// lê o payload do JWT sem validar a assinatura (isso é do servidor)
export function lerPayload(token) {
  try {
    const partes = String(token).split('.');
    if (partes.length !== 3) {
      return null;
    }
    const base64 = partes[1].replace(/-/g, '+').replace(/_/g, '/');
    const completo = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    return JSON.parse(atob(completo));
  } catch {
    return null;
  }
}

export function criarSessao({ armazenamento = null, agora = () => Date.now() } = {}) {
  let emMemoria = null;

  function ler() {
    if (emMemoria) {
      return emMemoria;
    }
    try {
      return armazenamento?.getItem(CHAVE) ?? null;
    } catch {
      return null;
    }
  }

  function apagar() {
    emMemoria = null;
    try {
      armazenamento?.removeItem(CHAVE);
    } catch {
      // armazenamento bloqueado
    }
  }

  function vencido(token) {
    const payload = lerPayload(token);
    if (!payload || typeof payload.exp !== 'number') {
      return true;
    }
    return agora() >= payload.exp * 1000 - MARGEM_EM_MS;
  }

  return {
    token() {
      const token = ler();
      if (!token) {
        return null;
      }
      if (vencido(token)) {
        apagar();
        return null;
      }
      return token;
    },

    ativa() {
      return this.token() !== null;
    },

    iniciar(token) {
      emMemoria = token;
      try {
        armazenamento?.setItem(CHAVE, token);
      } catch {
        // armazenamento bloqueado
      }
    },

    encerrar() {
      apagar();
    },
  };
}
