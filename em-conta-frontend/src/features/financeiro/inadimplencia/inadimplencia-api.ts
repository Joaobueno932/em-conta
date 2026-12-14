import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Acompanhamento de inadimplência (/inadimplencia): um caso por associado com cobrança vencida, nas colunas da régua
 * (D+n em dias corridos). Consulta com `inadimplencia:consultar`; mover, contato, ação, parcela e responsável com
 * `inadimplencia:tratar`. Regras em docs/inadimplencia.md do backend.
 */
export type Cartao = components['schemas']['CartaoInadimplencia']
export type DetalheCaso = components['schemas']['DetalheCasoInadimplencia']
export type Quadro = components['schemas']['QuadroInadimplencia']
export type EventoCaso = components['schemas']['EventoCasoInadimplencia']
export type Coluna = Cartao['coluna']
export type Canal = NonNullable<EventoCaso['canal']>
export type TipoContato = NonNullable<EventoCaso['tipoContato']>
export type Resultado = NonNullable<EventoCaso['resultado']>
export type TipoAcao = NonNullable<EventoCaso['acao']>
export type Origem = components['schemas']['CobrancaVencidaInadimplencia']['origem']

/** Ordem da régua (1 a 9). */
export const COLUNAS: Coluna[] = [
  'EM_COBRANCA',
  'AVISO_PROTESTO',
  'PROTESTADO',
  'AVISO_NEGATIVACAO',
  'NEGATIVADO',
  'AVISO_JUDICIAL',
  'COBRANCA_JUDICIAL',
  'EM_ACORDO',
  'PRESCRITO',
]

export const ROTULO_COLUNA: Record<Coluna, string> = {
  EM_COBRANCA: 'Em cobrança',
  AVISO_PROTESTO: 'Aviso de protesto',
  PROTESTADO: 'Protestado',
  AVISO_NEGATIVACAO: 'Aviso de negativação/rescisão',
  NEGATIVADO: 'Negativado e excluído da usina',
  AVISO_JUDICIAL: 'Aviso de judicialização',
  COBRANCA_JUDICIAL: 'Cobrança judicial',
  EM_ACORDO: 'Em acordo',
  PRESCRITO: 'Prescrito',
}

/** Colunas em que entrar (avançando) exige registrar a ação. */
export const COLUNAS_DE_ACAO: Coluna[] = [
  'PROTESTADO',
  'NEGATIVADO',
  'COBRANCA_JUDICIAL',
  'EM_ACORDO',
]

/** Ação registrada junto ao entrar na coluna de ação. */
export const ACAO_DA_COLUNA: Partial<Record<Coluna, string>> = {
  PROTESTADO: 'Protesto em cartório',
  NEGATIVADO: 'Negativação no SCPC e exclusão da usina (marca Descadastrar por inadimplência)',
  COBRANCA_JUDICIAL: 'Ajuizamento',
  EM_ACORDO: 'Acordo, com as parcelas',
}

export const ordemColuna = (c: Coluna) => COLUNAS.indexOf(c) + 1

export const ROTULO_CANAL: Record<Canal, string> = {
  EMAIL: 'E-mail',
  WHATSAPP: 'WhatsApp',
  TELEFONE: 'Telefone',
  CARTA_AR: 'Carta com AR',
  PRESENCIAL: 'Presencial',
}

export const ROTULO_TIPO_CONTATO: Record<TipoContato, string> = {
  COBRANCA_DIARIA: 'Cobrança diária',
  AVISO_PROTESTO: 'Aviso de protesto',
  AVISO_NEGATIVACAO: 'Aviso de negativação',
  AVISO_RESCISAO: 'Aviso de rescisão',
  AVISO_JUDICIALIZACAO: 'Aviso de judicialização',
}

export const ROTULO_RESULTADO: Record<Resultado, string> = {
  SEM_RESPOSTA: 'Sem resposta',
  PROMESSA_PAGAMENTO: 'Promessa de pagamento',
  RECUSOU: 'Recusou',
  CONTATO_INVALIDO: 'Contato inválido',
  PAGOU: 'Pagou',
  OUTRO: 'Outro',
  AVISO_ENVIADO: 'Aviso enviado',
}

/** Avisos da régua que correspondem a cada coluna (o modal de e-mail sugere primeiro esses modelos). */
export const AVISOS_DA_COLUNA: Record<Coluna, TipoContato[]> = {
  EM_COBRANCA: ['COBRANCA_DIARIA'],
  AVISO_PROTESTO: ['AVISO_PROTESTO'],
  PROTESTADO: [],
  AVISO_NEGATIVACAO: ['AVISO_NEGATIVACAO', 'AVISO_RESCISAO'],
  NEGATIVADO: [],
  AVISO_JUDICIAL: ['AVISO_JUDICIALIZACAO'],
  COBRANCA_JUDICIAL: [],
  EM_ACORDO: [],
  PRESCRITO: [],
}

