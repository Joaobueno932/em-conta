import { obterContrato } from '@/features/associados/contratos/contratos-api'
import type { components } from '@/shared/api/contract/schema'
import { ApiError, type HttpClient } from '@/shared/api/http-client'

/**
 * Funil de vendas lido da API (/oportunidades e /funil, M10, decisões provisórias de 06/12/2026).
 * Etapas, motivos de perda e critérios de "não se encaixa" ficam em tabela (`/funil/configuracao`).
 * A oportunidade não cria cadastro em Associados: o contrato é gerado em Contratos para um associado
 * já cadastrado e ligado aqui; a conversão (etapa Associados) vem do contrato assinado, nunca por
 * arraste. Qualificação automática e proposta ficam fora até a DP-02. As telas usam as formas
 * abaixo; este arquivo converte.
 */
type OportunidadeApi = components['schemas']['Oportunidade']
type ConfiguracaoApi = components['schemas']['ConfiguracaoFunil']
type ResumoApi = components['schemas']['ResumoFunil']
type OrigemApi = OportunidadeApi['origem']

export type Etapa =
  'OPORTUNIDADE' | 'NEGOCIACAO' | 'PENDENTE' | 'ASSOCIADO' | 'PERDIDO' | 'NAO_ENCAIXA'
export type Origem = 'WhatsApp' | 'LP NOVO' | 'Indicação' | 'GDASH'

/** Colunas do quadro, na ordem da tabela `funil_etapa`. */
export const ETAPAS: { valor: Etapa; rotulo: string; resultado?: boolean }[] = [
  { valor: 'OPORTUNIDADE', rotulo: 'Oportunidades' },
  { valor: 'NEGOCIACAO', rotulo: 'Em negociação' },
  { valor: 'PENDENTE', rotulo: 'Pendente assinatura' },
  { valor: 'ASSOCIADO', rotulo: 'Associados', resultado: true },
  { valor: 'PERDIDO', rotulo: 'Perdido', resultado: true },
  { valor: 'NAO_ENCAIXA', rotulo: 'Não se encaixa', resultado: true },
]
const ORIGEM: Record<OrigemApi, Origem> = {
  WHATSAPP: 'WhatsApp',
  LP: 'LP NOVO',
  INDICACAO: 'Indicação',
  GDASH: 'GDASH',
}
const ORIGEM_API = Object.fromEntries(Object.entries(ORIGEM).map(([k, v]) => [v, k])) as Record<
  Origem,
  OrigemApi
>
export const ORIGENS: Origem[] = ['WhatsApp', 'LP NOVO', 'Indicação']
/** Filtros: inclui as oportunidades importadas do GDASH (não se cria oportunidade com essa origem). */
export const ORIGENS_FILTRO: Origem[] = [...ORIGENS, 'GDASH']

export interface ItemFunil {
  id: number
  rotulo: string
  rotuloResumo: string
}
export interface ConfiguracaoFunil {
  motivosPerda: ItemFunil[]
  criterios: ItemFunil[]
}

export interface Tarefa {
  id: number
  titulo: string
  /** DD/MM/AAAA. */
  prazo: string
  responsavel: string
  concluida?: string
  descricao?: string
}
export interface Evento {
  tipo: 'Alteração' | 'Nota' | 'WhatsApp' | 'Atividade'
  texto: string
  hora: string
  corpo?: string
}
export interface Criterio {
  titulo: string
  detalhe: string
  resultado: 'ATENDE' | 'INSUFICIENTE' | 'NAO_ATENDE'
}
export interface Contrato {
  id: number
  codigo: string
  modelo: string
  assinaturas: number
  exigidas: number
  envio: 'PROCESSANDO' | 'ENVIADO' | 'FALHA'
  /** Signatário da vez (para a simulação do retorno, só com o sistema de assinatura falso). */
  daVez?: number
  simulacao?: boolean
}

export interface Oportunidade {
  id: number
  codigo: string
  nome: string
  feminino: boolean
  origem: Origem
  conversa?: string
  responsavel: string | null
  responsavelId: number | null
  etapa: Etapa
  /** DD/MM/AAAA. */
  entrada: string
  /** DD/MM/AAAA hh:mm. */
  desde: string
  cpf: string
  telefone: string
  email: string
  /** UCs e qualificação ainda não vêm do backend (dependem da fatura e da DP-02). */
  ucs: { uc: string; nome: string; endereco: string }[]
  criterios: Criterio[]
  proposta?: { codigo: string; situacao: string; consumo: string }
  contrato?: Contrato
  associadoId: number | null
  tarefas: Tarefa[]
  historico: Evento[]
  pendencia?: string
  resultado?: { data: string; texto: string }
  versao: number
}

