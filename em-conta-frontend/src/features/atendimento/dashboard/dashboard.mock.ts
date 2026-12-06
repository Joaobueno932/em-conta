/**
 * Bloco Comercial do "📊 Atendimento — Dashboard" (DA-01 e DA-04, lidos pelo MCP figma): metas,
 * contratos e comissões ainda não têm endpoint e seguem ilustrativos. Os indicadores do atendimento
 * (Ao vivo e Dados históricos) já vêm da API (indicadores-api.ts).
 */

export const MESES = [
  'Janeiro',
  'Fevereiro',
  'Março',
  'Abril',
  'Maio',
  'Junho',
  'Julho',
  'Agosto',
  'Setembro',
  'Outubro',
  'Novembro',
  'Dezembro',
]
/** Mês corrente da demonstração (os quadros são de outubro de 2026); meses depois dele ficam apagados. */
export const MES_DEMO = { ano: 2026, mes: 9 }

export interface Barra {
  rotulo: string
  valor: number
}

export const COMERCIAL = {
  contratos: 129,
  valor: 24672.82,
  meta: 50000,
  rankingValor: [
    { nome: 'Paula Martins', valor: 6113.87 },
    { nome: 'Bruno Costa', valor: 5663.94 },
    { nome: 'Ana Souza', valor: 5451.87 },
    { nome: 'Rafael Lima', valor: 4795.89 },
    { nome: 'Julia Santos', valor: 2647.25 },
  ],
  rankingQuantidade: [
    { nome: 'Paula Martins', valor: 35 },
    { nome: 'Ana Souza', valor: 29 },
    { nome: 'Bruno Costa', valor: 25 },
    { nome: 'Rafael Lima', valor: 23 },
    { nome: 'Julia Santos', valor: 17 },
  ],
  /** 12% sobre o valor recebido da primeira fatura no mês. */
  comissoes: [
    { nome: 'Julia Santos', associados: 29, recebido: 5253.05 },
    { nome: 'Bruno Costa', associados: 27, recebido: 4844.53 },
    { nome: 'Rafael Lima', associados: 24, recebido: 4782.13 },
    { nome: 'Ana Souza', associados: 20, recebido: 3047.59 },
    { nome: 'Paula Martins', associados: 10, recebido: 1435.3 },
  ],
  taxaComissao: 0.12,
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
export const reais = (valor: number) => moeda.format(valor).replace(/ /g, ' ')
export const porcento = (parte: number, total: number) =>
  `${((parte / total) * 100).toFixed(1).replace('.', ',')}%`
export const arredondar = (valor: number) => Math.round(valor * 100) / 100