export const ROTULO_ACAO: Record<TipoAcao, string> = {
  PROTESTO: 'Protesto',
  RETIRADA_PROTESTO: 'Retirada de protesto',
  NEGATIVACAO_SCPC: 'Negativação no SCPC',
  RETIRADA_NEGATIVACAO: 'Retirada de negativação',
  EXCLUSAO_USINA: 'Exclusão da usina',
  RESCISAO_CONTRATO: 'Rescisão de contrato',
  AJUIZAMENTO: 'Ajuizamento',
  ACORDO: 'Acordo',
  PRESCRICAO: 'Prescrição',
  OUTRO: 'Outra ação',
}

/** Ações registradas sem mover o caso (acordo e prescrição só pelo movimento). */
export const ACOES_AVULSAS: TipoAcao[] = [
  'PROTESTO',
  'RETIRADA_PROTESTO',
  'NEGATIVACAO_SCPC',
  'RETIRADA_NEGATIVACAO',
  'EXCLUSAO_USINA',
  'RESCISAO_CONTRATO',
  'AJUIZAMENTO',
  'OUTRO',
]

export const ROTULO_ORIGEM: Record<Origem, string> = { EM_CONTA: 'Em Conta', GDASH: 'GDASH' }

export const ROTULO_MARCA: Record<Cartao['marcas'][number], string> = {
  SCPC: 'Negativado (SCPC)',
  PROTESTO: 'Protestado',
  COBRANCA_JUDICIAL: 'Cobrança judicial',
}

/** Descrição de um evento do histórico do caso. */
export function descreverEvento(e: EventoCaso): string {
  switch (e.tipo) {
    case 'ENTRADA':
      return `Entrou no quadro em ${e.colunaPara ? ROTULO_COLUNA[e.colunaPara] : '—'}`
    case 'REGULARIZADO':
      return 'Regularizado: sem cobrança vencida'
    case 'MOVIMENTO':
      return `${e.retrocesso ? 'Voltou' : 'Moveu'} de ${e.colunaDe ? ROTULO_COLUNA[e.colunaDe] : '—'} para ${
        e.colunaPara ? ROTULO_COLUNA[e.colunaPara] : '—'
      }`
    case 'CONTATO':
      return [
        'Contato',
        e.canal && ROTULO_CANAL[e.canal],
        e.tipoContato && ROTULO_TIPO_CONTATO[e.tipoContato],
        e.resultado && ROTULO_RESULTADO[e.resultado],
      ]
        .filter(Boolean)
        .join(' · ')
    case 'ACAO':
      return `Ação: ${e.acao ? ROTULO_ACAO[e.acao] : '—'}`
    case 'RESPONSAVEL':
      return 'Responsável'
    case 'PARCELA_PAGA':
      return 'Parcela do acordo paga'
  }
}

export const chavesInadimplencia = {
  todas: ['inadimplencia'] as const,
  quadro: (f: object) => ['inadimplencia', 'quadro', f] as const,
  caso: (id: number) => ['inadimplencia', 'caso', id] as const,
}

/** Filtro do quadro, como vive na URL (textos vazios: sem filtro). */
export interface FiltroQuadro {
  busca: string
  instituicaoId: string
  usinaId: string
  /** Id do responsável, "sem" (sem responsável) ou vazio. */
  responsavel: string
  diasMinimo: string
  diasMaximo: string
  valorMinimo: string
  valorMaximo: string
  origem: '' | Origem
  recortes: Recorte[]
}

export type Recorte = 'contatarHoje' | 'promessaVencida' | 'atrasadosNaRegua' | 'acordoEmAtraso'

export const ROTULO_RECORTE: Record<Recorte, string> = {
  contatarHoje: 'Contatar hoje',
  promessaVencida: 'Promessa vencida',
  atrasadosNaRegua: 'Atrasado na régua',
  acordoEmAtraso: 'Acordo em atraso',
}

export const FILTRO_VAZIO: FiltroQuadro = {
  busca: '',
  instituicaoId: '',
  usinaId: '',
  responsavel: '',
  diasMinimo: '',
  diasMaximo: '',
  valorMinimo: '',
  valorMaximo: '',
  origem: '',
  recortes: [],
}

const inteiroUrl = (v: string) => (/^\d{1,5}$/.test(v) ? v : '')
const decimalUrl = (v: string) => (/^\d{1,9}([.,]\d{1,2})?$/.test(v) ? v : '')

