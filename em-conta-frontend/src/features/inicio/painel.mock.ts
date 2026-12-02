/**
 * Dados ilustrativos do Painel (quadro "Dashboard — Visão geral", 2:282), que ainda não têm endpoint:
 * faturamento, recebimentos, clientes ativos, atraso e as últimas cobranças aos clientes. São os
 * números do próprio quadro, que já os marca como "Dados ilustrativos"; o gráfico é o vetor
 * exportado dele. Quando o backend existir, troca-se por um `painel-api.ts` com as mesmas formas
 * (docs/lacunas-backend.md).
 */
export type SituacaoCobranca = 'PAGO' | 'PENDENTE' | 'VENCIDA'

export interface CobrancaRecente {
  cliente: string
  referencia: string
  vencimento: string
  valor: number
  situacao: SituacaoCobranca
}

export interface IndicadoresPainel {
  competencia: string
  faturado: number
  variacaoFaturado: number
  recebido: number
  clientesAtivos: number
  variacaoClientes: number
  emAtraso: number
  variacaoAtraso: number
  faturasVencidas: number
  ultimasCobrancas: CobrancaRecente[]
}

export const PAINEL_DEMO: IndicadoresPainel = {
  competencia: 'Outubro 2026',
  faturado: 284450.75,
  variacaoFaturado: 12,
  recebido: 193426.51,
  clientesAtivos: 582,
  variacaoClientes: 12,
  emAtraso: 28450,
  variacaoAtraso: -22,
  faturasVencidas: 12,
  ultimasCobrancas: [
    {
      cliente: 'Prefeitura de Maracaju',
      referencia: 'Outubro 2026',
      vencimento: '10/10/2026',
      valor: 12450,
      situacao: 'PAGO',
    },
    {
      cliente: 'Prefeitura de Amambai',
      referencia: 'Outubro 2026',
      vencimento: '15/10/2026',
      valor: 8920,
      situacao: 'PENDENTE',
    },
    {
      cliente: 'Prefeitura de Bela Vista',
      referencia: 'Setembro 2026',
      vencimento: '05/10/2026',
      valor: 15230,
      situacao: 'VENCIDA',
    },
    {
      cliente: 'Prefeitura de Dourados',
      referencia: 'Outubro 2026',
      vencimento: '20/10/2026',
      valor: 22560,
      situacao: 'PENDENTE',
    },
  ],
}

/** Série do gráfico "Faturamento e recebimentos", só para o texto alternativo (o desenho é o vetor). */
export const MESES_GRAFICO = ['Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out']
