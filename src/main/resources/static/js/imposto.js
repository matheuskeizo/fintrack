// regras de apresentação da estimativa de imposto: escolhe o texto de cada mês (o cálculo é da API)

import { formatarMoeda } from './formatacao.js';

const MODALIDADES = [['acoes', 'Ações'], ['fiis', 'FIIs']];

export function modalidadesDoMes(mes) {
  return MODALIDADES
    .filter(([chave]) => mes[chave].totalVendas > 0)
    .map(([chave, nome]) => ({ chave, nome, dados: mes[chave] }));
}

// o prejuízo vem antes da isenção porque a API guarda o prejuízo mesmo em mês isento
export function situacaoDaModalidade(modalidade) {
  if (modalidade.lucro < 0) {
    return {
      rotulo: 'Prejuízo',
      tipo: 'negativo',
      detalhe: `Fica guardado para abater lucros futuros: ${formatarMoeda(modalidade.prejuizoAcumulado)} no total.`,
    };
  }
  if (modalidade.isento) {
    return {
      rotulo: 'Isento',
      tipo: 'positivo',
      detalhe: `Vendas de até ${formatarMoeda(modalidade.limiteDeIsencao)} no mês.`,
    };
  }
  if (modalidade.lucro === 0) {
    return { rotulo: 'Sem lucro', tipo: 'neutro', detalhe: null };
  }
  if (modalidade.baseDeCalculo === 0) {
    return {
      rotulo: 'Sem imposto',
      tipo: 'positivo',
      detalhe: `Todo o lucro foi abatido por prejuízo anterior (${formatarMoeda(modalidade.prejuizoCompensado)}).`,
    };
  }
  const partes = [];
  if (modalidade.prejuizoCompensado > 0) {
    partes.push(`Abateu ${formatarMoeda(modalidade.prejuizoCompensado)} de prejuízo anterior; base de cálculo de ${formatarMoeda(modalidade.baseDeCalculo)}.`);
  }
  if (modalidade.prejuizoAcumulado > 0) {
    partes.push(`Ainda restam ${formatarMoeda(modalidade.prejuizoAcumulado)} de prejuízo para abater.`);
  }
  return {
    rotulo: `Tributado a ${modalidade.aliquotaPercentual}%`,
    tipo: 'alerta',
    detalhe: partes.length > 0 ? partes.join(' ') : null,
  };
}
