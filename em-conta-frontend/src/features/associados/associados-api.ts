import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

export type Associado = components['schemas']['Associado']
export type AssociadoResumo = components['schemas']['AssociadoResumo']
export type PaginaAssociados = components['schemas']['PaginaAssociados']
export type Contato = components['schemas']['Contato']
export type UnidadeConsumidora = components['schemas']['UnidadeConsumidora']
export type PaginaHistorico = components['schemas']['PaginaHistorico']
export type RegistroHistorico = components['schemas']['RegistroHistorico']
export type NovoAssociado = components['schemas']['NovoAssociadoRequest']
export type EdicaoAssociado = components['schemas']['EdicaoAssociadoRequest']
export type DadosContato = components['schemas']['ContatoRequest']
export type TipoPessoa = Associado['tipo']
export type Concessionaria = UnidadeConsumidora['concessionaria']
export type CategoriaHistorico = RegistroHistorico['categoria']
export type Ordenacao = 'NOME' | 'CADASTRO_RECENTE'
export type DadosComerciais = components['schemas']['DadosComerciaisAssociado']
export type SituacaoAssociado = DadosComerciais['situacao']
export type MarcaNegativacao = DadosComerciais['negativacao'][number]
export type AlteracaoDadosComerciais = components['schemas']['DadosComerciaisRequest']

/**
 * Chaves do TanStack Query. Cada mutação invalida só o que muda: a ficha do associado, suas UCs,
 * seu histórico e as listagens (que mostram nome e quantidade de UCs).
 */
export const chaves = {
  todos: ['associados'] as const,
  listas: ['associados', 'lista'] as const,
  lista: (filtro: FiltroAssociados) => ['associados', 'lista', filtro] as const,
  ficha: (id: number) => ['associados', 'ficha', id] as const,
  ucs: (id: number) => ['associados', 'ucs', id] as const,
  uc: (id: number, ucId: number) => ['associados', 'ucs', id, ucId] as const,
  historico: (id: number) => ['associados', 'historico', id] as const,
}

export interface FiltroAssociados {
  busca: string
  tipo: TipoPessoa | ''
  /** Id do usuário responsável; ausente ou 0 = todos. */
  responsavelId?: number
  situacao?: SituacaoAssociado | ''
  /** Id da instituição (investidor); ausente ou 0 = todos. */
  instituicaoId?: number
  /** Id da tag; ausente ou 0 = todas. */
  tagId?: number
  /** Só negativados (SCPC, protesto ou cobrança judicial). */
  negativado?: boolean
  /** Só importados do GDASH. */
  gdash?: boolean
  ordenacao: Ordenacao
  pagina: number
  tamanho: number
}

export const TAMANHOS_PAGINA = [18, 50, 100] as const

export const ROTULO_TIPO: Record<TipoPessoa, string> = {
  PF: 'Pessoa física',
  PJ: 'Pessoa jurídica',
}

/** Ciclo do associado (decisão de 10/12/2026): assinou = aguardando ativação; ativo na primeira cobrança. */
export const ROTULO_SITUACAO_ASSOCIADO: Record<SituacaoAssociado, string> = {
  CADASTRADO: 'Aguardando ativação',
  ATIVO: 'Ativo',
  INATIVO: 'Inativo',
  BENEMERITO: 'Benemérito',
}

export const ROTULO_NEGATIVACAO: Record<MarcaNegativacao, string> = {
  SCPC: 'SCPC',
  PROTESTO: 'Protesto',
  COBRANCA_JUDICIAL: 'Cobrança judicial',
}

/** "17,5%"; ausente = parâmetro geral da cobrança. */
export const descontoTexto = (d?: number | null) =>
  d === undefined || d === null
    ? 'Padrão da cobrança'
    : `${Number(d).toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%`

export const CONCESSIONARIAS: { valor: Concessionaria; rotulo: string }[] = [
  { valor: 'ENERGISA_MS', rotulo: 'Energisa MS' },
]

export type ClassificacaoTarifaria = NonNullable<UnidadeConsumidora['classificacaoTarifaria']>
/** Mesmos rótulos do backend (ClassificacaoTarifaria). */
export const CLASSIFICACOES_TARIFARIAS: { valor: ClassificacaoTarifaria; rotulo: string }[] = [
  { valor: 'B1', rotulo: 'B1 — Residencial' },
  { valor: 'B2', rotulo: 'B2 — Rural' },
  { valor: 'B3', rotulo: 'B3 — Demais classes' },
  { valor: 'B4', rotulo: 'B4 — Iluminação pública' },
  { valor: 'MT', rotulo: 'MT — Média tensão' },
]