/** Filtro a partir da URL (o quadro e a aba Indicadores usam os mesmos parâmetros). */
export function filtroDaUrl(q: Record<string, unknown>): FiltroQuadro {
  const t = (v: unknown) => (typeof v === 'string' ? v : '')
  const origem = t(q.origem)
  return {
    busca: t(q.busca).slice(0, 100),
    instituicaoId: inteiroUrl(t(q.investidor)),
    usinaId: inteiroUrl(t(q.usina)),
    responsavel: t(q.responsavel) === 'sem' ? 'sem' : inteiroUrl(t(q.responsavel)),
    diasMinimo: inteiroUrl(t(q.diasMin)),
    diasMaximo: inteiroUrl(t(q.diasMax)),
    valorMinimo: decimalUrl(t(q.valorMin)),
    valorMaximo: decimalUrl(t(q.valorMax)),
    origem: origem in ROTULO_ORIGEM ? (origem as Origem) : '',
    recortes: t(q.recortes)
      .split(',')
      .filter((r): r is Recorte => r in ROTULO_RECORTE),
  }
}

/** Parâmetros da URL a partir do filtro (vazios saem). */
export function consultaDoFiltro(f: FiltroQuadro): Record<string, string> {
  const q: Record<string, string> = {
    busca: f.busca,
    investidor: f.instituicaoId,
    usina: f.usinaId,
    responsavel: f.responsavel,
    diasMin: f.diasMinimo,
    diasMax: f.diasMaximo,
    valorMin: f.valorMinimo,
    valorMax: f.valorMaximo,
    origem: f.origem,
    recortes: f.recortes.join(','),
  }
  return Object.fromEntries(Object.entries(q).filter(([, v]) => v))
}

/** Parâmetros da API (quadro e exportação) a partir do filtro. */
export function parametrosQuadro(f: FiltroQuadro): URLSearchParams {
  const p = new URLSearchParams()
  if (f.busca.trim()) p.set('busca', f.busca.trim())
  if (f.instituicaoId) p.set('instituicaoId', f.instituicaoId)
  if (f.usinaId) p.set('usinaId', f.usinaId)
  if (f.responsavel === 'sem') p.set('semResponsavel', 'true')
  else if (f.responsavel) p.set('responsavelId', f.responsavel)
  if (f.diasMinimo) p.set('diasMinimo', f.diasMinimo)
  if (f.diasMaximo) p.set('diasMaximo', f.diasMaximo)
  const vMin = valorDigitado(f.valorMinimo)
  const vMax = valorDigitado(f.valorMaximo)
  if (vMin !== null) p.set('valorMinimo', String(vMin))
  if (vMax !== null) p.set('valorMaximo', String(vMax))
  if (f.origem) p.set('origem', f.origem)
  for (const r of f.recortes) p.set(r, 'true')
  return p
}

export const obterQuadro = (http: HttpClient, params = new URLSearchParams()) =>
  http.get<Quadro>(`/v1/inadimplencia/quadro${params.size ? `?${params}` : ''}`)

export const urlExportacaoInadimplencia = (f: FiltroQuadro) => {
  const p = parametrosQuadro(f)
  return `/api/v1/inadimplencia/exportacao${p.size ? `?${p}` : ''}`
}

// ------------------------------------------------------------------ e-mail (etapa 5)

export type ConfiguracaoEmail = components['schemas']['ConfiguracaoEmailInadimplencia']
export type PreviaEmail = components['schemas']['PreviaEmailInadimplencia']

/** Envio disponível (SMTP real) e modelos "Aviso de inadimplência" de Documentos. */
export const obterConfiguracaoEmail = (http: HttpClient) =>
  http.get<ConfiguracaoEmail>('/v1/inadimplencia/email')

export const obterPreviaEmail = (http: HttpClient, casoId: number, modeloId: number) =>
  http.get<PreviaEmail>(`/v1/inadimplencia/casos/${casoId}/email?modeloId=${modeloId}`)

export const enviarEmail = (
  http: HttpClient,
  casoId: number,
  e: { modeloId: number; destinatario: string },
) => http.request<DetalheCaso>('POST', `/v1/inadimplencia/casos/${casoId}/email`, { body: e })

// ------------------------------------------------------------------ indicadores (etapa 6)

/**
 * Os registros dos indicadores saem no contrato com todos os campos opcionais; o backend sempre manda as seções, as
 * listas e os números. Os valores que podem faltar de verdade (taxa, vencido no início, meses sem foto) são tratados
 * na tela com `== null`.
 */
type Completo<T> = T extends (infer E)[]
  ? Completo<E>[]
  : T extends object
    ? { [K in keyof T]-?: Completo<Exclude<T[K], undefined>> }
    : T
export type RespostaIndicadores = Completo<
  components['schemas']['IndicadoresInadimplenciaResposta']
