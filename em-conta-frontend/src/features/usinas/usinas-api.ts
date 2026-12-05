import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

export type Usina = components['schemas']['Usina']
export type UsinaResumo = components['schemas']['UsinaResumo']
export type PaginaUsinas = components['schemas']['PaginaUsinas']
export type Fazenda = components['schemas']['Fazenda']
export type FazendaResumo = components['schemas']['FazendaResumo']
export type PaginaFazendas = components['schemas']['PaginaFazendas']
export type VinculoUsina = components['schemas']['VinculoUsina']
export type PaginaVinculos = components['schemas']['PaginaVinculosUsina']
export type UcCandidata = components['schemas']['UcCandidata']
export type RegistroHistoricoUsinas = components['schemas']['RegistroHistoricoUsinas']
export type PaginaHistoricoUsinas = components['schemas']['PaginaHistoricoUsinas']
export type DadosUsina = Omit<components['schemas']['UsinaRequest'], 'confirmarNomeRepetido'>
export type DadosFazenda = Omit<components['schemas']['FazendaRequest'], 'confirmarNomeRepetido'>
export type OrdenacaoUsinas = 'NOME' | 'CADASTRO_RECENTE' | 'UCS_VINCULADAS'
export type SituacaoVinculo = 'VIGENTES' | 'ENCERRADOS' | 'TODOS'
export type Instituicao = components['schemas']['Instituicao']
export type InstituicaoResumo = components['schemas']['InstituicaoResumo']
export type InstituicaoReferencia = components['schemas']['InstituicaoReferencia']
export type PaginaInstituicoes = components['schemas']['PaginaInstituicoes']
export type OpcaoInstituicao = components['schemas']['OpcaoInstituicao']
export type SituacaoInstituicoes = 'ATIVAS' | 'INATIVAS' | 'TODAS'
export type LocalidadeUsina = components['schemas']['LocalidadeUsina']
export type EnergiaMesUsina = components['schemas']['EnergiaMesUsina']
export type UcsVinculadasFiltro = '' | 'COM' | 'SEM'
export interface MembroEquipe {
  id: number
  nome: string
}

/**
 * Chaves do TanStack Query. Vínculos mudam a usina (contagens), a lista de usinas, os vínculos e o
 * histórico da usina e a ficha do associado (UCs com usina); só esses caches são invalidados.
 */
export const chavesUsinas = {
  listas: ['usinas', 'lista'] as const,
  lista: (filtro: FiltroUsinas) => ['usinas', 'lista', filtro] as const,
  usina: (id: number) => ['usinas', 'usina', id] as const,
  vinculos: (id: number) => ['usinas', 'vinculos', id] as const,
  historico: (id: number) => ['usinas', 'historico', id] as const,
  fazendas: ['usinas', 'fazendas'] as const,
  instituicoes: ['usinas', 'instituicoes'] as const,
  instituicao: (id: number) => ['usinas', 'instituicoes', id] as const,
  localidades: ['usinas', 'localidades'] as const,
  fazenda: (id: number) => ['usinas', 'fazendas', id] as const,
  candidatas: (busca: string) => ['usinas', 'candidatas', busca] as const,
  doAssociado: (associadoId: number) => ['associados', 'vinculos-usina', associadoId] as const,
}

export interface FiltroUsinas {
  busca: string
  uf: string
  cidade?: string
  responsavelId?: number | null
  instituicaoId?: number | null
  ucsVinculadas?: UcsVinculadasFiltro
  ordenacao: OrdenacaoUsinas
  pagina: number
  tamanho: number
}

export const UFS = [
  'AC',
  'AL',
  'AP',
  'AM',
  'BA',
  'CE',
  'DF',
  'ES',
  'GO',
  'MA',
  'MT',
  'MS',
  'MG',
  'PA',
  'PB',
  'PR',
  'PE',
  'PI',
  'RJ',
  'RN',
  'RS',
  'RO',
  'RR',
  'SC',
  'SP',
  'SE',
  'TO',
] as const

export const ROTULO_ACAO_USINAS: Record<RegistroHistoricoUsinas['acao'], string> = {
  FAZENDA_CADASTRADA: 'Fazenda cadastrada',
  FAZENDA_ALTERADA: 'Fazenda atualizada',
  USINA_CADASTRADA: 'Usina cadastrada',
  USINA_ALTERADA: 'Informações da usina atualizadas',
  VINCULO_CRIADO: 'UC vinculada',
  VINCULO_ENCERRADO: 'Vínculo encerrado',
  INSTITUICAO_CADASTRADA: 'Instituição cadastrada',
  INSTITUICAO_ALTERADA: 'Instituição atualizada',
  INSTITUICAO_INATIVADA: 'Instituição inativada',
  INSTITUICAO_REATIVADA: 'Instituição reativada',
}

