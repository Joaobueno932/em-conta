import { ref } from 'vue'

import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Documentos — modelos de documento (DC, DE, PV, OD e SM) lidos da API (/documentos). Cada modelo tem versões:
 * no máximo uma disponível (a usada ao gerar documentos) e um rascunho em edição; as anteriores ficam
 * preservadas. O texto é uma lista de blocos com campos `{{chave}}`; o bloco de UCs repete uma linha por UC.
 * O catálogo de campos vem do backend (GET /documentos/campos). Os textos oficiais são cadastrados pela Em
 * Conta: o sistema não traz nenhum modelo pronto.
 *
 * As telas usam as formas abaixo (tipos com rótulo, blocos em minúsculas); este arquivo converte de e para a API.
 */
type ModeloApi = components['schemas']['ModeloDocumento']
type VersaoApi = components['schemas']['VersaoModeloDocumento']
type ResumoApi = components['schemas']['ModeloDocumentoResumo']
type BlocoApi = components['schemas']['BlocoDocumento']
type TipoApi = ResumoApi['tipo']

/** Tipo do modelo. "Aviso de inadimplência" é o texto do e-mail do caso de inadimplência: não vira contrato. */
export type TipoContrato = 'Adesão' | 'Aditivo' | 'Cancelamento' | 'Aviso de inadimplência'

/** Tipos que viram contrato (a tela de novo contrato só oferece estes). */
export const TIPOS_DE_CONTRATO: TipoContrato[] = ['Adesão', 'Aditivo', 'Cancelamento']
export const TIPOS_DE_MODELO: TipoContrato[] = [...TIPOS_DE_CONTRATO, 'Aviso de inadimplência']

const TIPO_API: Record<TipoContrato, TipoApi> = {
  Adesão: 'ADESAO',
  Aditivo: 'ADITIVO',
  Cancelamento: 'CANCELAMENTO',
  'Aviso de inadimplência': 'AVISO_INADIMPLENCIA',
}
const TIPO_TELA: Record<TipoApi, TipoContrato> = {
  ADESAO: 'Adesão',
  ADITIVO: 'Aditivo',
  CANCELAMENTO: 'Cancelamento',
  AVISO_INADIMPLENCIA: 'Aviso de inadimplência',
}

export interface Campo {
  chave: string
  rotulo: string
  origem: string
  grupo: string
  daTabelaDeUcs: boolean
  exemplo: string
}

/** Catálogo carregado do backend (vazio até a primeira leitura). */
export const CAMPOS = ref<Campo[]>([])
export const campo = (chave: string) => CAMPOS.value.find((c) => c.chave === chave)

export function carregarCampos(http: HttpClient) {
  return http.get<Campo[]>('/v1/documentos/campos').then((lista) => {
    CAMPOS.value = lista
    return lista
  })
}

/** Bloco do documento: título, parágrafo com campos `{{chave}}` ou a tabela repetível de UCs. */
export type Bloco =
  | { tipo: 'titulo'; texto: string }
  | { tipo: 'paragrafo'; texto: string }
  | { tipo: 'ucs'; colunas: string[] }

export interface Versao {
  numero: number
  situacao: 'DISPONIVEL' | 'RASCUNHO' | 'ANTERIOR'
  data: string
  autor: string
  blocos: Bloco[]
  nota?: string
  /** Versão do registro, para a edição concorrente. */
  versao: number
}

/** Qual aviso da régua de inadimplência o modelo "Aviso de inadimplência" é. */
export type TipoAviso = NonNullable<ResumoApi['tipoAviso']>
export const ROTULO_TIPO_AVISO: Record<TipoAviso, string> = {
  COBRANCA_DIARIA: 'Cobrança diária',
  AVISO_PROTESTO: 'Aviso de protesto',
  AVISO_NEGATIVACAO: 'Aviso de negativação',
  AVISO_RESCISAO: 'Aviso de rescisão',
  AVISO_JUDICIALIZACAO: 'Aviso de judicialização',
}