export const ROTULO_ACAO: Record<RegistroHistorico['acao'], string> = {
  ASSOCIADO_CADASTRADO: 'Cadastro criado',
  ASSOCIADO_ALTERADO: 'Dados cadastrais atualizados',
  CONTATO_ADICIONADO: 'Contato adicionado',
  CONTATO_ALTERADO: 'Contato atualizado',
  CONTATO_REMOVIDO: 'Contato removido',
  UC_CADASTRADA: 'Unidade consumidora cadastrada',
  UC_ALTERADA: 'Unidade consumidora atualizada',
  DOCUMENTO_ENVIADO: 'Documento enviado',
  DOCUMENTO_REMOVIDO: 'Documento removido',
  DOCUMENTO_VISIBILIDADE_CLIENTE: 'Visibilidade do documento no app alterada',
  SITUACAO_ALTERADA: 'Situação alterada',
  DADOS_COMERCIAIS_ALTERADOS: 'Dados comerciais atualizados',
  IMPORTADO_GDASH: 'Importado do GDASH',
}

export const ROTULO_CATEGORIA: Record<CategoriaHistorico, string> = {
  CADASTRO: 'Cadastro',
  CONTATOS: 'Contatos',
  UNIDADES_CONSUMIDORAS: 'Unidades consumidoras',
  DOCUMENTOS: 'Documentos',
}

export const ROTULO_CAMPO: Record<string, string> = {
  tipo: 'Tipo',
  documento: 'Documento',
  nome: 'Nome',
  nomeFantasia: 'Nome fantasia',
  email: 'E-mail',
  telefone: 'Telefone',
  concessionaria: 'Concessionária',
  numero: 'Nº da UC',
  denominacao: 'Denominação',
  endereco: 'Endereço',
  numeroCliente: 'Número do cliente',
  origem: 'Origem do contato',
  nascimento: 'Data de nascimento',
  genero: 'Gênero',
  estadoCivil: 'Estado civil',
  nacionalidade: 'Nacionalidade',
  naturalidade: 'Naturalidade',
  relatorioEmail: 'Relatório por e-mail',
  relatorioWhatsapp: 'Relatório por WhatsApp',
  acessoPortal: 'Acesso ao portal',
  vendedor: 'Vendedor responsável',
  responsaveis: 'Responsáveis',
  compartilhadoCom: 'Compartilhado com',
  tags: 'Tags',
  situacao: 'Situação',
  motivo: 'Motivo',
  descadastrar: 'Descadastrar',
  descontoPercentual: 'Desconto (%)',
  instituicao: 'Investidor',
  negativacao: 'Negativação',
  negativadoEm: 'Negativado em',
  situacaoGdash: 'Status no GDASH',
  aditivo: 'Aditivo',
  gdash_id: 'Id no GDASH',
  situacao_gdash: 'Status no GDASH',
  motivo_saida: 'Motivo do cancelamento/perda',
  saida_assinada_em: 'Assinatura do cancelamento',
  representante_nome: 'Representante legal',
  representante_cpf: 'CPF do representante legal',
  captado_em: 'Data de captação',
  assinado_em: 'Data de assinatura',
  ativado_em: 'Data de ativação',
  origem_detalhe: 'Origem (texto do GDASH)',
  email_concessionaria: 'E-mail na concessionária (GDASH)',
  valor_fatura_locacao: 'Valor fatura locação (informativo)',
}

const PREFIXO_CAMPO_PERSONALIZADO = 'campoPersonalizado:'

/** Rótulo de um campo do histórico; campos personalizados chegam como "campoPersonalizado:<nome>". */
export function rotuloCampo(campo: string): string {
  if (campo.startsWith(PREFIXO_CAMPO_PERSONALIZADO)) {
    return campo.slice(PREFIXO_CAMPO_PERSONALIZADO.length)
  }
  return ROTULO_CAMPO[campo] ?? campo
}

