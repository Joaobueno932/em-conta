import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Pendências cadastrais lidas da API (/pendencias, M7). Abertas à mão ou por regras automáticas
 * (documento obrigatório faltando, sem meio de contato, documento duplicado), que fecham sozinhas
 * quando o cadastro é corrigido; a correção de CPF/CNPJ só existe dentro da pendência (decisões
 * provisórias de 06/12/2026). As telas usam as formas abaixo; este arquivo converte.
 */
type PendenciaApi = components['schemas']['Pendencia']
type PaginaApi = components['schemas']['PaginaPendencias']
export type DetalheApi = components['schemas']['DetalhePendencia']

export type CategoriaPendencia = PendenciaApi['categoria']
export type AbaPendencias = 'abertas' | 'resolvidas'

export interface Pendencia {
  id: number
  associadoId: number
  associado: string
  tipo: 'PF' | 'PJ'
  descricao: string
  categoria: CategoriaPendencia
  automatica: boolean
  regra: string | null
  referencia: string | null
  responsavel: string
  responsavelId: number | null
  identificadaEm: string
  resolvidaEm: string | null
  resolvidaPor: string | null
  resolucao: string | null
  versao: number
}

export interface FiltroPendencias {
  aba: AbaPendencias
  busca: string
  categoria: CategoriaPendencia | ''
  /** Id do responsável (texto, como na URL). */
  responsavel: string
  /** Id do associado (texto, como na URL). */
  associado: string
  /** Período de identificação, datas ISO inclusivas; vazio não limita. */
  de: string
  ate: string
  /** Coluna da ordenação; com "-" na frente, decrescente. */
  ordem: string
  pagina: number
  tamanho: number
}

export interface ContagensPendencias {
  abertas: number
  associados: number
  documentos: number
  ucs: number
}

export const TAMANHOS_PAGINA_PENDENCIAS = [8, 16, 32] as const

export const chavesPendencias = {
  todas: ['pendencias'] as const,
  lista: (f: FiltroPendencias) => ['pendencias', 'lista', f] as const,
  exportacao: (f: FiltroPendencias) => ['pendencias', 'exportacao', f] as const,
  detalhe: (id: number) => ['pendencias', 'detalhe', id] as const,
}

/** Coluna da tela → ordenação da API. */
const ORDEM: Record<string, string> = {
  identificada: 'identificadaEm',
  associado: 'associado',
  categoria: 'categoria',
  resolvida: 'resolvidaEm',
}

export function pendencia(p: PendenciaApi): Pendencia {
  return {
    id: p.id,
    associadoId: p.associado.id,
    associado: p.associado.nome,
    tipo: p.associado.tipo as 'PF' | 'PJ',
    descricao: p.descricao,
    categoria: p.categoria,
    automatica: p.automatica,
    regra: p.regra ?? null,
    referencia: p.referencia ?? null,
    responsavel: p.responsavel?.nome ?? 'Sem responsável',
    responsavelId: p.responsavel?.id ?? null,
    identificadaEm: p.identificadaEm,
    resolvidaEm: p.resolvidaEm ?? null,
    resolvidaPor: p.resolvidaEm ? (p.resolvidaPor?.nome ?? 'Sistema') : null,
    resolucao: p.resolucao ?? null,
    versao: p.versao,
  }
}

/** Dia local (AAAA-MM-DD) → instante UTC do início do dia, no fuso do navegador. */
const inicioDoDia = (dia: string) => new Date(`${dia}T00:00:00`).toISOString()
const fimDoDia = (dia: string) => {
  const d = new Date(`${dia}T00:00:00`)
  d.setDate(d.getDate() + 1)
  return d.toISOString()
}

function parametros(f: FiltroPendencias, completo = true) {
  const p = new URLSearchParams({
    situacao: f.aba === 'resolvidas' ? 'RESOLVIDA' : 'ABERTA',
    pagina: String(f.pagina),
    tamanho: String(f.tamanho),
  })
  if (!completo) return p
  if (f.busca.trim()) p.set('busca', f.busca.trim())
  if (f.categoria) p.set('categoria', f.categoria)
  if (f.responsavel) p.set('responsavelId', f.responsavel)
  if (f.associado) p.set('associadoId', f.associado)
  if (f.de) p.set('desde', inicioDoDia(f.de))
  if (f.ate) p.set('ate', fimDoDia(f.ate))
  if (f.ordem) {
    const desc = f.ordem.startsWith('-')
    const coluna = ORDEM[desc ? f.ordem.slice(1) : f.ordem]
    if (coluna) p.set('ordem', `${desc ? '-' : ''}${coluna}`)
  }
  return p
}

