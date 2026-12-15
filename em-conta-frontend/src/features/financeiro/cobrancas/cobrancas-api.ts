import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Financeiro — Cobranças lido da API (/cobrancas, M12). A cobrança nasce de uma fatura conferida, é emitida na
 * Solução 360 (Devex) e só é disponibilizada ao associado depois do registro do boleto (e do Pix, quando o boleto
 * é híbrido). Cálculo só no modelo Associação: kWh compensado × tarifa sem tributos da configuração do simulador
 * (pela classificação da UC) × (1 − desconto). A tarifa da fatura fica só como referência. As telas usam as formas abaixo (datas dd/mm/aaaa, competência MM/AAAA); este arquivo converte.
 */
type ResumoApi = components['schemas']['CobrancaResumo']
type DetalheApi = components['schemas']['Cobranca']
type PaginaApi = components['schemas']['PaginaCobrancas']
export type Conferencia = components['schemas']['ConferenciaCobranca']
export type UcComFatura = components['schemas']['UcComFatura']
export type ResultadoLote = components['schemas']['ResultadoLoteCobranca']
export type Devedor = components['schemas']['AssociadoComDebitos']
export type Debito = components['schemas']['DebitoVencido']

export type SituacaoFinanceira = ResumoApi['situacao']

export const ROTULOS_SITUACAO: Record<SituacaoFinanceira, string> = {
  AGUARDANDO: 'Aguardando pagamento',
  VENCIDA: 'Vencida',
  PARCIAL: 'Parcialmente paga',
  PAGA: 'Paga',
  PROCESSANDO: 'Em processamento',
  FALHA: 'Falha na emissão',
  RENEGOCIADA: 'Renegociada',
  CANCELADA: 'Cancelada',
}

export interface Passo {
  titulo: string
  detalhe: string
  estado: 'CONCLUIDO' | 'FALHA' | 'PENDENTE' | 'ANDAMENTO'
}
export interface Pagamento {
  data: string
  meio: string
  valor: number
  referencia: string
}
export interface MeioPagamento {
  tipo: 'Boleto' | 'Pix'
  codigo: string | null
  validade: string
}

export interface Cobranca {
  id: number
  codigo: string
  associado: string
  associadoId: number
  ucs: { nome: string; uc: string; concessionaria?: string }[]
  ucId: number
  observacao?: string
  competencia: string
  /** Data em que foi gerada no Em Conta. */
  gerada: string
  vencimento: string
  vencimentoIso: string
  emissao: string | null
  disponibilizacao: string | null
  valor: number
  recebido: number | null
  situacao: SituacaoFinanceira
  responsavel: string
  faturaOrigem: string | null
  faturaId: number | null
  base: string
  pagamentos: Pagamento[]
  meios: MeioPagamento[]
  historico: Passo[]
  idExterno: string
  aviso?: { tom: 'info' | 'erro'; texto: string; acao?: string }
  /** Só no detalhe. */
  composicao?: {
    energiaKwh: number
    tarifaKwh: number
    tarifaOrigem: 'FATURA' | 'INFORMADA' | 'SIMULADOR'
    classificacaoTarifaria: string | null
    configuracaoSimuladorVersao: number | null
    tarifaFaturaKwh: number | null
    descontoPercentual: number
    juros: number | null
    multa: number | null
    desconto: number | null
    acrescimo: number | null
  }
  bloqueada: boolean
  emissaoIncerta: boolean
  faturaSubstituida: boolean
  versao: number
}