export const ROTULO_CAMPO_USINAS: Record<string, string> = {
  nome: 'Nome',
  fazenda: 'Fazenda',
  cep: 'CEP',
  endereco: 'Endereço',
  cidade: 'Cidade',
  uf: 'UF',
  observacoes: 'Observações',
  inicio: 'Início',
  fim: 'Fim',
  instituicao: 'Instituição',
  responsavel: 'Responsável',
  coordenadas: 'Coordenadas',
  potenciaKwp: 'Potência (kWp)',
  marcaInversores: 'Marca dos inversores',
  quantidadeInversores: 'Quantidade de inversores',
  recebeNovosClientes: 'Recebe novos clientes',
  tags: 'Tags',
  estimativaMensal: 'Estimativa mensal',
  situacao: 'Situação',
}

export const AVISO_VINCULO_CADASTRAL =
  'Vínculo cadastral (RN-CLI-05/06): não comprova rateio efetivado, disponibilidade de energia, ativação nem aptidão de faturamento.'

export function listarUsinas(http: HttpClient, filtro: FiltroUsinas) {
  const params = new URLSearchParams({
    pagina: String(filtro.pagina),
    tamanho: String(filtro.tamanho),
    ordenacao: filtro.ordenacao,
  })
  if (filtro.busca.trim()) params.set('busca', filtro.busca.trim())
  if (filtro.uf) params.set('uf', filtro.uf)
  if (filtro.cidade) params.set('cidade', filtro.cidade)
  if (filtro.responsavelId) params.set('responsavelId', String(filtro.responsavelId))
  if (filtro.instituicaoId) params.set('instituicaoId', String(filtro.instituicaoId))
  if (filtro.ucsVinculadas) params.set('ucsVinculadas', filtro.ucsVinculadas)
  return http.get<PaginaUsinas>(`/v1/usinas?${params}`)
}

export function obterUsina(http: HttpClient, id: number) {
  return http.get<Usina>(`/v1/usinas/${id}`)
}

export function cadastrarUsina(
  http: HttpClient,
  dados: DadosUsina,
  confirmarNomeRepetido: boolean,
) {
  return http.request<Usina>('POST', '/v1/usinas', { body: { ...dados, confirmarNomeRepetido } })
}

export function editarUsina(
  http: HttpClient,
  id: number,
  dados: DadosUsina & { versao: number },
  confirmarNomeRepetido: boolean,
) {
  return http.request<Usina>('PUT', `/v1/usinas/${id}`, {
    body: { ...dados, confirmarNomeRepetido },
  })
}

/** Filtro de instituição da lista de fazendas: um id, "SEM" (fazendas sem instituição) ou nenhum. */
export type FiltroInstituicaoFazendas = number | 'SEM' | null

export function listarFazendas(
  http: HttpClient,
  busca = '',
  pagina = 0,
  tamanho = 100,
  instituicao: FiltroInstituicaoFazendas = null,
) {
  const params = new URLSearchParams({ pagina: String(pagina), tamanho: String(tamanho) })
  if (busca.trim()) params.set('busca', busca.trim())
  if (instituicao === 'SEM') params.set('semInstituicao', 'true')
  else if (instituicao) params.set('instituicaoId', String(instituicao))
  return http.get<PaginaFazendas>(`/v1/fazendas?${params}`)
}

export function obterFazenda(http: HttpClient, id: number) {
  return http.get<Fazenda>(`/v1/fazendas/${id}`)
}

export function cadastrarFazenda(
  http: HttpClient,
  dados: DadosFazenda,
  confirmarNomeRepetido: boolean,
) {
  return http.request<Fazenda>('POST', '/v1/fazendas', {
    body: { ...dados, confirmarNomeRepetido },
  })
}

export function editarFazenda(
  http: HttpClient,
  id: number,
  dados: DadosFazenda & { versao: number },
  confirmarNomeRepetido: boolean,
) {
  return http.request<Fazenda>('PUT', `/v1/fazendas/${id}`, {
    body: { ...dados, confirmarNomeRepetido },
  })
}

export function listarVinculos(
  http: HttpClient,
  usinaId: number,
  situacao: SituacaoVinculo,
  pagina: number,
  tamanho = 20,
  filtro: { busca?: string; concessionaria?: string; inicioDesde?: string } = {},
) {
  const params = new URLSearchParams({ situacao, pagina: String(pagina), tamanho: String(tamanho) })
  if (filtro.busca?.trim()) params.set('busca', filtro.busca.trim())
  if (filtro.concessionaria) params.set('concessionaria', filtro.concessionaria)
  if (filtro.inicioDesde) params.set('inicioDesde', filtro.inicioDesde)
  return http.get<PaginaVinculos>(`/v1/usinas/${usinaId}/vinculos?${params}`)
}

export function buscarUcsCandidatas(http: HttpClient, busca: string) {
  return http.get<UcCandidata[]>(
    `/v1/vinculos-usina/ucs-candidatas?${new URLSearchParams({ busca: busca.trim() })}`,
  )
}

export function vincularUc(http: HttpClient, usinaId: number, ucId: number, inicio: string) {
  return http.request<VinculoUsina>('POST', `/v1/usinas/${usinaId}/vinculos`, {
    body: { ucId, inicio },
  })
}

export function encerrarVinculo(
  http: HttpClient,
  usinaId: number,
  vinculoId: number,
  dados: { versao: number; fim: string; motivo: string },
) {
  return http.request<VinculoUsina>(
    'POST',
    `/v1/usinas/${usinaId}/vinculos/${vinculoId}/encerramento`,
    { body: dados },
  )
}

