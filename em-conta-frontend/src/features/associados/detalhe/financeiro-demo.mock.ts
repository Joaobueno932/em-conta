import { normalizar } from '../simulacao.mock'

/**
 * Faturas da concessionária e cobranças Em Conta da página do associado (AD-08 e AD-09). O backend
 * ainda não tem esses dados por associado (docs/lacunas-backend.md): as linhas são as das pranchas,
 * só para a Agropecuária Aurora; os outros associados mostram as listas vazias. Nada daqui fala
 * com a API.
 */
export interface FaturaUc {
  uc: string
  referencia: string
  instalacao: string
  economia: string
  valor: string
  geradora: string
  processada: boolean
}

export interface CobrancaAssociado {
  codigo: string
  referencia: string
  valor: string
  pago: string
  vencimento: string
  envio: string
  situacao: 'AGUARDANDO' | 'PAGA' | 'SEM_VALOR'
}

const FATURAS_AURORA: FaturaUc[] = [
  ['Sede administrativa', '1738', 'R$ 74,20', 'R$ 498,10'],
  ['Silo 1', '1802', 'R$ 165,30', 'R$ 1.102,80'],
  ['Silo 2', '1803', 'R$ 159,60', 'R$ 1.064,00'],
  ['Galpão de máquinas', '1911', 'R$ 88,70', 'R$ 591,30'],
  ['Escritório da fazenda', '1920', 'R$ 25,70', 'R$ 171,20'],
  ['Irrigação — pivô 1', '2004', 'R$ 207,40', 'R$ 1.728,30'],
  ['Irrigação — pivô 2', '2005', 'R$ 202,10', 'R$ 1.684,10'],
  ['Casa sede', '2101', 'R$ 20,90', 'R$ 139,40'],
  ['Armazém norte', '2210', '', ''],
  ['Armazém sul', '2211', '', ''],
].map(([uc, final, economia, valor]) => ({
  uc: uc ?? '',
  referencia: '09/2026',
  instalacao: `D62***${final}`,
  economia: economia ?? '',
  valor: valor ?? '',
  geradora: 'Serra Solar',
  processada: Boolean(valor),
}))

const COBRANCAS_AURORA: CobrancaAssociado[] = [
  {
    codigo: 'COB-10482',
    referencia: '10/2026',
    valor: 'R$ 4.380,12',
    pago: '',
    vencimento: '10/11/2026',
    envio: 'E-mail · WhatsApp',
    situacao: 'AGUARDANDO',
  },
  {
    codigo: 'COB-10227',
    referencia: '09/2026',
    valor: 'R$ 4.105,33',
    pago: 'R$ 4.105,33',
    vencimento: '10/10/2026',
    envio: 'E-mail',
    situacao: 'PAGA',
  },
  {
    codigo: 'COB-09981',
    referencia: '08/2026',
    valor: 'R$ 3.987,40',
    pago: 'R$ 3.987,40',
    vencimento: '10/09/2026',
    envio: 'E-mail',
    situacao: 'PAGA',
  },
  {
    codigo: 'COB-09730',
    referencia: '07/2026',
    valor: 'R$ 0,00',
    pago: '',
    vencimento: '',
    envio: '',
    situacao: 'SEM_VALOR',
  },
]

const DE_AURORA = (nome: string) => normalizar(nome).trim() === 'agropecuaria aurora'

export function faturasDoAssociado(nome: string): FaturaUc[] {
  return DE_AURORA(nome) ? FATURAS_AURORA.map((f) => ({ ...f })) : []
}

export function cobrancasDoAssociado(nome: string): CobrancaAssociado[] {
  return DE_AURORA(nome) ? COBRANCAS_AURORA.map((c) => ({ ...c })) : []
}

/** Aviso da aba Cobranças (AD-09): a regra de ativação contada com as cobranças do associado. */
export function avisoAtivacao(cobrancas: CobrancaAssociado[]): string {
  const zerada = cobrancas.find((c) => c.situacao === 'SEM_VALOR')
  const primeira = [...cobrancas].reverse().find((c) => c.situacao !== 'SEM_VALOR')
  if (!zerada || !primeira) {
    return 'Atraso de pagamento não altera a situação nem gera pendência cadastral.'
  }
  return `Fatura zerada (${zerada.referencia}) não ativa o cliente. A ativação ocorreu com a 1ª fatura acima de R$ 0,00 (${primeira.referencia} · ${primeira.valor}). Atraso de pagamento não altera a situação nem gera pendência cadastral.`
}
