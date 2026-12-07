import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Contratos lidos da API (/contratos, M9): gerados do modelo disponível de Documentos com os dados do
 * associado, assinados em ordem (associado, depois a Em Conta) pelo sistema de assinatura — nesta
 * etapa, o adaptador falso, cujo retorno a tela pode simular. As telas usam as formas abaixo.
 */
type ResumoApi = components['schemas']['ContratoResumo']
type DetalheApi = components['schemas']['Contrato']
type PaginaApi = components['schemas']['PaginaContratos']
export type Candidato = components['schemas']['CandidatoContrato']

export type SituacaoAssinatura = ResumoApi['situacao']
export type AbaContratos = 'todos' | 'assinados' | 'aguardando' | 'recusados'
export type OrdemContratos = '' | 'criado' | 'concluido'

export interface ContratoResumo {
  id: number
  numero: string
  documento: string
  associado: string
  associadoId: number
  situacao: SituacaoAssinatura
  assinaturas: number
  signatarios: number
  criadoEm: string
  concluidoEm: string | null
  versao: number
}

export interface Signatario {
  id: number
  nome: string
  papel: string
  /** E-mail mascarado. */
  contato?: string
  situacao: string
  assinadoEm: string | null
}

export type TipoEvento = DetalheApi['eventos'][number]['tipo'] | 'VISUALIZADO'

export interface EventoContrato {
  tipo: TipoEvento
  titulo: string
  detalhe: string
  em: string
}

export interface UcContrato {
  nome: string
  numero: string
  situacao: 'EM_CONTRATACAO' | 'CONTRATADA' | 'FATURANDO'
}

export interface ContratoDetalhe extends ContratoResumo {
  documentoAssociado?: string
  criadoPor: string
  modelo: string
  modeloId: number
  /** Versão do modelo usada. */
  versaoModelo: number
  link: string | null
  pessoas: Signatario[]
  eventos: EventoContrato[]
  ucs: UcContrato[]
  motivoCancelamento: string | null
  simulacao: boolean
}

export interface FiltroContratos {
  aba: AbaContratos
  situacoes: SituacaoAssinatura[]
  documentos: string[]
  de: string
  ate: string
  busca: string
  ordem: OrdemContratos
  pagina: number
  tamanho: number
}

export interface Contagens {
  todos: number
  assinados: number
  aguardando: number
  recusados: number
}

export const TAMANHOS_PAGINA_CONTRATOS = [8, 16, 32] as const

export const SITUACOES_DA_ABA: Record<AbaContratos, SituacaoAssinatura[]> = {
  todos: [],
  assinados: ['ASSINADO'],
  aguardando: ['RASCUNHO', 'AGUARDANDO', 'PARCIAL'],
  recusados: ['RECUSADO'],
}

const TIPO_DO_DOCUMENTO: Record<string, string> = {
  'Termo de Adesão': 'ADESAO',
  'Aditivo de UC': 'ADITIVO',
  'Termo de Cancelamento': 'CANCELAMENTO',
}
export const TIPOS_DOCUMENTO = Object.keys(TIPO_DO_DOCUMENTO)

export const chavesContratos = {
  todos: ['contratos'] as const,
  lista: (filtro: FiltroContratos) => ['contratos', 'lista', filtro] as const,
  exportacao: (filtro: FiltroContratos) => ['contratos', 'exportacao', filtro] as const,
  detalhe: (id: number) => ['contratos', 'detalhe', id] as const,
  doAssociado: (id: number) => ['contratos', 'associado', id] as const,
  motivos: ['contratos', 'motivos'] as const,
}

const dia = (instante?: string | null) => (instante ? instante.slice(0, 10) : null)

function resumo(r: ResumoApi): ContratoResumo {
  return {
    id: r.id,
    numero: r.numero,
    documento: r.documento,
    associado: r.associadoNome,
    associadoId: r.associadoId,
    situacao: r.situacao,
    assinaturas: r.assinaturas,
    signatarios: r.signatarios,
    criadoEm: dia(r.criadoEm)!,
    concluidoEm: dia(r.concluidoEm),
    versao: r.versao,
  }
}

const inicioDoDia = (d: string) => new Date(`${d}T00:00:00`).toISOString()
const fimDoDia = (d: string) => {
  const x = new Date(`${d}T00:00:00`)
  x.setDate(x.getDate() + 1)
  return x.toISOString()
}

function parametros(f: FiltroContratos, extra: Record<string, string> = {}) {
  const p = new URLSearchParams({ pagina: String(f.pagina), tamanho: String(f.tamanho), ...extra })
  const situacoes = f.situacoes.length ? f.situacoes : SITUACOES_DA_ABA[f.aba]
  if (situacoes.length) p.set('situacao', situacoes.join(','))
  if (f.documentos.length === 1) p.set('tipo', TIPO_DO_DOCUMENTO[f.documentos[0]!] ?? '')
  if (f.busca.trim()) p.set('busca', f.busca.trim())
  if (f.de) p.set('desde', inicioDoDia(f.de))
  if (f.ate) p.set('ate', fimDoDia(f.ate))
  return p
}

export async function listarContratos(http: HttpClient, f: FiltroContratos) {
  const pagina = await http.get<PaginaApi>(`/v1/contratos?${parametros(f)}`)
  let itens = pagina.itens.map(resumo)
  if (f.ordem === 'concluido')
    itens = [...itens].sort((a, b) => (b.concluidoEm ?? '').localeCompare(a.concluidoEm ?? ''))
  return {
    itens,
    totalItens: pagina.totalItens,
    totalPaginas: pagina.totalPaginas,
    contagens: pagina.contagens as Contagens,
  }
}