export interface Modelo {
  id: number
  nome: string
  tipo: TipoContrato
  /** Só no aviso de inadimplência; ausente = não informado (o envio pede que se informe). */
  tipoAviso?: TipoAviso
  atualizado: string
  autor: string
  versao: number
  versaoDisponivel?: number
  versaoRascunho?: number
  versoes: Versao[]
}

export const disponivel = (m: Modelo) => m.versoes.find((v) => v.situacao === 'DISPONIVEL')
export const rascunho = (m: Modelo) => m.versoes.find((v) => v.situacao === 'RASCUNHO')

const dataHora = (instante: string) => {
  const d = new Date(instante)
  const dois = (n: number) => String(n).padStart(2, '0')
  return `${dois(d.getDate())}/${dois(d.getMonth() + 1)}/${d.getFullYear()} ${dois(d.getHours())}:${dois(d.getMinutes())}`
}

function bloco(b: BlocoApi): Bloco {
  if (b.tipo === 'UCS') return { tipo: 'ucs', colunas: b.colunas ?? [] }
  return { tipo: b.tipo === 'TITULO' ? 'titulo' : 'paragrafo', texto: b.texto ?? '' }
}

function blocoApi(b: Bloco): BlocoApi {
  return b.tipo === 'ucs'
    ? { tipo: 'UCS', colunas: b.colunas }
    : { tipo: b.tipo === 'titulo' ? 'TITULO' : 'PARAGRAFO', texto: b.texto }
}

function versao(v: VersaoApi): Versao {
  return {
    numero: v.numero,
    situacao: v.situacao,
    data: dataHora(v.disponibilizadoEm ?? v.atualizadoEm),
    autor: (v.disponibilizadoPor ?? v.atualizadoPor).nome,
    blocos: v.blocos.map(bloco),
    nota: v.nota ?? undefined,
    versao: v.versao,
  }
}

function resumo(r: ResumoApi, versoes: Versao[] = []): Modelo {
  return {
    id: r.id,
    nome: r.nome,
    tipo: TIPO_TELA[r.tipo],
    tipoAviso: r.tipoAviso ?? undefined,
    atualizado: dataHora(r.atualizadoEm),
    autor: r.atualizadoPor.nome,
    versao: r.versao,
    versaoDisponivel: r.versaoDisponivel ?? undefined,
    versaoRascunho: r.versaoRascunho ?? undefined,
    versoes,
  }
}

const modelo = (m: ModeloApi): Modelo => resumo(m.modelo, m.versoes.map(versao))

/** Na lista só há os números: monta versões mínimas para os selos da tela. */
function resumoComSelos(r: ResumoApi): Modelo {
  const m = resumo(r)
  const selo = (numero: number, situacao: Versao['situacao']): Versao => ({
    numero,
    situacao,
    data: m.atualizado,
    autor: m.autor,
    blocos: [],
    versao: 0,
  })
  m.versoes = [
    ...(r.versaoRascunho ? [selo(r.versaoRascunho, 'RASCUNHO')] : []),
    ...(r.versaoDisponivel ? [selo(r.versaoDisponivel, 'DISPONIVEL')] : []),
  ]
  return m
}

export const chavesDocumentos = {
  todas: ['documentos'] as const,
  lista: (f: object) => ['documentos', 'lista', f] as const,
  modelo: (id: number) => ['documentos', 'modelo', id] as const,
  campos: ['documentos', 'campos'] as const,
}

const SITUACAO_API: Record<string, string> = {
  DISPONIVEL: 'DISPONIVEL',
  RASCUNHO: 'RASCUNHO',
  SEM_DISPONIVEL: 'SEM_DISPONIVEL',
}

/** Vários tipos marcados: a API filtra um; com mais de um, a lista é filtrada aqui. */
export async function listarModelos(
  http: HttpClient,
  f: { busca: string; tipos: TipoContrato[]; situacao: string },
): Promise<Modelo[]> {
  const params = new URLSearchParams({ tamanho: '100' })
  if (f.busca.trim()) params.set('busca', f.busca.trim())
  if (f.tipos.length === 1) params.set('tipo', TIPO_API[f.tipos[0]!])
  if (SITUACAO_API[f.situacao]) params.set('situacao', SITUACAO_API[f.situacao]!)
  const pagina = await http.get<components['schemas']['PaginaModelosDocumento']>(
    `/v1/documentos/modelos?${params}`,
  )
  return pagina.itens
    .map(resumoComSelos)
    .filter((m) => f.tipos.length <= 1 || f.tipos.includes(m.tipo))
}