export interface FiltroOportunidades {
  busca: string
  etapas: Etapa[]
  origens: Origem[]
  /** Ids dos responsáveis (texto, como na URL). */
  responsaveis: string[]
  tarefas: ('PENDENTE' | 'VENCIDA')[]
}

export interface ResumoFunil {
  entradas: number
  convertidas: number
  abertas: number
  perdidas: number
  naoEncaixam: number
  funil: { negociacao: number; pendente: number }
  perdas: { motivo: string; total: number }[]
  naoEncaixa: { criterio: string; total: number }[]
  porEtapa: { etapa: Etapa; total: number }[]
}

export const chavesFunil = {
  todas: ['funil'] as const,
  configuracao: ['funil', 'configuracao'] as const,
  abertas: ['funil', 'abertas'] as const,
  lista: (f: FiltroOportunidades) => ['funil', 'lista', f] as const,
  detalhe: (id: number) => ['funil', 'detalhe', id] as const,
  resumo: (f: object) => ['funil', 'resumo', f] as const,
}

const doisDigitos = (n: number) => String(n).padStart(2, '0')
const data = (instante: string) => {
  const d = new Date(instante)
  return `${doisDigitos(d.getDate())}/${doisDigitos(d.getMonth() + 1)}/${d.getFullYear()}`
}
const dataHora = (instante: string) => {
  const d = new Date(instante)
  return `${data(instante)} ${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
}
/** AAAA-MM-DD → DD/MM/AAAA. */
const diaBr = (iso: string) => iso.split('-').reverse().join('/')
const telefoneBr = (t: string) =>
  t.length === 11
    ? `(${t.slice(0, 2)}) ${t.slice(2, 7)}-${t.slice(7)}`
    : t.length === 10
      ? `(${t.slice(0, 2)}) ${t.slice(2, 6)}-${t.slice(6)}`
      : t

const paraData = (br: string) => {
  const [d, m, a] = br.slice(0, 10).split('/').map(Number)
  return new Date(a!, m! - 1, d!)
}
const hoje = () => {
  const d = new Date()
  return new Date(d.getFullYear(), d.getMonth(), d.getDate())
}
export const diasDesde = (br: string) =>
  Math.max(0, Math.round((hoje().getTime() - paraData(br).getTime()) / 86400000))
export const rotuloEtapa = (e: Etapa) => ETAPAS.find((x) => x.valor === e)!.rotulo
export const tarefaAberta = (o: Oportunidade) => o.tarefas.find((t) => !t.concluida)
export const vencida = (t: Tarefa) => paraData(t.prazo) < hoje()

const TIPO_EVENTO: Record<OportunidadeApi['eventos'][number]['tipo'], Evento['tipo']> = {
  ETAPA: 'Alteração',
  NOTA: 'Nota',
  ATIVIDADE: 'Atividade',
}
const minuscula = (t: string) => `${t.charAt(0).toLowerCase()}${t.slice(1)}`

export function oportunidade(o: OportunidadeApi, c?: ConfiguracaoFunil): Oportunidade {
  const motivo = c?.motivosPerda.find((m) => m.id === o.motivoPerdaId)?.rotulo
  const resultado = !o.resultadoEm
    ? undefined
    : {
        data: data(o.resultadoEm),
        texto:
          o.etapa === 'ASSOCIADO'
            ? 'Ver associado · aguardando 1ª fatura'
            : o.etapa === 'PERDIDO'
              ? `Motivo: ${motivo ? minuscula(motivo) : '—'}`
              : `Critério: ${(o.resultadoTexto ?? '').replace(/\.$/, '')}`,
      }
  return {
    id: o.id,
    codigo: o.codigo,
    nome: o.nome,
    feminino: false,
    origem: ORIGEM[o.origem],
    responsavel: o.responsavel?.nome ?? null,
    responsavelId: o.responsavel?.id ?? null,
    etapa: o.etapa as Etapa,
    entrada: data(o.criadoEm),
    desde: dataHora(o.etapaDesde),
    cpf: o.cpfMascarado ?? '—',
    telefone: telefoneBr(o.telefone),
    email: o.email ?? '—',
    ucs: [],
    criterios: [],
    contrato: o.contratoId
      ? {
          id: o.contratoId,
          codigo: `Contrato #${o.contratoId}`,
          modelo: '',
          assinaturas: 0,
          exigidas: 2,
          envio: 'ENVIADO',
        }
      : undefined,
    associadoId: o.associadoId ?? null,
    tarefas: o.tarefas.map((t) => ({
      id: t.id,
      titulo: t.titulo,
      prazo: diaBr(t.prazo),
      responsavel: t.responsavel.nome,
      concluida: t.concluidaEm ? data(t.concluidaEm) : undefined,
      descricao: t.descricao ?? undefined,
    })),
    historico: o.eventos.map((e) => ({
      tipo: TIPO_EVENTO[e.tipo],
      texto: e.autor ? `${e.texto} (por ${e.autor.nome})` : e.texto,
      hora: dataHora(e.ocorridoEm),
      corpo: e.corpo ?? undefined,
    })),
    pendencia: o.pendencia ?? undefined,
    resultado,
    versao: o.versao,
  }
}