export interface FiltroCobrancas {
  busca: string
  /** aaaa-mm-dd */
  inicio: string
  fim: string
  situacao: SituacaoFinanceira[]
  /** Id do associado (texto, como na URL). */
  associado: string
  /** Id da UC (texto). */
  uc: string
  /** MM/AAAA */
  competencia: string
  /** Id da instituição (investidor), texto; vazio = todas. */
  instituicao?: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_COBRANCAS = [10, 20, 50] as const

export const chavesCobrancas = {
  todas: ['cobrancas'] as const,
  lista: (f: FiltroCobrancas) => ['cobrancas', 'lista', f] as const,
  detalhe: (id: number) => ['cobrancas', 'detalhe', id] as const,
  contexto: (ucId: number, competencia: string, vencimento: string) =>
    ['cobrancas', 'contexto', ucId, competencia, vencimento] as const,
  lote: (competencia: string, semClassificacao = false) =>
    ['cobrancas', 'lote', competencia, semClassificacao] as const,
  devedores: (busca: string) => ['cobrancas', 'devedores', busca] as const,
  debitos: (associadoId: number) => ['cobrancas', 'debitos', associadoId] as const,
}

/** 2026-09 ↔ 09/2026; 2026-10-10 → 10/10/2026. */
export const competenciaTela = (c: string) => `${c.slice(5, 7)}/${c.slice(0, 4)}`
export const competenciaApi = (c: string) => `${c.slice(3, 7)}-${c.slice(0, 2)}`
export const dataTela = (d?: string | null) =>
  d ? d.slice(0, 10).split('-').reverse().join('/') : ''
const dataHora = (i?: string | null) =>
  i
    ? new Date(i).toLocaleString('pt-BR', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    : ''
const numero = (v?: number | null) => (v === undefined || v === null ? null : Number(v))

export const saldo = (c: Cobranca) => (c.recebido === null ? c.valor : c.valor - c.recebido)

const ROTULO_EVENTO: Record<string, string> = {
  GERADA: 'Cobrança gerada no Em Conta',
  PAGADOR_VINCULADO: 'Pagador vinculado na Solução 360',
  TITULO_CRIADO: 'Enviada ao sistema externo (Solução 360)',
  EMISSAO_INCERTA: 'Envio sem resposta (emissão incerta)',
  TITULO_RECUPERADO: 'Título localizado pelo código (sem duplicar)',
  BOLETO_SOLICITADO: 'Boleto e Pix solicitados',
  BOLETO_REGISTRADO: 'Boleto registrado',
  REGISTRO_RECUSADO: 'Registro do boleto recusado',
  FALHA_EMISSAO: 'Falha na emissão',
  S360_INDISPONIVEL: 'Sistema externo indisponível',
  NOVA_TENTATIVA: 'Nova tentativa de emissão',
  VENCIDA: 'Vencimento sem pagamento',
  PAGAMENTO_PARCIAL: 'Pagamento parcial confirmado',
  PAGA: 'Pagamento confirmado',
  RENEGOCIADA: 'Baixada por acordo (renegociada)',
  CANCELADA: 'Cobrança cancelada',
  CANCELADA_NA_S360: 'Cancelada na Solução 360',
  BAIXA_POR_PRESCRICAO: 'Baixa por prescrição',
  BLOQUEADA_NA_S360: 'Título bloqueado na Solução 360',
  DESBLOQUEADA_NA_S360: 'Título desbloqueado na Solução 360',
  VENCIMENTO_ALTERADO: 'Vencimento alterado',
  DISPONIBILIZADA: 'Fatura disponibilizada ao associado',
  FATURA_SUBSTITUIDA: 'Segunda via da fatura de origem',
  RECUSA_POR_PAGAMENTO: 'Operação recusada: boleto com pagamento',
}
const EVENTOS_FALHA = new Set([
  'EMISSAO_INCERTA',
  'REGISTRO_RECUSADO',
  'FALHA_EMISSAO',
  'S360_INDISPONIVEL',
  'VENCIDA',
  'BLOQUEADA_NA_S360',
  'RECUSA_POR_PAGAMENTO',
])

function deResumo(r: ResumoApi): Cobranca {
  return {
    id: r.id,
    codigo: r.codigo,
    associado: r.associadoNome,
    associadoId: r.associadoId,
    ucs: [{ nome: r.ucNumero, uc: r.ucNumero, concessionaria: 'Energisa MS' }],
    ucId: r.ucId,
    observacao: r.observacao ?? undefined,
    competencia: competenciaTela(r.competencia),
    gerada: dataTela(r.criadaEm),
    vencimento: dataTela(r.vencimento),
    vencimentoIso: r.vencimento,
    emissao: dataTela(r.criadaEm),
    disponibilizacao: null,
    valor: Number(r.valor),
    recebido: numero(r.recebido),
    situacao: r.situacao,
    responsavel: r.criadaPor,
    faturaOrigem: null,
    faturaId: null,
    base: '',
    pagamentos: [],
    meios: [],
    historico: [],
    idExterno: '',
    bloqueada: r.bloqueadaS360,
    emissaoIncerta: r.emissaoIncerta,
    faturaSubstituida: r.faturaSubstituida,
    versao: 0,
  }
}

function aviso(d: DetalheApi): Cobranca['aviso'] {
  const r = d.resumo
  if (r.situacao === 'FALHA') {
    return {
      tom: 'erro',
      texto: `${d.falhaMotivo ?? 'A Solução 360 recusou a emissão.'} Tentar novamente reutiliza ${r.codigo} — não cria outra cobrança.`,
    }
  }
  if (r.emissaoIncerta) {
    return {
      tom: 'erro',
      texto: `O envio ficou sem resposta. Antes de tentar de novo, o título é procurado pelo código ${r.codigo}; nenhuma cobrança duplicada é criada.`,
    }
  }
  if (r.situacao === 'PROCESSANDO') {
    return {
      tom: 'info',
      texto:
        'Aguardando a Solução 360 registrar o boleto e o Pix. A fatura não será disponibilizada ao associado enquanto esses dados estiverem ausentes.',
    }
  }
  if (r.bloqueadaS360) {
    return {
      tom: 'erro',
      texto:
        'Título bloqueado na Solução 360. A situação foi mantida e uma pendência de revisão foi aberta.',
    }
  }
  if (r.faturaSubstituida && r.situacao !== 'PAGA') {
    return {
      tom: 'info',
      texto:
        'A fatura de origem recebeu segunda via. Se o valor mudou, cancele esta cobrança e gere outra.',
    }
  }
  return undefined
}

/** Texto da origem da tarifa: cobranças novas usam a configuração do simulador; as antigas, fatura ou informada. */
export function origemTarifa(
  origem: string,
  classificacao?: string | null,
  versao?: number | null,
): string {
  if (origem === 'SIMULADOR')
    return [
      'tarifa sem tributos',
      classificacao ? ` ${classificacao}` : '',
      `, configuração do simulador v${versao ?? '?'}`,
    ].join('')
  return origem === 'FATURA' ? 'tarifa da fatura' : 'tarifa informada'
}

export function deDetalhe(d: DetalheApi): Cobranca {
  const base = deResumo(d.resumo)
  const registrada = !!d.linhaDigitavel
  const validade = registrada ? `Válido até ${base.vencimento}` : ''
  const historico: Passo[] = d.eventos.map((e) => ({
    titulo: ROTULO_EVENTO[e.tipo] ?? e.tipo,
    detalhe: [dataHora(e.ocorridoEm), e.autor ?? 'sistema', e.detalhe].filter(Boolean).join(' · '),
    estado: EVENTOS_FALHA.has(e.tipo) ? 'FALHA' : 'CONCLUIDO',
  }))
  if (d.resumo.situacao === 'PROCESSANDO') {
    historico.push({
      titulo: 'Aguardando boleto e Pix',
      detalhe: 'pode levar alguns minutos — você pode sair desta tela',
      estado: 'ANDAMENTO',
    })
  }
  if (!d.disponibilizadaEm && d.resumo.situacao !== 'CANCELADA') {
    historico.push({
      titulo: 'Disponibilização ao associado',
      detalhe: registrada ? 'aguardando sua confirmação' : 'liberada após o retorno dos meios',
      estado: 'PENDENTE',
    })
  }
  const p = d.pagamento
  const pagamentos: Pagamento[] =
    p.valorPago != null && Number(p.valorPago) > 0
      ? [
          {
            data: dataTela(p.dataBaixa),
            meio: 'Boleto/Pix',
            valor: Number(p.valorPago),
            referencia: `${d.nossoNumero ?? d.boletoIdExterno ?? ''} · Solução 360`,
          },
        ]
      : []
  const meios: MeioPagamento[] = [{ tipo: 'Boleto', codigo: d.linhaDigitavel ?? null, validade }]
  if (d.pixCopiaCola || !registrada) {
    meios.push({ tipo: 'Pix', codigo: d.pixCopiaCola ?? null, validade })
  }
  const tarifa = Number(d.tarifaKwh).toLocaleString('pt-BR', { maximumFractionDigits: 6 })
  return {
    ...base,
    disponibilizacao: d.disponibilizadaEm ? dataTela(d.disponibilizadaEm) : null,
    faturaOrigem: d.faturaIdentificador ?? null,
    faturaId: d.faturaId,
    base: `Base: ${Number(d.energiaKwh).toLocaleString('pt-BR')} kWh × R$ ${tarifa} (${origemTarifa(
      d.tarifaOrigem,
      d.classificacaoTarifaria,
      d.configuracaoSimuladorVersao,
    )}) × (1 − ${d.descontoPercentual}%)`,
    pagamentos,
    meios,
    historico,
    idExterno: d.tituloIdExterno ? `Título ${d.tituloIdExterno}` : '',
    aviso: aviso(d),
    composicao: {
      energiaKwh: Number(d.energiaKwh),
      tarifaKwh: Number(d.tarifaKwh),
      tarifaOrigem: d.tarifaOrigem,
      classificacaoTarifaria: d.classificacaoTarifaria ?? null,
      configuracaoSimuladorVersao: d.configuracaoSimuladorVersao ?? null,
      tarifaFaturaKwh: numero(d.tarifaFaturaKwh),
      descontoPercentual: d.descontoPercentual,
      juros: numero(p.juros),
      multa: numero(p.multa),
      desconto: numero(p.desconto),
      acrescimo: numero(p.acrescimo),
    },
    versao: d.versao,
  }
}

export interface ResumoCobrancas {
  emitido: number
  recebido: number
  aberto: number
  vencido: number
}
export interface PaginaCobrancas {
  itens: Cobranca[]
  totalItens: number
  totalPaginas: number
  resumo: ResumoCobrancas
}

function parametros(f: Omit<FiltroCobrancas, 'pagina' | 'tamanho'>) {
  const params = new URLSearchParams()
  if (f.busca.trim()) params.set('busca', f.busca.trim())
  if (f.inicio) params.set('inicio', f.inicio)
  if (f.fim) params.set('fim', f.fim)
  f.situacao.forEach((s) => params.append('situacao', s))
  if (f.associado) params.set('associadoId', f.associado)
  if (f.uc) params.set('ucId', f.uc)
  if (f.competencia) params.set('competencia', competenciaApi(f.competencia))
  if (f.instituicao) params.set('instituicaoId', f.instituicao)
  return params
}

export async function listarCobrancas(
  http: HttpClient,
  f: FiltroCobrancas,
): Promise<PaginaCobrancas> {
  const params = parametros(f)
  params.set('pagina', String(f.pagina))
  params.set('tamanho', String(f.tamanho))
  const p = await http.get<PaginaApi>(`/v1/cobrancas?${params}`)
  return {
    itens: p.itens.map(deResumo),
    totalItens: p.total,
    totalPaginas: Math.ceil(p.total / f.tamanho),
    resumo: {
      emitido: Number(p.resumo.emitido),
      recebido: Number(p.resumo.recebido),
      aberto: Number(p.resumo.aberto),
      vencido: Number(p.resumo.vencido),
    },
  }
}

/** Endereço do CSV do filtro (OV-F05/F06), baixado pelo navegador com a sessão. */
export const urlExportacao = (f: Omit<FiltroCobrancas, 'pagina' | 'tamanho'>) =>
  `/api/v1/cobrancas/exportacao?${parametros(f)}`
export const urlPdf = (id: number) => `/api/v1/cobrancas/${id}/pdf`

export async function obterCobranca(http: HttpClient, id: number): Promise<Cobranca> {
  return deDetalhe(await http.get<DetalheApi>(`/v1/cobrancas/${id}`))
}

export function contextoCobranca(
  http: HttpClient,
  ucId: number,
  competencia: string,
  vencimento?: string,
): Promise<Conferencia> {
  const params = new URLSearchParams({
    ucId: String(ucId),
    competencia: competenciaApi(competencia),
  })
  if (vencimento) params.set('vencimento', vencimento)
  return http.get<Conferencia>(`/v1/cobrancas/contexto?${params}`)
}

export interface NovaCobranca {
  ucId: number
  /** MM/AAAA */
  competencia: string
  /** aaaa-mm-dd */
  vencimento?: string
}

export async function emitirCobranca(http: HttpClient, n: NovaCobranca): Promise<Cobranca> {
  const d = await http.request<DetalheApi>('POST', '/v1/cobrancas', {
    body: {
      ucId: n.ucId,
      competencia: competenciaApi(n.competencia),
      vencimento: n.vencimento || undefined,
    },
  })
  return deDetalhe(d)
}

export async function novaTentativa(http: HttpClient, id: number): Promise<Cobranca> {
  return deDetalhe(await http.request<DetalheApi>('POST', `/v1/cobrancas/${id}/nova-tentativa`))
}

export async function cancelarCobranca(http: HttpClient, c: Cobranca, motivo: string) {
  return deDetalhe(
    await http.request<DetalheApi>('POST', `/v1/cobrancas/${c.id}/cancelamento`, {
      body: { versao: c.versao, motivo },
    }),
  )
}

export async function alterarVencimento(http: HttpClient, c: Cobranca, vencimento: string) {
  return deDetalhe(
    await http.request<DetalheApi>('POST', `/v1/cobrancas/${c.id}/vencimento`, {
      body: { versao: c.versao, vencimento },
    }),
  )
}

/** Canais: 'EMAIL' e/ou 'WHATSAPP'. */
export async function disponibilizar(http: HttpClient, id: number, canais: string[]) {
  return deDetalhe(
    await http.request<DetalheApi>('POST', `/v1/cobrancas/${id}/disponibilizacao`, {
      body: { canais },
    }),
  )
}

// ------------------------------------------------------------------ lote

export const ucsDoLote = (http: HttpClient, competencia: string, semClassificacao = false) =>
  http.get<UcComFatura[]>(
    `/v1/cobrancas/lotes/ucs?competencia=${competenciaApi(competencia)}${
      semClassificacao ? '&semClassificacao=true' : ''
    }`,
  )

/** Relatório das cobranças já emitidas com tarifa diferente da do simulador (CSV). */
export const urlDiferencaTarifa = '/api/v1/cobrancas/diferencas-tarifa/exportacao'

export const conferirLote = (http: HttpClient, competencia: string, ucIds: number[]) =>
  http.request<Conferencia[]>('POST', '/v1/cobrancas/lotes/conferencia', {
    body: { competencia: competenciaApi(competencia), ucIds },
  })

export const gerarLote = (http: HttpClient, competencia: string, ucIds: number[]) =>
  http.request<ResultadoLote[]>('POST', '/v1/cobrancas/lotes', {
    body: { competencia: competenciaApi(competencia), itens: ucIds.map((ucId) => ({ ucId })) },
  })

// ------------------------------------------------------------------ renegociação

export const devedores = (http: HttpClient, busca: string) =>
  http.get<Devedor[]>(
    `/v1/renegociacoes/associados${busca.trim() ? `?busca=${encodeURIComponent(busca.trim())}` : ''}`,
  )

export const debitosVencidos = (http: HttpClient, associadoId: number) =>
  http.get<Debito[]>(`/v1/renegociacoes/associados/${associadoId}/debitos`)
