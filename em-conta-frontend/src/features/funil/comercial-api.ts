import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Metas, comissões e resultado comercial (M13, respostas do responsável de 09/12/2026). A comissão é
 * uma por associado, sobre o principal pago da 1ª cobrança paga, com o percentual do parâmetro
 * `COMISSAO_PERCENTUAL` (vazio bloqueia a apuração). Aprovar fecha o mês: depois disso, mudanças
 * viram ajuste no mês seguinte.
 */
export type Indicador = components['schemas']['IndicadorComercial']
export type Meta = components['schemas']['MetaComercial']
export type Apuracao = components['schemas']['ApuracaoMetas']
export type MetaApurada = components['schemas']['MetaApurada']
export type DetalheIndicador = components['schemas']['DetalheIndicador']
export type Comissao = components['schemas']['Comissao']
export type ListaComissoes = components['schemas']['ListaComissoes']
export type DetalheComissao = components['schemas']['DetalheComissao']
export type ResultadoAprovacao = components['schemas']['ResultadoAprovacao']
export type ResultadoComercial = components['schemas']['ResultadoComercial']
export type SituacaoComissao = Comissao['situacao']

export const SITUACOES: { valor: SituacaoComissao; rotulo: string }[] = [
  { valor: 'PREVISTA', rotulo: 'Prevista' },
  { valor: 'APURADA', rotulo: 'Apurada' },
  { valor: 'APROVADA', rotulo: 'Aprovada' },
  { valor: 'PAGA', rotulo: 'Paga' },
  { valor: 'ESTORNADA', rotulo: 'Estornada' },
]
export const rotuloSituacao = (s: SituacaoComissao) =>
  SITUACOES.find((x) => x.valor === s)?.rotulo ?? s