export function historicoUsina(http: HttpClient, usinaId: number, pagina: number, tamanho = 20) {
  return http.get<PaginaHistoricoUsinas>(
    `/v1/usinas/${usinaId}/historico?pagina=${pagina}&tamanho=${tamanho}`,
  )
}

export function listarLocalidades(http: HttpClient) {
  return http.get<LocalidadeUsina[]>('/v1/usinas/localidades')
}

/** Equipe interna (GET /v1/equipe), usada para escolher e filtrar o responsável pela usina. */
export function listarEquipe(http: HttpClient) {
  return http.get<MembroEquipe[]>('/v1/equipe')
}

export function listarInstituicoes(
  http: HttpClient,
  filtro: {
    busca?: string
    situacao?: SituacaoInstituicoes
    pagina?: number
    tamanho?: number
  } = {},
) {
  const params = new URLSearchParams({
    situacao: filtro.situacao ?? 'ATIVAS',
    pagina: String(filtro.pagina ?? 0),
    tamanho: String(filtro.tamanho ?? 100),
  })
  if (filtro.busca?.trim()) params.set('busca', filtro.busca.trim())
  return http.get<PaginaInstituicoes>(`/v1/instituicoes?${params}`)
}

/**
 * Instituições para o seletor (só ativas) ou para os filtros (`incluirInativas`, que ainda podem ter fazendas e
 * usinas). Liberado a quem consulta, cadastra ou edita usinas, sem precisar de instituicoes:consultar.
 */
export function opcoesInstituicoes(http: HttpClient, incluirInativas = false) {
  return http.get<OpcaoInstituicao[]>(
    `/v1/instituicoes/opcoes${incluirInativas ? '?incluirInativas=true' : ''}`,
  )
}

/** Tags digitadas separadas por vírgula, sem vazias. */
export function separarTags(texto: string): string[] {
  return texto
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean)
}

export function obterInstituicao(http: HttpClient, id: number) {
  return http.get<Instituicao>(`/v1/instituicoes/${id}`)
}

export function cadastrarInstituicao(http: HttpClient, nome: string) {
  return http.request<Instituicao>('POST', '/v1/instituicoes', { body: { nome } })
}

export function renomearInstituicao(http: HttpClient, id: number, nome: string, versao: number) {
  return http.request<Instituicao>('PUT', `/v1/instituicoes/${id}`, { body: { nome, versao } })
}

export function alterarSituacaoInstituicao(
  http: HttpClient,
  id: number,
  ativa: boolean,
  versao: number,
) {
  const acao = ativa ? 'reativacao' : 'inativacao'
  return http.request<Instituicao>('POST', `/v1/instituicoes/${id}/${acao}`, { body: { versao } })
}

/** Nome da instituição com "(inativa)" quando for o caso; sem instituição, "Sem instituição". */
export function nomeInstituicao(i: InstituicaoReferencia | null | undefined): string {
  if (!i) return 'Sem instituição'
  return i.ativa ? i.nome : `${i.nome} (inativa)`
}

/** "1.200 kWp"; ausente vira "—". */
export function potenciaFormatada(kwp: number | null | undefined): string {
  return kwp == null ? '—' : `${kwp.toLocaleString('pt-BR')} kWp`
}

/** Mensagens das regras de instituição (409/422) exibidas na tela. */
export const MENSAGEM_ERRO_INSTITUICAO: Record<string, string> = {
  TROCA_DE_INSTITUICAO_BLOQUEADA:
    'A instituição não pode ser trocada: há usina com UC vinculada (vigente ou encerrada).',
  INSTITUICAO_OBRIGATORIA:
    'Usina sem fazenda precisa de instituição. Escolha a instituição ou uma fazenda.',
  INSTITUICAO_DEFINIDA_PELA_FAZENDA:
    'A instituição desta usina vem da fazenda; altere-a no cadastro da fazenda.',
  INSTITUICAO_EM_USO:
    'A instituição não pode ser inativada: ainda há fazenda ou usina ligada a ela.',
}

export function vinculosDoAssociado(http: HttpClient, associadoId: number) {
  return http.get<VinculoUsina[]>(`/v1/associados/${associadoId}/vinculos-usina`)
}

/** Data de hoje no fuso do navegador, em `AAAA-MM-DD` (o servidor recusa datas futuras). */
export function hojeIso(): string {
  const agora = new Date()
  const mes = String(agora.getMonth() + 1).padStart(2, '0')
  const dia = String(agora.getDate()).padStart(2, '0')
  return `${agora.getFullYear()}-${mes}-${dia}`
}

/** `AAAA-MM-DD` → `DD/MM/AAAA`, sem conversão de fuso (data de negócio). */
export function formatarDataNegocio(data: string | undefined | null): string {
  if (!data) return '—'
  const [ano, mes, dia] = data.split('-')
  return `${dia}/${mes}/${ano}`
}

export function localizacao(cidade?: string | null, uf?: string | null): string {
  return [cidade, uf].filter(Boolean).join('/') || '—'
}