export function listarAssociados(http: HttpClient, filtro: FiltroAssociados) {
  const params = new URLSearchParams({
    pagina: String(filtro.pagina),
    tamanho: String(filtro.tamanho),
    ordenacao: filtro.ordenacao,
  })
  if (filtro.busca.trim()) params.set('busca', filtro.busca.trim())
  if (filtro.tipo) params.set('tipo', filtro.tipo)
  if (filtro.responsavelId) params.set('responsavelId', String(filtro.responsavelId))
  if (filtro.situacao) params.set('situacao', filtro.situacao)
  if (filtro.instituicaoId) params.set('instituicaoId', String(filtro.instituicaoId))
  if (filtro.tagId) params.set('tagId', String(filtro.tagId))
  if (filtro.negativado) params.set('negativado', 'true')
  if (filtro.gdash) params.set('gdash', 'true')
  return http.get<PaginaAssociados>(`/v1/associados?${params}`)
}

export function obterAssociado(http: HttpClient, id: number) {
  return http.get<Associado>(`/v1/associados/${id}`)
}

export function cadastrarAssociado(http: HttpClient, dados: NovoAssociado) {
  return http.request<Associado>('POST', '/v1/associados', { body: dados })
}

/** Substitui dados, complemento e atribuições: o que não vier fica vazio. */
export function editarAssociado(http: HttpClient, id: number, dados: EdicaoAssociado) {
  return http.request<Associado>('PUT', `/v1/associados/${id}`, { body: dados })
}

export function alterarSituacaoAssociado(
  http: HttpClient,
  id: number,
  versao: number,
  situacao: SituacaoAssociado,
) {
  return http.request<Associado>('PUT', `/v1/associados/${id}/situacao`, {
    body: { versao, situacao },
  })
}

export function alterarDadosComerciais(
  http: HttpClient,
  id: number,
  dados: AlteracaoDadosComerciais,
) {
  return http.request<Associado>('PUT', `/v1/associados/${id}/dados-comerciais`, { body: dados })
}

export function adicionarContato(http: HttpClient, id: number, dados: DadosContato) {
  return http.request<Contato>('POST', `/v1/associados/${id}/contatos`, { body: dados })
}

export function editarContato(
  http: HttpClient,
  id: number,
  contatoId: number,
  dados: DadosContato & { versao: number },
) {
  return http.request<Contato>('PUT', `/v1/associados/${id}/contatos/${contatoId}`, {
    body: dados,
  })
}

export function removerContato(http: HttpClient, id: number, contatoId: number, versao: number) {
  return http.request<void>('POST', `/v1/associados/${id}/contatos/${contatoId}/remocao`, {
    body: { versao },
  })
}

export function listarUcs(http: HttpClient, id: number) {
  return http.get<UnidadeConsumidora[]>(`/v1/associados/${id}/ucs`)
}

export function obterUc(http: HttpClient, id: number, ucId: number) {
  return http.get<UnidadeConsumidora>(`/v1/associados/${id}/ucs/${ucId}`)
}

export function cadastrarUc(
  http: HttpClient,
  id: number,
  dados: components['schemas']['NovaUcRequest'],
) {
  return http.request<UnidadeConsumidora>('POST', `/v1/associados/${id}/ucs`, { body: dados })
}

export function editarUc(
  http: HttpClient,
  id: number,
  ucId: number,
  dados: components['schemas']['EdicaoUcRequest'],
) {
  return http.request<UnidadeConsumidora>('PUT', `/v1/associados/${id}/ucs/${ucId}`, {
    body: dados,
  })
}

export function consultarHistorico(
  http: HttpClient,
  id: number,
  pagina: number,
  categoria: CategoriaHistorico | '',
  tamanho = 20,
) {
  const params = new URLSearchParams({ pagina: String(pagina), tamanho: String(tamanho) })
  if (categoria) params.set('categoria', categoria)
  return http.get<PaginaHistorico>(`/v1/associados/${id}/historico?${params}`)
}

/** Telefone guardado só com dígitos, exibido com DDI/DDD quando reconhecíveis. */
export function formatarTelefone(digitos: string | undefined | null): string {
  if (!digitos) return '—'
  const local = digitos.startsWith('55') && digitos.length >= 12 ? digitos.slice(2) : digitos
  const prefixo = local === digitos ? '' : '+55 '
  if (local.length === 11)
    return `${prefixo}(${local.slice(0, 2)}) ${local.slice(2, 7)}-${local.slice(7)}`
  if (local.length === 10)
    return `${prefixo}(${local.slice(0, 2)}) ${local.slice(2, 6)}-${local.slice(6)}`
  return digitos
}

const formatoData = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short' })
const formatoDataHora = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

export function formatarData(instante: string): string {
  return formatoData.format(new Date(instante))
}

export function formatarDataHora(instante: string): string {
  return formatoDataHora.format(new Date(instante))
}