export async function obterModelo(http: HttpClient, id: number) {
  return modelo(await http.get<ModeloApi>(`/v1/documentos/modelos/${id}`))
}

export async function criarModelo(
  http: HttpClient,
  nome: string,
  tipo: TipoContrato,
  tipoAviso?: TipoAviso,
) {
  return modelo(
    await http.request<ModeloApi>('POST', '/v1/documentos/modelos', {
      body: { nome, tipo: TIPO_API[tipo], tipoAviso },
    }),
  )
}

export async function renomearModelo(
  http: HttpClient,
  id: number,
  versaoAtual: number,
  nome: string,
  tipoAviso?: TipoAviso,
) {
  return modelo(
    await http.request<ModeloApi>('PUT', `/v1/documentos/modelos/${id}`, {
      body: { nome, versao: versaoAtual, tipoAviso },
    }),
  )
}

/** OD-05 "Editar versão disponível": abre o rascunho seguinte a partir dela. */
export async function abrirRascunho(http: HttpClient, id: number) {
  return modelo(await http.request<ModeloApi>('POST', `/v1/documentos/modelos/${id}/rascunho`))
}

/** DE-06 / DE-07: salva o rascunho; devolve o modelo atualizado. */
export async function salvarRascunho(
  http: HttpClient,
  id: number,
  versaoRascunho: number,
  blocos: Bloco[],
) {
  return modelo(
    await http.request<ModeloApi>('PUT', `/v1/documentos/modelos/${id}/rascunho`, {
      body: { versao: versaoRascunho, blocos: blocos.map(blocoApi) },
    }),
  )
}

/** OD-06: o rascunho vira a versão disponível; a anterior fica preservada. */
export async function disponibilizar(
  http: HttpClient,
  id: number,
  versaoRascunho: number,
  nota: string,
) {
  return modelo(
    await http.request<ModeloApi>('POST', `/v1/documentos/modelos/${id}/disponibilizacao`, {
      body: { versao: versaoRascunho, nota: nota || undefined },
    }),
  )
}

/** Prévia em PDF do texto atual (mesmo sem salvar), com os dados de exemplo do catálogo. */
export function previaPdf(http: HttpClient, titulo: string, blocos: Bloco[]): Promise<Blob> {
  return http.request<Blob>('POST', '/v1/documentos/previa', {
    body: { titulo, blocos: blocos.map(blocoApi) },
    binario: true,
  })
}

/** Campos `{{chave}}` sem correspondência no catálogo (DE-04, OD-07, OD-08, PV-04). */
export function camposNaoReconhecidos(blocos: Bloco[]): string[] {
  const chaves = new Set<string>()
  for (const b of blocos) {
    const textos = b.tipo === 'ucs' ? b.colunas.map((c) => `{{${c}}}`) : [b.texto]
    for (const t of textos)
      for (const m of t.matchAll(/\{\{\s*(\w+)\s*\}\}/g)) if (!campo(m[1]!)) chaves.add(m[1]!)
  }
  return [...chaves]
}

/** Valores de exemplo da prévia na tela, a partir do catálogo. */
export function exemploPrevia(): Record<string, string> {
  return Object.fromEntries(CAMPOS.value.map((c) => [c.chave, c.exemplo]))
}

/** UCs fictícias da prévia (as mesmas da prévia em PDF do backend). */
export const UCS_EXEMPLO = [
  {
    uc_numero: '6***8840',
    uc_endereco: 'Rua das Acácias, 120 · Campo Grande/MS',
    uc_consumo: '410 kWh',
  },
  {
    uc_numero: '6***8851',
    uc_endereco: 'Rua das Acácias, 122 · Campo Grande/MS',
    uc_consumo: '238 kWh',
  },
  {
    uc_numero: '6***9102',
    uc_endereco: 'Av. Afonso Pena, 900 · Campo Grande/MS',
    uc_consumo: '512 kWh',
  },
]
