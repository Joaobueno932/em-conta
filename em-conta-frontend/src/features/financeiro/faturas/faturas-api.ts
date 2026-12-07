import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Financeiro — Faturas lido da API (/faturas e as rotas da UC). A lista junta as faturas vigentes, as
 * importações em aberto e os arquivos de lote sem UC; cada linha tem processamento e conferência
 * separados (decisões provisórias de 06/12/2026). Fatura é a conta da concessionária e não copia valor
 * para a cobrança; dado ausente é "Não identificado", nunca zero; segunda via não sobrescreve. A
 * coluna de cobrança ainda não mostra a cobrança vinculada (a lista de faturas não a traz).
 *
 * As telas usam as formas abaixo (competência MM/AAAA, valores em número); este arquivo converte.
 */
type LinhaApi = components['schemas']['LinhaFatura']
type PaginaApi = components['schemas']['PaginaFaturas']
type DetalheApi = components['schemas']['DetalheFatura']
type FaturaApi = components['schemas']['FaturaConcessionaria']
export type Importacao = components['schemas']['ImportacaoFatura']
export type Lote = components['schemas']['LoteFaturas']
export type ArquivoLote = components['schemas']['ArquivoLoteFatura']
export type UcFatura = components['schemas']['UcDaFatura']
export type DadosFatura = components['schemas']['DadosFatura']

export type Processamento = LinhaApi['processamento']
export type Conferencia = LinhaApi['conferencia']
/** Situação da coluna "Cobrança Em Conta" quando não há cobrança vinculada. */
export type SemCobranca = 'APTA' | 'SEM' | 'A_DEFINIR'

export interface LinhaDado {
  rotulo: string
  valor: string
  alerta?: boolean
}
export interface PassoHistorico {
  titulo: string
  detalhe: string
  estado: 'CONCLUIDO' | 'FALHA' | 'PENDENTE'
}
export interface DetalheFatura {
  vencimento: string
  leitura: string
  energeticos: LinhaDado[]
  cobranca: LinhaDado[]
  avisoCobranca?: string
  origem: LinhaDado[]
  historico: PassoHistorico[]
  aviso?: { texto: string; acao?: string }
  versao?: string
}

/** Linha da tela. `chave` é única entre os três tipos de linha. */
export interface Fatura {
  chave: string
  tipo: LinhaApi['tipo']
  id: number
  codigo: string
  associado: string | null
  associadoId: number | null
  uc: string
  ucId: number | null
  competencia: string
  valor: number | null
  energiaCompensada: number | null
  processamento: Processamento
  conferencia: Conferencia
  cobranca: string | null
  semCobranca: SemCobranca
  usina: string | null
  arquivo: string
  importacaoId: number | null
  loteId: number | null
  versaoDocumento: number | null
}

