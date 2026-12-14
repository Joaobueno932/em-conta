import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

import { competenciaApi, competenciaTela, dataTela } from './cobrancas-api'

/**
 * Cobranças históricas importadas do GDASH (/cobrancas-gdash): somente leitura, fora da Solução 360, sem
 * notificação e sem comissão. As em aberto recebem baixa manual quando o pagamento é confirmado fora do GDASH
 * (decisão de 10/12/2026); a reimportação não desfaz a baixa.
 */
export type CobrancaGdash = components['schemas']['CobrancaGdash']
export type DetalheCobrancaGdash = components['schemas']['DetalheCobrancaGdash']
type PaginaApi = components['schemas']['PaginaCobrancasGdash']
export type SituacaoGdash = CobrancaGdash['situacao']

export const ROTULOS_SITUACAO_GDASH: Record<SituacaoGdash, string> = {
  PAGA: 'Paga',
  VENCIDA: 'Vencida',
  AGUARDANDO_PAGAMENTO: 'Aguardando pagamento',
}
export const TOM_SITUACAO_GDASH: Record<SituacaoGdash, 'destaque' | 'erro' | 'alerta'> = {
  PAGA: 'destaque',
  VENCIDA: 'erro',
  AGUARDANDO_PAGAMENTO: 'alerta',
}

const ROTULO_EVENTO: Record<string, string> = {
  IMPORTADA: 'Importada do GDASH',
  ATUALIZADA: 'Atualizada pela reimportação',
  ALTERACAO_IMPORTADA: 'Mudança na reimportação (anterior → novo)',
  BAIXA_MANUAL: 'Baixa manual registrada',
}
export const rotuloEventoGdash = (tipo: string) => ROTULO_EVENTO[tipo] ?? tipo

export interface FiltroCobrancasGdash {
  busca: string
  situacao: SituacaoGdash[]
  /** MM/AAAA */
  competencia: string
  /** Id do associado (texto, como na URL). */
  associado: string
  /** Id da instituição (investidor), texto. */
  instituicao: string
  baixaManual: boolean
  pagina: number
  tamanho: number
}

export const FILTRO_VAZIO_GDASH: FiltroCobrancasGdash = {
  busca: '',
  situacao: [],
  competencia: '',
  associado: '',
  instituicao: '',
  baixaManual: false,
  pagina: 0,
  tamanho: 20,
}

export const TAMANHOS_GDASH = [20, 50, 100] as const

export const chavesCobrancasGdash = {
  todas: ['cobrancas-gdash'] as const,
  lista: (f: FiltroCobrancasGdash) => ['cobrancas-gdash', 'lista', f] as const,
  detalhe: (id: number) => ['cobrancas-gdash', 'detalhe', id] as const,
}

export interface PaginaCobrancasGdash {
  itens: CobrancaGdash[]
  totalItens: number
  totalPaginas: number
  totais: { total: number; pago: number; aberto: number; vencido: number }
}

function parametros(f: Omit<FiltroCobrancasGdash, 'pagina' | 'tamanho'>) {
  const params = new URLSearchParams()
  if (f.busca.trim()) params.set('busca', f.busca.trim())
  f.situacao.forEach((s) => params.append('situacao', s))
  if (/^\d{2}\/\d{4}$/.test(f.competencia)) params.set('competencia', competenciaApi(f.competencia))
  if (f.associado) params.set('associadoId', f.associado)
  if (f.instituicao) params.set('instituicaoId', f.instituicao)
  if (f.baixaManual) params.set('baixaManual', 'true')
  return params
}

export async function listarCobrancasGdash(
  http: HttpClient,
  f: FiltroCobrancasGdash,
): Promise<PaginaCobrancasGdash> {
  const params = parametros(f)
  params.set('pagina', String(f.pagina))
  params.set('tamanho', String(f.tamanho))
  const p = await http.get<PaginaApi>(`/v1/cobrancas-gdash?${params}`)
  return {
    itens: p.itens,
    totalItens: p.total,
    totalPaginas: Math.max(1, Math.ceil(p.total / f.tamanho)),
    totais: {
      total: Number(p.totais.total),
      pago: Number(p.totais.pago),
      aberto: Number(p.totais.aberto),
      vencido: Number(p.totais.vencido),
    },
  }
}

export const urlExportacaoGdash = (f: Omit<FiltroCobrancasGdash, 'pagina' | 'tamanho'>) =>
  `/api/v1/cobrancas-gdash/exportacao?${parametros(f)}`

export const obterCobrancaGdash = (http: HttpClient, id: number) =>
  http.get<DetalheCobrancaGdash>(`/v1/cobrancas-gdash/${id}`)

export interface BaixaManual {
  /** aaaa-mm-dd */
  data: string
  valor: number
  observacao: string
}

export const registrarBaixaManual = (http: HttpClient, c: CobrancaGdash, b: BaixaManual) =>
  http.request<DetalheCobrancaGdash>('POST', `/v1/cobrancas-gdash/${c.id}/baixa-manual`, {
    body: { versao: c.versao, data: b.data, valor: b.valor, observacao: b.observacao },
  })

export const competenciaGdash = (c?: string | null) => (c ? competenciaTela(c) : '—')
export const dataGdash = (d?: string | null) => (d ? dataTela(d) : '—')
export const moeda = (v?: number | null) =>
  v === undefined || v === null
    ? '—'
    : Number(v).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
