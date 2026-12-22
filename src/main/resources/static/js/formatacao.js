const FUSO = 'America/Sao_Paulo';
const LOCALE = 'pt-BR';
export const TRACO = '—';

const formatadores = new Map();

function formatadorDeNumero(chave, opcoes) {
  if (!formatadores.has(chave)) {
    formatadores.set(chave, new Intl.NumberFormat(LOCALE, opcoes));
  }
  return formatadores.get(chave);
}

export function formatarMoeda(valor, moeda = 'BRL', { casas = 2 } = {}) {
  if (!Number.isFinite(valor)) {
    return TRACO;
  }
  return formatadorDeNumero(`moeda:${moeda}:${casas}`, {
    style: 'currency',
    currency: moeda,
    minimumFractionDigits: casas,
    maximumFractionDigits: casas,
    signDisplay: 'negative',
  }).format(valor);
}

export function formatarNumero(valor, casas = 2) {
  if (!Number.isFinite(valor)) {
    return TRACO;
  }
  return formatadorDeNumero(`numero:${casas}`, {
    minimumFractionDigits: casas,
    maximumFractionDigits: casas,
    signDisplay: 'negative',
  }).format(valor);
}

export function formatarPercentual(valor, { sinal = false } = {}) {
  if (!Number.isFinite(valor)) {
    return TRACO;
  }
  const texto = formatadorDeNumero(`percentual:${sinal}`, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
    signDisplay: sinal ? 'exceptZero' : 'negative',
  }).format(valor);
  return `${texto}%`;
}

export function formatarVolume(valor) {
  if (!Number.isFinite(valor)) {
    return TRACO;
  }
  return formatadorDeNumero('volume', { maximumFractionDigits: 0 }).format(valor);
}

export function contar(quantidade, singular, plural = `${singular}s`) {
  return `${formatarNumero(quantidade, 0)} ${quantidade === 1 ? singular : plural}`;
}

function partesDaData(data, opcoes) {
  const partes = {};
  for (const parte of new Intl.DateTimeFormat(LOCALE, { timeZone: FUSO, ...opcoes }).formatToParts(data)) {
    partes[parte.type] = parte.value;
  }
  return partes;
}

export function formatarDataHora(instante) {
  const data = new Date(instante);
  if (instante === null || instante === undefined || Number.isNaN(data.getTime())) {
    return TRACO;
  }
  const p = partesDaData(data, {
    day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  });
  return `${p.day}/${p.month}/${p.year} ${p.hour}:${p.minute}`;
}

// não passa por Date pra não andar um dia por causa do fuso
export function formatarData(dataIso) {
  const encontrado = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(dataIso ?? ''));
  return encontrado ? `${encontrado[3]}/${encontrado[2]}/${encontrado[1]}` : TRACO;
}

const MESES = [
  'janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho',
  'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro',
];

export function formatarMes(mesIso) {
  const encontrado = /^(\d{4})-(\d{2})$/.exec(String(mesIso ?? ''));
  const indice = encontrado ? Number(encontrado[2]) - 1 : -1;
  return indice >= 0 && indice < MESES.length ? `${MESES[indice]} de ${encontrado[1]}` : TRACO;
}

export function hojeEmSaoPaulo(agora = new Date()) {
  const p = partesDaData(agora, { day: '2-digit', month: '2-digit', year: 'numeric' });
  return `${p.year}-${p.month}-${p.day}`;
}

function lerDecimal(texto, { casas, inteiros }) {
  const limpo = String(texto ?? '').trim().replace(',', '.');
  if (!new RegExp(`^\\d{1,${inteiros}}(\\.\\d{1,${casas}})?$`).test(limpo)) {
    return null;
  }
  return Number(limpo);
}

// recusa separador de milhar ("1.234,56") de propósito
export function converterDecimalPositivo(texto, { casas = 4, inteiros = 9 } = {}) {
  const numero = lerDecimal(texto, { casas, inteiros });
  return numero !== null && numero > 0 ? numero : null;
}

export function converterDecimalNaoNegativo(texto, { casas = 4, inteiros = 9 } = {}) {
  return lerDecimal(texto, { casas, inteiros });
}

// 1 bilhão é o limite da API
export function converterInteiroPositivo(texto) {
  const limpo = String(texto ?? '').trim();
  if (!/^\d{1,10}$/.test(limpo)) {
    return null;
  }
  const numero = Number(limpo);
  return numero >= 1 && numero <= 1_000_000_000 ? numero : null;
}

export function normalizarTicker(texto) {
  return String(texto ?? '').trim().toUpperCase();
}

// mesma regra da API
export function tickerValido(ticker) {
  return /^[A-Z][A-Z0-9]{3}[0-9]{1,2}$/.test(ticker);
}

export function sentidoDaVariacao(valor) {
  if (!Number.isFinite(valor) || valor === 0) {
    return 'neutro';
  }
  return valor > 0 ? 'positivo' : 'negativo';
}

export const SIMBOLO_DO_SENTIDO = { positivo: '▲', negativo: '▼', neutro: '■' };

const NOMES_DOS_TIPOS = { ACAO: 'Ação', FII: 'FII', MOEDA: 'Moeda' };

export function nomeDoTipo(tipo) {
  return NOMES_DOS_TIPOS[tipo] ?? tipo;
}