export async function obterConfiguracao(http: HttpClient): Promise<ConfiguracaoFunil> {
  const c = await http.get<ConfiguracaoApi>('/v1/funil/configuracao')
  return { motivosPerda: c.motivosPerda, criterios: c.criterios }
}

function parametros(f: FiltroOportunidades) {
  const p = new URLSearchParams()
  if (f.busca.trim()) p.set('busca', f.busca.trim())
  for (const e of f.etapas) p.append('etapa', e)
  for (const o of f.origens) p.append('origem', ORIGEM_API[o])
  for (const r of f.responsaveis) p.append('responsavelId', r)
  // Pendente inclui as vencidas; só "vencida" restringe.
  if (f.tarefas.length) p.set('tarefas', f.tarefas.includes('PENDENTE') ? 'PENDENTE' : 'VENCIDA')
  return p
}

export async function listarOportunidades(http: HttpClient, f: FiltroOportunidades) {
  const [lista, c] = await Promise.all([
    http.get<OportunidadeApi[]>(`/v1/oportunidades?${parametros(f)}`),
    obterConfiguracao(http),
  ])
  return lista.map((o) => oportunidade(o, c))
}

/** Abertas (Oportunidades, Em negociação e Pendente assinatura), para a contagem das abas. */
export async function contarAbertas(http: HttpClient) {
  const p = new URLSearchParams()
  for (const e of ['OPORTUNIDADE', 'NEGOCIACAO', 'PENDENTE']) p.append('etapa', e)
  return (await http.get<OportunidadeApi[]>(`/v1/oportunidades?${p}`)).length
}

/** Detalhe com a situação do contrato ligado (assinaturas e envio) quando houver. */
export async function obterOportunidade(http: HttpClient, id: number) {
  const [o, c] = await Promise.all([
    http.get<OportunidadeApi>(`/v1/oportunidades/${id}`),
    obterConfiguracao(http),
  ])
  const x = oportunidade(o, c)
  if (!o.contratoId) return x
  try {
    const ct = await obterContrato(http, o.contratoId)
    x.contrato = {
      id: ct.id,
      codigo: ct.numero,
      modelo: ct.modelo,
      assinaturas: ct.assinaturas,
      exigidas: ct.signatarios,
      envio: ct.situacao === 'RASCUNHO' ? 'FALHA' : 'ENVIADO',
      daVez: ct.pessoas.find((p) => p.situacao === 'ENVIADO')?.id,
      simulacao: ct.simulacao,
    }
  } catch {
    // Sem contratos:consultar, fica o resumo da oportunidade.
  }
  return x
}

/**
 * Visão geral das oportunidades criadas no período (coorte): `inicio` e `fim` são dias locais
 * (AAAA-MM-DD, inclusivos).
 */
export async function resumoFunil(
  http: HttpClient,
  f: { inicio: string; fim: string; responsavelId: string; origem: Origem | '' },
): Promise<ResumoFunil> {
  const fim = new Date(`${f.fim}T00:00:00`)
  fim.setDate(fim.getDate() + 1)
  const p = new URLSearchParams({
    inicio: new Date(`${f.inicio}T00:00:00`).toISOString(),
    fim: fim.toISOString(),
  })
  if (f.responsavelId) p.set('responsavelId', f.responsavelId)
  if (f.origem) p.set('origem', ORIGEM_API[f.origem])
  const r = await http.get<ResumoApi>(`/v1/funil/resumo?${p}`)
  return {
    entradas: r.entradas,
    convertidas: r.convertidas,
    abertas: r.abertas,
    perdidas: r.perdidas,
    naoEncaixam: r.naoEncaixam,
    funil: { negociacao: r.alcancaramNegociacao, pendente: r.alcancaramPendente },
    perdas: Object.entries(r.perdas).map(([motivo, total]) => ({ motivo, total })),
    naoEncaixa: Object.entries(r.naoEncaixa).map(([criterio, total]) => ({ criterio, total })),
    porEtapa: (['OPORTUNIDADE', 'NEGOCIACAO', 'PENDENTE'] as Etapa[]).map((etapa) => ({
      etapa,
      total: r.porEtapa[etapa] ?? 0,
    })),
  }
}