>
export type Indicadores = RespostaIndicadores['indicadores']
export type MetaIndicador = Completo<components['schemas']['MetaIndicadorInadimplencia']>

function parametrosIndicadores(de: string, ate: string, f: FiltroQuadro) {
  const p = parametrosQuadro(f)
  p.set('de', de)
  p.set('ate', ate)
  return p
}

export const obterIndicadores = (http: HttpClient, de: string, ate: string, f: FiltroQuadro) =>
  http.get<RespostaIndicadores>(
    `/v1/inadimplencia/indicadores?${parametrosIndicadores(de, ate, f)}`,
  )

export const urlExportacaoIndicadores = (de: string, ate: string, f: FiltroQuadro) =>
  `/api/v1/inadimplencia/indicadores/exportacao?${parametrosIndicadores(de, ate, f)}`

export const percentualTela = (v?: number | null) =>
  v === undefined || v === null
    ? '—'
    : `${v.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%`

export const sincronizarInadimplencia = (http: HttpClient) =>
  http.request<{ abertos: number; atualizados: number; regularizados: number }>(
    'POST',
    '/v1/inadimplencia/sincronizacao',
    { body: {} },
  )

export const obterCaso = (http: HttpClient, id: number) =>
  http.get<DetalheCaso>(`/v1/inadimplencia/casos/${id}`)

export interface AcaoInformada {
  data: string
  protocolo?: string
  custo?: number
  observacao?: string
}

export interface ParcelaInformada {
  vencimento: string
  valor: number
}

export interface Movimento {
  destino: Coluna
  justificativa?: string
  acao?: AcaoInformada
  parcelas?: ParcelaInformada[]
  confirmarPrescricao?: boolean
}

export const moverCaso = (http: HttpClient, c: Cartao, m: Movimento) =>
  http.request<DetalheCaso>('POST', `/v1/inadimplencia/casos/${c.id}/movimento`, {
    body: { versao: c.versao, ...m },
  })

export interface ContatoInformado {
  ocorridoEm?: string
  canal: Canal
  tipo: TipoContato
  resultado: Resultado
  promessaData?: string
  promessaValor?: number
  observacao?: string
}

export const registrarContato = (http: HttpClient, id: number, c: ContatoInformado) =>
  http.request<DetalheCaso>('POST', `/v1/inadimplencia/casos/${id}/contatos`, { body: c })

export const registrarAcao = (http: HttpClient, id: number, tipo: TipoAcao, a: AcaoInformada) =>
  http.request<DetalheCaso>('POST', `/v1/inadimplencia/casos/${id}/acoes`, { body: { tipo, ...a } })

export const registrarPagamentoParcela = (
  http: HttpClient,
  id: number,
  parcelaId: number,
  data: string,
) =>
  http.request<DetalheCaso>(
    'POST',
    `/v1/inadimplencia/casos/${id}/parcelas/${parcelaId}/pagamento`,
    {
      body: { data },
    },
  )

export const atribuirCaso = (http: HttpClient, c: Cartao, responsavelId: number | null) =>
  http.request<DetalheCaso>('POST', `/v1/inadimplencia/casos/${c.id}/responsavel`, {
    body: { versao: c.versao, responsavelId },
  })

/** "1.234,56" ou "1234.56" → número; vazio ou inválido → null. */
export function valorDigitado(texto: string): number | null {
  const t = texto.trim()
  if (!t) return null
  const n = Number(t.includes(',') ? t.replace(/\./g, '').replace(',', '.') : t)
  return Number.isFinite(n) ? n : null
}

export const moeda = (v?: number | null) =>
  v === undefined || v === null
    ? '—'
    : Number(v).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

export const dataTela = (d?: string | null) => (d ? d.split('-').reverse().join('/') : '—')

/** Instante → valor de um input datetime-local, no horário local ("2026-12-11T09:30"). */
export function dataHoraLocal(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}

/**
 * Valida o "Quando" do contato: não pode ser futuro nem anterior à abertura do caso (comparado no minuto,
 * como o campo). Devolve a mensagem de erro ou null.
 */
export function erroQuandoContato(
  valor: string,
  abertoEm: string,
  agora = new Date(),
): string | null {
  if (!valor) return 'Informe quando o contato foi feito.'
  const quando = new Date(valor)
  if (Number.isNaN(quando.getTime())) return 'Informe uma data e hora válidas.'
  if (quando.getTime() > agora.getTime() + 60_000) return 'A data do contato não pode ser futura.'
  const abertura = new Date(abertoEm)
  abertura.setSeconds(0, 0)
  if (quando < abertura) return 'A data do contato não pode ser anterior à abertura do caso.'
  return null
}

export const hojeIso = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