export async function listarPendencias(http: HttpClient, f: FiltroPendencias) {
  const pagina = await http.get<PaginaApi>(`/v1/pendencias?${parametros(f)}`)
  return {
    itens: pagina.itens.map(pendencia),
    totalItens: pagina.totalItens,
    totalPaginas: pagina.totalPaginas,
    contagens: pagina.contagens as ContagensPendencias,
  }
}

export interface TotaisExportacao {
  atuais: { abertas: number; resolvidas: number }
  todos: { abertas: number; resolvidas: number }
}

/** Totais para a janela de exportação: com e sem os filtros atuais, por situação. */
export async function contarParaExportacao(
  http: HttpClient,
  f: FiltroPendencias,
): Promise<TotaisExportacao> {
  const total = async (aba: AbaPendencias, completo: boolean) =>
    (
      await http.get<PaginaApi>(
        `/v1/pendencias?${parametros({ ...f, aba, pagina: 0, tamanho: 1 }, completo)}`,
      )
    ).totalItens
  const [a, r, ta, tr] = await Promise.all([
    total('abertas', true),
    total('resolvidas', true),
    total('abertas', false),
    total('resolvidas', false),
  ])
  return { atuais: { abertas: a, resolvidas: r }, todos: { abertas: ta, resolvidas: tr } }
}

// ------------------------------------------------------------------ revisão

export interface Revisao {
  pendencia: Pendencia
  detalhe: DetalheApi
}

export async function obterRevisao(http: HttpClient, id: number): Promise<Revisao> {
  const detalhe = await http.get<DetalheApi>(`/v1/pendencias/${id}`)
  return { pendencia: pendencia(detalhe.pendencia), detalhe }
}

const revisao = (d: DetalheApi): Revisao => ({ pendencia: pendencia(d.pendencia), detalhe: d })

export async function abrirPendencia(
  http: HttpClient,
  dados: {
    associadoId: number
    categoria: CategoriaPendencia
    descricao: string
    responsavelId?: number
  },
) {
  return revisao(await http.request<DetalheApi>('POST', '/v1/pendencias', { body: dados }))
}

export async function atribuirPendencia(
  http: HttpClient,
  p: Pendencia,
  responsavelId: number | null,
) {
  return revisao(
    await http.request<DetalheApi>('POST', `/v1/pendencias/${p.id}/atribuicao`, {
      body: { versao: p.versao, responsavelId: responsavelId ?? undefined },
    }),
  )
}

export async function resolverPendencia(http: HttpClient, p: Pendencia, motivo: string) {
  return revisao(
    await http.request<DetalheApi>('POST', `/v1/pendencias/${p.id}/resolucao`, {
      body: { versao: p.versao, motivo },
    }),
  )
}

export async function corrigirDocumento(
  http: HttpClient,
  p: Pendencia,
  documento: string,
  motivo: string,
) {
  return revisao(
    await http.request<DetalheApi>('POST', `/v1/pendencias/${p.id}/correcao-documento`, {
      body: { versao: p.versao, documento, motivo },
    }),
  )
}

/**
 * Sem meio de contato: cadastra um contato com o telefone ou o e-mail informado (o nome é o do
 * associado). A regra confere de novo e a pendência fecha sozinha.
 */
export async function adicionarMeioDeContato(http: HttpClient, p: Pendencia, valor: string) {
  const email = valor.includes('@')
  await http.request('POST', `/v1/associados/${p.associadoId}/contatos`, {
    body: email ? { nome: p.associado, email: valor } : { nome: p.associado, telefone: valor },
  })
  return obterRevisao(http, p.id)
}

/** Documento obrigatório: envia o arquivo como o tipo que falta; a pendência fecha sozinha. */
export async function enviarDocumentoFaltante(http: HttpClient, p: Pendencia, arquivo: File) {
  const corpo = new FormData()
  corpo.append('arquivo', arquivo)
  corpo.append('tipo', p.referencia ?? 'OUTRO')
  await http.request('POST', `/v1/associados/${p.associadoId}/documentos`, { body: corpo })
  return obterRevisao(http, p.id)
}

export const TIPOS_ACEITOS = ['application/pdf', 'image/jpeg', 'image/png']
export const LIMITE_BYTES = 10 * 1024 * 1024