export async function contarParaExportacao(http: HttpClient, f: FiltroContratos) {
  const atuais = await http.get<PaginaApi>(
    `/v1/contratos?${parametros({ ...f, pagina: 0, tamanho: 1 })}`,
  )
  return { todos: atuais.contagens.todos, atuais: atuais.totalItens }
}

const TITULO_EVENTO: Record<string, string> = {
  GERADO: 'Documento gerado',
  ENVIADO: 'Enviado para assinatura',
  FALHA_ENVIO: 'Falha no envio para assinatura',
  LEMBRETE: 'Lembrete enviado',
  ASSINADO: 'Assinado',
  RECUSADO: 'Recusado',
  CONCLUIDO: 'Assinaturas concluídas',
  CANCELADO: 'Solicitação cancelada',
}

export function detalhar(d: DetalheApi): ContratoDetalhe {
  const r = resumo(d.resumo)
  return {
    ...r,
    criadoPor: d.criadoPor.nome,
    modelo: d.resumo.documento,
    modeloId: d.modeloId,
    versaoModelo: d.modeloVersao,
    link: null,
    pessoas: d.signatarios.map((s) => ({
      id: s.id,
      nome: s.nome,
      papel: s.papel === 'ASSOCIADO' ? `Associado · ${r.associado}` : 'Responsável · Em Conta',
      contato: s.email,
      situacao: s.situacao,
      assinadoEm: s.assinadoEm ?? null,
    })),
    eventos: [...d.eventos].reverse().map((e) => ({
      tipo: e.tipo,
      titulo:
        e.tipo === 'ASSINADO' || e.tipo === 'RECUSADO'
          ? `${TITULO_EVENTO[e.tipo]} por ${e.detalhe ?? ''}`.trim()
          : TITULO_EVENTO[e.tipo]!,
      detalhe:
        e.tipo === 'ASSINADO' || e.tipo === 'RECUSADO'
          ? 'via sistema de assinatura'
          : (e.detalhe ?? (e.autor ? e.autor.nome : '')),
      em: e.ocorridoEm,
    })),
    ucs: d.ucs.map((u) => ({
      nome: u.denominacao ?? 'UC',
      numero: `UC ${u.numero}`,
      situacao: r.situacao === 'ASSINADO' ? 'CONTRATADA' : 'EM_CONTRATACAO',
    })),
    motivoCancelamento: d.motivoCancelamento ?? null,
    simulacao: d.simulacao,
  }
}

export async function obterContrato(http: HttpClient, id: number) {
  return detalhar(await http.get<DetalheApi>(`/v1/contratos/${id}`))
}

export function listarMotivosCancelamento(http: HttpClient) {
  return http.get<string[]>('/v1/contratos/motivos-cancelamento')
}

export async function cancelarSolicitacao(
  http: HttpClient,
  c: Pick<ContratoResumo, 'id' | 'versao'>,
  motivo: string,
  observacao = '',
) {
  return detalhar(
    await http.request<DetalheApi>('POST', `/v1/contratos/${c.id}/cancelamento`, {
      body: { versao: c.versao, motivo, observacao: observacao.trim() || undefined },
    }),
  )
}

/** Contratos de um associado, do mais antigo ao mais novo (aba Contratos da página, AD-03). */
export async function contratosDoAssociado(http: HttpClient, associadoId: number) {
  const pagina = await http.get<PaginaApi>(`/v1/contratos?associadoId=${associadoId}&tamanho=100`)
  return pagina.itens.map(resumo).sort((a, b) => a.criadoEm.localeCompare(b.criadoEm))
}

export async function temAdesaoAssinada(http: HttpClient, associadoId: number) {
  const pagina = await http.get<PaginaApi>(
    `/v1/contratos?associadoId=${associadoId}&tipo=ADESAO&situacao=ASSINADO&tamanho=1`,
  )
  return pagina.totalItens > 0
}

// ------------------------------------------------------------------ novo contrato

export function buscarCandidatos(http: HttpClient, busca: string) {
  return http.get<Candidato[]>(`/v1/contratos/candidatos?busca=${encodeURIComponent(busca.trim())}`)
}

export interface NovoContrato {
  associadoId: number
  ucIds: number[]
  modeloId: number
}

export function previaContrato(http: HttpClient, novo: NovoContrato) {
  return http.request<Blob>('POST', '/v1/contratos/previa', { body: novo, binario: true })
}

export async function criarContrato(http: HttpClient, novo: NovoContrato) {
  return detalhar(await http.request<DetalheApi>('POST', '/v1/contratos', { body: novo }))
}

export async function reenviarContrato(http: HttpClient, id: number) {
  return detalhar(await http.request<DetalheApi>('POST', `/v1/contratos/${id}/envio`))
}

/** Só com o sistema de assinatura falso (homologação): o signatário da vez assina ou recusa. */
export async function simularAssinatura(
  http: HttpClient,
  id: number,
  signatarioId: number,
  assinou: boolean,
) {
  return detalhar(
    await http.request<DetalheApi>('POST', `/v1/contratos/${id}/assinaturas/simulacao`, {
      body: { signatarioId, assinou, motivo: assinou ? undefined : 'Recusa simulada' },
    }),
  )
}

export const enderecoDocumento = (id: number) => `/api/v1/contratos/${id}/documento`
