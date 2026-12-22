// lê o formulário de transação (registrar e corrigir usam o mesmo): sem tela, para testar em Node

import {
  converterDecimalNaoNegativo, converterDecimalPositivo, converterInteiroPositivo, normalizarTicker, tickerValido,
} from './formatacao.js';

export function lerTransacao(campos, hoje) {
  const ticker = normalizarTicker(campos.ticker);
  const quantidade = converterInteiroPositivo(campos.quantidade);
  const preco = converterDecimalPositivo(campos.preco);
  const textoDasTaxas = campos.taxas.trim();
  const taxas = textoDasTaxas === '' ? 0 : converterDecimalNaoNegativo(textoDasTaxas);
  const { tipo, data } = campos;

  const problemas = [];
  if (!tickerValido(ticker)) problemas.push('Ticker inválido (exemplos: PETR4, HGLG11).');
  if (quantidade === null) problemas.push('Quantidade deve ser um número inteiro maior que zero.');
  if (preco === null) problemas.push('Preço deve ser maior que zero, com até 4 casas decimais (use vírgula: 38,50).');
  if (taxas === null) problemas.push('Taxas devem ser zero ou mais, com até 4 casas decimais (use vírgula: 4,90).');
  if (!data || data > hoje) problemas.push('Informe uma data que não seja futura.');
  return { transacao: { ticker, tipo, quantidade, preco, taxas, data }, problemas };
}