export interface FiltroFaturas {
  busca: string
  competencia: string
  processamento: Processamento[]
  conferencia: Conferencia[]
  cobranca: ('COM' | 'SEM')[]
  usina: string[]
  /** Id do associado (texto, como na URL). */
  associado: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_FATURAS = [10, 20, 50] as const

/** As 12 últimas competências (MM/AAAA), da mais recente. */
export function competenciasRecentes(hoje = new Date()): string[] {
  return Array.from({ length: 12 }, (_, i) => {
    const d = new Date(hoje.getFullYear(), hoje.getMonth() - i, 1)
    return `${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`
  })
}

/** 2026-09 → 09/2026 e de volta. */
export const competenciaTela = (c?: string | null) =>
  c ? `${c.slice(5, 7)}/${c.slice(0, 4)}` : 'Não identificada'
export const competenciaApi = (c: string) => `${c.slice(3, 7)}-${c.slice(0, 2)}`

export const chavesFaturas = {
  todas: ['faturas'] as const,
  lista: (filtro: FiltroFaturas) => ['faturas', 'lista', filtro] as const,
  detalhe: (id: number) => ['faturas', 'detalhe', id] as const,
  importacao: (id: number) => ['faturas', 'importacao', id] as const,
  lote: (id: number) => ['faturas', 'lote', id] as const,
}

const numero = (v?: number | null) => (v === undefined || v === null ? null : Number(v))

function linha(l: LinhaApi): Fatura {
  const codigo =
    l.identificador ??
    (l.tipo === 'IMPORTACAO' ? `Importação ${l.id}` : `Arquivo ${l.nomeArquivo ?? l.id}`)
  return {
    chave: `${l.tipo}-${l.id}`,
    tipo: l.tipo,
    id: l.id,
    codigo,
    associado: l.associadoNome ?? null,
    associadoId: l.associadoId ?? null,
    uc: l.ucNumero ?? l.ucDocumento ?? 'Não identificada',
    ucId: l.ucId ?? null,
    competencia: competenciaTela(l.competencia),
    valor: numero(l.valorConta),
    energiaCompensada: numero(l.energiaCompensadaKwh),
    processamento: l.processamento,
    conferencia: l.conferencia,
    cobranca: null,
    semCobranca: l.tipo === 'FATURA' && l.conferencia === 'CONFERIDA' ? 'APTA' : 'SEM',
    usina: null,
    arquivo: l.nomeArquivo ?? '',
    importacaoId: l.importacaoId ?? null,
    loteId: l.loteId ?? null,
    versaoDocumento: l.versaoDocumento ?? null,
  }
}

export interface PaginaFaturas {
  itens: Fatura[]
  totalItens: number
  totalPaginas: number
  /** Todas as linhas (contador da subaba "Faturas"). */
  total: number
}

/** Cobranças ainda não existem (M12): "com cobrança" não encontra nada e "sem cobrança" é tudo. */
export async function listarFaturas(http: HttpClient, f: FiltroFaturas): Promise<PaginaFaturas> {
  const params = new URLSearchParams({ pagina: String(f.pagina), tamanho: String(f.tamanho) })
  if (f.busca.trim()) params.set('busca', f.busca.trim())
  if (f.competencia) params.set('competencia', competenciaApi(f.competencia))
  if (f.processamento.length) params.set('processamento', f.processamento.join(','))
  if (f.conferencia.length) params.set('conferencia', f.conferencia.join(','))
  if (f.associado) params.set('associadoId', f.associado)
  const pagina = await http.get<PaginaApi>(`/v1/faturas?${params}`)
  const soComCobranca = f.cobranca.length === 1 && f.cobranca[0] === 'COM'
  return {
    itens: soComCobranca ? [] : pagina.itens.map(linha),
    totalItens: soComCobranca ? 0 : pagina.totalItens,
    totalPaginas: soComCobranca ? 0 : pagina.totalPaginas,
    total: pagina.total,
  }
}

// ------------------------------------------------------------------ detalhe

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const data = (d?: string | null) => (d ? d.split('-').reverse().join('/') : 'Não identificado')
const dataHora = (i: string) => {
  const d = new Date(i)
  const dois = (n: number) => String(n).padStart(2, '0')
  return `${dois(d.getDate())}/${dois(d.getMonth() + 1)}/${d.getFullYear()} ${dois(d.getHours())}:${dois(d.getMinutes())}`
}
const kwh = (v?: number | null) =>
  v === undefined || v === null ? 'Não identificado' : `${Number(v).toLocaleString('pt-BR')} kWh`

const PASSO: Record<components['schemas']['EventoFaturaRegistrada']['tipo'], string> = {
  REGISTRADA: 'Arquivo importado, conferido e registrado',
  INSERIDA_MANUALMENTE: 'Dados inseridos manualmente',
  SEGUNDA_VIA_REGISTRADA: 'Registrada como segunda via',
  SUBSTITUIDA: 'Substituída por uma segunda via',
  CONFERIDA: 'Dados conferidos',
}

export interface FaturaDetalhada {
  fatura: Fatura
  detalhe: DetalheFatura
  versoes: FaturaApi[]
  uc: UcFatura
  /** Versão do registro, para a conferência. */
  versao: number
  vigente: boolean
  /** Endereço do original (só com arquivo). */
  original: string | null
}

function detalhar(d: DetalheApi, f: FaturaApi): FaturaDetalhada {
  const dados = f.dados
  const conferida = f.conferencia === 'CONFERIDA'
  const anterior = d.versoes.find((v) => v.versaoDocumento === f.versaoDocumento - 1)
  const historico: PassoHistorico[] = d.eventos.map((e) => ({
    titulo: PASSO[e.tipo],
    detalhe: `${dataHora(e.ocorridoEm)} · ${e.autor.nome}`,
    estado: 'CONCLUIDO',
  }))
  if (!conferida)
    historico.push({ titulo: 'Conferência', detalhe: 'aguardando revisão', estado: 'PENDENTE' })
  const original =
    f.importacaoId == null
      ? null
      : `/api/v1/associados/${d.uc.associadoId}/ucs/${d.uc.id}/faturas/importacoes/${f.importacaoId}/arquivo`
  return {
    fatura: {
      chave: `FATURA-${f.id}`,
      tipo: 'FATURA',
      id: f.id,
      codigo: f.identificador,
      associado: d.uc.associadoNome,
      associadoId: d.uc.associadoId,
      uc: d.uc.numero,
      ucId: d.uc.id,
      competencia: competenciaTela(dados.competencia),
      valor: numero(dados.valorConta),
      energiaCompensada: numero(dados.energiaCompensadaKwh),
      processamento: f.origemRegistro === 'MANUAL' ? 'MANUAL' : 'ARQUIVO',
      conferencia: conferida ? 'CONFERIDA' : 'PENDENTE',
      cobranca: null,
      semCobranca: conferida && f.vigente ? 'APTA' : 'SEM',
      usina: null,
      arquivo: f.nomeArquivo ?? '',
      importacaoId: f.importacaoId ?? null,
      loteId: null,
      versaoDocumento: f.versaoDocumento,
    },
    detalhe: {
      vencimento: data(dados.vencimento),
      leitura:
        dados.leituraInicio && dados.leituraFim
          ? `${data(dados.leituraInicio)} a ${data(dados.leituraFim)}`
          : 'Não identificado',
      energeticos: [
        { rotulo: 'Consumo', valor: kwh(dados.consumoKwh), alerta: dados.consumoKwh == null },
        {
          rotulo: 'Energia compensada',
          valor:
            anterior && anterior.dados.energiaCompensadaKwh !== dados.energiaCompensadaKwh
              ? `${kwh(dados.energiaCompensadaKwh)} (v${anterior.versaoDocumento}: ${kwh(anterior.dados.energiaCompensadaKwh)})`
              : kwh(dados.energiaCompensadaKwh),
          alerta: dados.energiaCompensadaKwh == null,
        },
      ],
      cobranca: [
        { rotulo: 'Cobrança vinculada', valor: 'Nenhuma' },
        {
          rotulo: 'Situação',
          valor: conferida && f.vigente ? 'Apta a gerar' : 'Aguardando conferência',
        },
      ],
      avisoCobranca:
        'Gere a cobrança em Financeiro › Cobranças › Gerar cobrança (UC e competência).',
      origem: [
        {
          rotulo: 'Origem',
          valor:
            f.origemRegistro === 'MANUAL'
              ? 'Inserção manual'
              : f.versaoDocumento > 1
                ? 'Importação de arquivo PDF (segunda via)'
                : 'Importação de arquivo PDF',
        },
        { rotulo: 'Registrada em', valor: `${dataHora(f.registradaEm)} · ${f.registradaPor.nome}` },
        {
          rotulo: 'Conferida em',
          valor:
            f.conferidaEm && f.conferidaPor
              ? `${dataHora(f.conferidaEm)} · ${f.conferidaPor.nome}`
              : 'Pendente',
        },
        ...(anterior
          ? [{ rotulo: 'Versão anterior', valor: `v${anterior.versaoDocumento} · preservada` }]
          : []),
      ],
      historico,
      aviso: !f.vigente
        ? {
            texto:
              'Esta versão foi substituída por uma segunda via e fica preservada para consulta.',
          }
        : f.versaoDocumento > 1 && !conferida
          ? {
              texto:
                'Segunda via importada para a mesma UC e competência. A versão anterior fica preservada; confira os dados desta.',
            }
          : undefined,
      versao: f.versaoDocumento > 1 ? `v${f.versaoDocumento}` : undefined,
    },
    versoes: d.versoes,
    uc: d.uc,
    versao: f.versao,
    vigente: f.vigente,
    original,
  }
}

/** Detalhe da fatura; com `versao`, mostra aquela via (as anteriores ficam preservadas). */
export async function obterFatura(
  http: HttpClient,
  id: number,
  versao?: number,
): Promise<FaturaDetalhada> {
  const d = await http.get<DetalheApi>(`/v1/faturas/${id}`)
  const escolhida = versao ? d.versoes.find((v) => v.versaoDocumento === versao) : undefined
  return detalhar(d, escolhida ?? d.fatura)
}

export function conferirFatura(http: HttpClient, id: number, versao: number) {
  return http.request<DetalheApi>('POST', `/v1/faturas/${id}/conferencia`, { body: { versao } })
}

export const valorTela = (v: number | null) => (v === null ? 'Não identificado' : moeda(v))

// ------------------------------------------------------------------ inserção manual e UCs

export function buscarUcs(http: HttpClient, busca: string) {
  return http.get<UcFatura[]>(`/v1/faturas/ucs?busca=${encodeURIComponent(busca.trim())}`)
}

export interface DadosManuais {
  ucId: number
  competencia: string
  valor: number
  vencimento: string | null
  consumo: number | null
  energiaCompensada: number | null
}

export async function inserirManual(http: HttpClient, d: DadosManuais) {
  const r = await http.request<DetalheApi>('POST', '/v1/faturas', {
    body: {
      ucId: d.ucId,
      competencia: competenciaApi(d.competencia),
      valorConta: d.valor,
      vencimento: d.vencimento ?? undefined,
      consumoKwh: d.consumo ?? undefined,
      energiaCompensadaKwh: d.energiaCompensada ?? undefined,
    },
  })
  return { id: r.fatura.id, pendente: r.fatura.conferencia === 'PENDENTE' }
}

// ------------------------------------------------------------------ lote

export function importarLote(http: HttpClient, arquivos: File[]) {
  const corpo = new FormData()
  for (const a of arquivos) corpo.append('arquivos', a)
  return http.request<Lote>('POST', '/v1/faturas/lotes', { body: corpo })
}

export function obterLote(http: HttpClient, id: number) {
  return http.get<Lote>(`/v1/faturas/lotes/${id}`)
}

export function ligarUcArquivo(
  http: HttpClient,
  lote: number,
  arquivo: number,
  versao: number,
  ucId?: number,
) {
  return http.request<Lote>('POST', `/v1/faturas/lotes/${lote}/arquivos/${arquivo}/uc`, {
    body: { versao, ucId },
  })
}

// ------------------------------------------------------------------ importação (rotas da UC)

export interface RotaImportacao {
  associadoId: number
  ucId: number
  importacaoId: number
}
const base = (r: RotaImportacao) =>
  `/v1/associados/${r.associadoId}/ucs/${r.ucId}/faturas/importacoes/${r.importacaoId}`

export function obterImportacao(http: HttpClient, r: RotaImportacao) {
  return http.get<Importacao>(base(r))
}

export function confirmarImportacao(
  http: HttpClient,
  r: RotaImportacao,
  versao: number,
  dados: DadosFatura,
) {
  return http.request<Importacao>('POST', `${base(r)}/confirmacao`, { body: { versao, ...dados } })
}

export function acaoImportacao(
  http: HttpClient,
  r: RotaImportacao,
  acao: 'segunda-via' | 'reprocessamento' | 'descarte',
  versao: number,
  motivo?: string,
) {
  return http.request<Importacao>('POST', `${base(r)}/${acao}`, { body: { versao, motivo } })
}

export function identificarUc(
  http: HttpClient,
  r: RotaImportacao,
  versao: number,
  ucImpressa: string,
) {
  return http.request<Importacao>('POST', `${base(r)}/identificacao-uc`, {
    body: { versao, ucImpressa },
  })
}

export const enderecoOriginal = (r: RotaImportacao) => `/api${base(r)}/arquivo`