// ------------------------------------------------------------------ ações

const post = (http: HttpClient, caminho: string, body?: unknown) =>
  http.request<OportunidadeApi>('POST', caminho, body === undefined ? {} : { body })

export interface NovaOportunidade {
  nome: string
  telefone: string
  cpf: string
  email: string
  origem: Origem
  responsavelId: number | null
}

/** Cadastro existente ou oportunidade aberta com o telefone/CPF: nada é criado nem sobrescrito. */
export interface Duplicidade {
  mensagem: string
  associadoId?: number
  nome?: string
  oportunidadeId?: number
}

export function duplicidadeDe(e: unknown): Duplicidade | null {
  if (!(e instanceof ApiError) || e.codigo !== 'DUPLICIDADE') return null
  const p = e.problem ?? {}
  return {
    mensagem: typeof p.detail === 'string' ? p.detail : 'Possível duplicidade.',
    associadoId: typeof p.associadoId === 'number' ? p.associadoId : undefined,
    nome: typeof p.nome === 'string' ? p.nome : undefined,
    oportunidadeId: typeof p.oportunidadeId === 'number' ? p.oportunidadeId : undefined,
  }
}

export async function criarOportunidade(http: HttpClient, n: NovaOportunidade) {
  return oportunidade(
    await post(http, '/v1/oportunidades', {
      nome: n.nome.trim(),
      telefone: n.telefone,
      cpf: n.cpf.trim() || undefined,
      email: n.email.trim() || undefined,
      origem: ORIGEM_API[n.origem],
      responsavelId: n.responsavelId ?? undefined,
    }),
  )
}

export function iniciarNegociacao(http: HttpClient, o: Oportunidade, responsavelId: number) {
  return post(http, `/v1/oportunidades/${o.id}/negociacao`, { versao: o.versao, responsavelId })
}

export function ligarContrato(http: HttpClient, o: Oportunidade, contratoId: number) {
  return post(http, `/v1/oportunidades/${o.id}/contrato`, { versao: o.versao, contratoId })
}

export function marcarPerdido(
  http: HttpClient,
  o: Oportunidade,
  motivoId: number,
  observacao: string,
) {
  return post(http, `/v1/oportunidades/${o.id}/perda`, {
    versao: o.versao,
    motivoId,
    observacao: observacao.trim() || undefined,
  })
}

export function registrarNaoEncaixa(
  http: HttpClient,
  o: Oportunidade,
  criterioId: number,
  evidencia: string,
) {
  return post(http, `/v1/oportunidades/${o.id}/nao-encaixa`, {
    versao: o.versao,
    criterioId,
    evidencia,
  })
}

export function salvarTarefa(
  http: HttpClient,
  o: Oportunidade,
  t: { titulo: string; descricao: string; prazo: string; responsavelId: number | null },
) {
  return post(http, `/v1/oportunidades/${o.id}/tarefas`, {
    titulo: t.titulo,
    descricao: t.descricao || undefined,
    prazo: t.prazo,
    responsavelId: t.responsavelId ?? undefined,
  })
}

export function concluirTarefa(http: HttpClient, o: Oportunidade, tarefaId: number) {
  return post(http, `/v1/oportunidades/${o.id}/tarefas/${tarefaId}/conclusao`)
}

/** Regras de movimentação do quadro (OV-V09, OV-V10), as mesmas que o backend aplica. */
export function motivoBloqueio(o: Oportunidade, destino: Etapa): string | null {
  const ordem: Etapa[] = ['OPORTUNIDADE', 'NEGOCIACAO', 'PENDENTE']
  if (destino === o.etapa) return null
  if (['ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA'].includes(o.etapa))
    return 'Resultado final: a oportunidade não volta ao funil.'
  if (destino === 'ASSOCIADO') return 'Exige assinaturas concluídas'
  if (ordem.indexOf(destino) >= 0 && ordem.indexOf(destino) < ordem.indexOf(o.etapa))
    return 'Retrocesso de etapa: não permitido'
  if (destino === 'PENDENTE' && o.etapa === 'OPORTUNIDADE') return 'Exige negociação iniciada'
  return null
}
