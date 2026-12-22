// formatação e leitura de números e datas (funções puras, testadas em formatacao.test.mjs)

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

// 1234.5 -> "R$ 1.234,50"; em dólar: formatarMoeda(5, 'USD') -> "US$ 5,00"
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

// 1234.5 -> "1.234,50"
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

// 14.2857 -> "14,29%"; com { sinal: true } positivo ganha "+"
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

// 1234567 -> "1.234.567"
export function formatarVolume(valor) {
  if (!Number.isFinite(valor)) {
    return TRACO;
  }
  return formatadorDeNumero('volume', { maximumFractionDigits: 0 }).format(valor);
}

function partesDaData(data, opcoes) {
  const partes = {};
  for (const parte of new Intl.DateTimeFormat(LOCALE, { timeZone: FUSO, ...opcoes }).formatToParts(data)) {
    partes[parte.type] = parte.value;
  }
  return partes;
}

// "2026-11-25T17:30:00Z" -> "25/11/2026 14:30" (horário de Brasília)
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

// "2026-11-20" -> "20/11/2026"; não passa por Date pra não andar um dia por causa do fuso
export function formatarData(dataIso) {
  const encontrado = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(dataIso ?? ''));
  return encontrado ? `${encontrado[3]}/${encontrado[2]}/${encontrado[1]}` : TRACO;
}

const MESES = [
  'janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho',
  'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro',
];

// "2026-11" -> "novembro de 2026" (nomes fixos, sem depender do navegador)
export function formatarMes(mesIso) {
  const encontrado = /^(\d{4})-(\d{2})$/.exec(String(mesIso ?? ''));
  const indice = encontrado ? Number(encontrado[2]) - 1 : -1;
  return indice >= 0 && indice < MESES.length ? `${MESES[indice]} de ${encontrado[1]}` : TRACO;
}

// hoje em Brasília, AAAA-MM-DD (o que o campo de data e a API usam)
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

// lê decimal positivo digitado em português ("38,50" ou "38.5"). Recusa milhar ("1.234,56") de propósito.
// Devolve null se for inválido, zero ou grande/preciso demais pra API
export function converterDecimalPositivo(texto, { casas = 4, inteiros = 9 } = {}) {
  const numero = lerDecimal(texto, { casas, inteiros });
  return numero !== null && numero > 0 ? numero : null;
}

// igual ao de cima, mas aceita zero (taxas). Texto vazio é inválido: trate antes
export function converterDecimalNaoNegativo(texto, { casas = 4, inteiros = 9 } = {}) {
  return lerDecimal(texto, { casas, inteiros });
}

// inteiro positivo, até 1 bilhão (limite da API)
export function converterInteiroPositivo(texto) {
  const limpo = String(texto ?? '').trim();
  if (!/^\d{1,10}$/.test(limpo)) {
    return null;
  }
  const numero = Number(limpo);
  return numero >= 1 && numero <= 1_000_000_000 ? numero : null;
}

// " petr4 " -> "PETR4"
export function normalizarTicker(texto) {
  return String(texto ?? '').trim().toUpperCase();
}

// mesmo formato da API: 4 caracteres (começa com letra) + 1 ou 2 dígitos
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