export const chavesComercial = {
  todas: ['comercial'] as const,
  indicadores: ['comercial', 'indicadores'] as const,
  metas: (mes: string) => ['comercial', 'metas', mes] as const,
  apuracao: (mes: string) => ['comercial', 'apuracao', mes] as const,
  detalhe: (ind: string, mes: string, pessoa: number | null) =>
    ['comercial', 'detalhe', ind, mes, pessoa] as const,
  comissoes: (f: object) => ['comercial', 'comissoes', f] as const,
  comissao: (id: number) => ['comercial', 'comissao', id] as const,
  resultado: (mes: string) => ['comercial', 'resultado', mes] as const,
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
export const reais = (v: number | null | undefined) => (v == null ? '—' : moeda.format(v))
export const formatarUnidade = (v: number | null | undefined, unidade: string) =>
  v == null
    ? '—'
    : unidade === 'REAIS'
      ? reais(v)
      : unidade === 'PERCENTUAL'
        ? `${v.toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%`
        : v.toLocaleString('pt-BR')

const doisDigitos = (n: number) => String(n).padStart(2, '0')
/** Mês atual (AAAA-MM) no relógio do navegador. */
export const mesAtual = () => {
  const d = new Date()
  return `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}`
}
/** Os últimos 12 meses (AAAA-MM), do atual para trás. */
export const ultimosMeses = (n = 12) => {
  const hoje = new Date()
  return Array.from({ length: n }, (_, i) => {
    const d = new Date(hoje.getFullYear(), hoje.getMonth() - i, 1)
    const valor = `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}`
    const rotulo = d.toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' })
    return { valor, rotulo: rotulo.charAt(0).toUpperCase() + rotulo.slice(1) }
  })
}
export const dataBr = (iso: string | null | undefined) => {
  if (!iso) return '—'
  if (/^\d{4}-\d{2}-\d{2}$/.test(iso)) return iso.split('-').reverse().join('/')
  const d = new Date(iso)
  return `${doisDigitos(d.getDate())}/${doisDigitos(d.getMonth() + 1)}/${d.getFullYear()} ${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
}

// ------------------------------------------------------------------ metas

export const listarIndicadores = (http: HttpClient) =>
  http.get<Indicador[]>('/v1/metas/indicadores')

export const listarMetas = (http: HttpClient, mes: string) =>
  http.get<Meta[]>(`/v1/metas?competencia=${mes}`)

export const apurarMetas = (http: HttpClient, mes: string) =>
  http.get<Apuracao>(`/v1/metas/apuracao?competencia=${mes}`)

export const detalharIndicador = (
  http: HttpClient,
  indicador: string,
  mes: string,
  pessoaId: number | null,
) =>
  http.get<DetalheIndicador>(
    `/v1/metas/indicadores/${indicador}/detalhe?competencia=${mes}${pessoaId ? `&pessoaId=${pessoaId}` : ''}`,
  )

export const criarMeta = (
  http: HttpClient,
  m: {
    alvo: 'EQUIPE' | 'USUARIO'
    usuarioId: number | null
    indicador: string
    competencia: string
    valorAlvo: number
  },
) =>
  http.request<Meta>('POST', '/v1/metas', {
    body: { ...m, usuarioId: m.alvo === 'USUARIO' ? m.usuarioId : undefined },
  })

export const editarMeta = (http: HttpClient, m: Meta, valorAlvo: number) =>
  http.request<Meta>('PUT', `/v1/metas/${m.id}`, { body: { versao: m.versao, valorAlvo } })

export const excluirMeta = (http: HttpClient, m: Meta) =>
  http.request<void>('DELETE', `/v1/metas/${m.id}?versao=${m.versao}`)

export const urlExportacaoMetas = (mes: string) =>
  `/api/v1/metas/apuracao/exportacao?competencia=${mes}`

// ------------------------------------------------------------------ comissões

export interface FiltroComissoes {
  competencia: string
  vendedorId: string
  situacao: SituacaoComissao | ''
}

function parametros(f: FiltroComissoes) {
  const p = new URLSearchParams()
  if (f.competencia) p.set('competencia', f.competencia)
  if (f.vendedorId) p.set('vendedorId', f.vendedorId)
  if (f.situacao) p.set('situacao', f.situacao)
  return p
}

export const listarComissoes = (http: HttpClient, f: FiltroComissoes) =>
  http.get<ListaComissoes>(`/v1/comissoes?${parametros(f)}`)

export const urlExportacaoComissoes = (f: FiltroComissoes) =>
  `/api/v1/comissoes/exportacao?${parametros(f)}`

export const obterComissao = (http: HttpClient, id: number) =>
  http.get<DetalheComissao>(`/v1/comissoes/${id}`)

export const aprovarMes = (http: HttpClient, competencia: string) =>
  http.request<ResultadoAprovacao>('POST', '/v1/comissoes/aprovacao', { body: { competencia } })

export const sincronizarComissoes = (http: HttpClient) =>
  http.request<{ associadosConferidos: number }>('POST', '/v1/comissoes/sincronizacao', {})

export const registrarPagamento = (
  http: HttpClient,
  c: Comissao,
  p: { data: string; referencia: string },
) =>
  http.request<DetalheComissao>('POST', `/v1/comissoes/${c.id}/pagamento`, {
    body: { versao: c.versao, ...p },
  })

export const estornar = (http: HttpClient, c: Comissao, motivo: string) =>
  http.request<DetalheComissao>('POST', `/v1/comissoes/${c.id}/estorno`, {
    body: { versao: c.versao, motivo },
  })

// ------------------------------------------------------------------ Dashboard

/** Recorte do resultado comercial: origem do registro (Em Conta ou histórico do GDASH) e investidor. */
export interface RecorteComercial {
  origem: 'EM_CONTA' | 'GDASH' | ''
  instituicaoId: string
}

export const ROTULO_ORIGEM_COMERCIAL = { EM_CONTA: 'Em Conta', GDASH: 'GDASH' } as const

export function obterResultadoComercial(
  http: HttpClient,
  mes?: string,
  recorte?: RecorteComercial,
) {
  const p = new URLSearchParams()
  if (mes) p.set('competencia', mes)
  if (recorte?.origem) p.set('origem', recorte.origem)
  if (recorte?.instituicaoId) p.set('instituicaoId', recorte.instituicaoId)
  const q = p.toString()
  return http.get<ResultadoComercial>(`/v1/comercial/resultado${q ? `?${q}` : ''}`)
}
