import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

import type { Associado } from '../associados-api'

/**
 * Equipe Em Conta, tags, campos personalizados e notas da linha do tempo do associado (NA-01 a NA-05,
 * ED-01, AD-01, AD-05, AD-07 e os overlays de equipe, tags e campos), com os rótulos das listas fixas
 * do protótipo. As regras ficam no backend (docs/associados.md do em-conta-backend).
 */
export type MembroEquipe = components['schemas']['MembroEquipe']
export type TagAssociado = components['schemas']['TagAssociado']
export type CampoPersonalizado = components['schemas']['CampoPersonalizado']
export type ValorCampo = components['schemas']['ValorCampoPersonalizado']
export type TipoCampo = CampoPersonalizado['tipo']
export type NotaAssociado = components['schemas']['NotaAssociado']
export type PaginaNotas = components['schemas']['PaginaNotas']
export type UsuarioReferencia = components['schemas']['UsuarioReferencia']
export type EnderecoAssociado = components['schemas']['EnderecoAssociado']
export type DadosPessoaisAssociado = components['schemas']['DadosPessoaisAssociado']
export type OrigemContato = NonNullable<Associado['origem']>
export type Genero = NonNullable<DadosPessoaisAssociado['genero']>
export type EstadoCivil = NonNullable<DadosPessoaisAssociado['estadoCivil']>
export type Nacionalidade = NonNullable<DadosPessoaisAssociado['nacionalidade']>

export const chavesCadastro = {
  equipe: ['equipe'] as const,
  tags: ['associados', 'tags'] as const,
  campos: ['associados', 'campos-personalizados'] as const,
  notas: (id: number) => ['associados', 'notas', id] as const,
}

// Listas fixas das pranchas (NA-01, NA-02); a origem tem "Outro" por decisão de 02/12/2026.
export const ROTULO_ORIGEM: Record<OrigemContato, string> = {
  PROSPECCAO_COMERCIAL: 'Prospecção comercial',
  WHATSAPP: 'WhatsApp',
  LP_NOVO: 'LP NOVO',
  INDICACAO: 'Indicação',
  OUTRO: 'Outro',
}
export const ROTULO_GENERO: Record<Genero, string> = {
  FEMININO: 'Feminino',
  MASCULINO: 'Masculino',
  OUTRO: 'Outro',
  NAO_INFORMADO: 'Prefiro não informar',
}
export const ROTULO_ESTADO_CIVIL: Record<EstadoCivil, string> = {
  SOLTEIRO: 'Solteira(o)',
  CASADO: 'Casada(o)',
  DIVORCIADO: 'Divorciada(o)',
  VIUVO: 'Viúva(o)',
  UNIAO_ESTAVEL: 'União estável',
}
export const ROTULO_NACIONALIDADE: Record<Nacionalidade, string> = {
  BRASILEIRA: 'Brasileira',
  ESTRANGEIRA: 'Estrangeira',
}
export const ROTULO_TIPO_CAMPO: Record<TipoCampo, string> = {
  TEXTO_CURTO: 'Texto curto',
  DATA: 'Data',
  SIM_NAO: 'Sim/Não',
}

/** Opções de um seletor a partir de um mapa de rótulos, na ordem das pranchas. */
export function opcoesDe<T extends string>(rotulos: Record<T, string>) {
  return (Object.entries(rotulos) as [T, string][]).map(([valor, rotulo]) => ({ valor, rotulo }))
}

/** Papel exibido na seleção de equipe: os perfis do usuário. */
export function papelDe(membro: MembroEquipe): string {
  return membro.perfis.join(' · ') || 'Sem perfil'
}

export function listarEquipe(http: HttpClient) {
  return http.get<MembroEquipe[]>('/v1/equipe')
}

export function listarTags(http: HttpClient) {
  return http.get<TagAssociado[]>('/v1/associados/tags')
}

export function criarTag(http: HttpClient, nome: string) {
  return http.request<TagAssociado>('POST', '/v1/associados/tags', { body: { nome } })
}

export function listarCampos(http: HttpClient) {
  return http.get<CampoPersonalizado[]>('/v1/associados/campos-personalizados')
}

export function criarCampo(
  http: HttpClient,
  dados: components['schemas']['CampoPersonalizadoRequest'],
) {
  return http.request<CampoPersonalizado>('POST', '/v1/associados/campos-personalizados', {
    body: dados,
  })
}

export function editarCampo(
  http: HttpClient,
  id: number,
  dados: components['schemas']['EdicaoCampoPersonalizadoRequest'],
) {
  return http.request<CampoPersonalizado>('PUT', `/v1/associados/campos-personalizados/${id}`, {
    body: dados,
  })
}

export function alterarSituacaoCampo(http: HttpClient, campo: CampoPersonalizado, ativo: boolean) {
  const acao = ativo ? 'ativacao' : 'desativacao'
  return http.request<CampoPersonalizado>(
    'POST',
    `/v1/associados/campos-personalizados/${campo.id}/${acao}`,
    { body: { versao: campo.versao } },
  )
}

export function excluirCampo(http: HttpClient, campo: CampoPersonalizado) {
  return http.request<void>('POST', `/v1/associados/campos-personalizados/${campo.id}/exclusao`, {
    body: { versao: campo.versao },
  })
}

export function listarNotas(http: HttpClient, id: number, tamanho = 50) {
  return http.get<PaginaNotas>(`/v1/associados/${id}/notas?pagina=0&tamanho=${tamanho}`)
}

export function registrarNota(http: HttpClient, id: number, texto: string, mencoes: number[]) {
  return http.request<NotaAssociado>('POST', `/v1/associados/${id}/notas`, {
    body: { texto, mencoes },
  })
}

const SO_DATA = /^(\d{2})\/(\d{2})\/(\d{4})$/

/** "12/03/2026" → "2026-03-12"; vazio continua vazio e data inválida devolve null. */
export function dataIso(texto: string): string | null {
  const limpo = texto.trim()
  if (!limpo) return ''
  const m = SO_DATA.exec(limpo)
  if (!m) return null
  const [, dia, mes, ano] = m
  const iso = `${ano}-${mes}-${dia}`
  const data = new Date(`${iso}T00:00:00Z`)
  return Number.isNaN(data.getTime()) || data.toISOString().slice(0, 10) !== iso ? null : iso
}

/** "2026-03-12" → "12/03/2026". */
export function dataBr(iso: string | null | undefined): string {
  if (!iso) return ''
  const [ano, mes, dia] = iso.split('-')
  return `${dia}/${mes}/${ano}`
}

/** Valor de um campo personalizado como a ficha mostra. */
export function valorExibido(tipo: TipoCampo, valor: string): string {
  if (tipo === 'SIM_NAO') return valor === 'SIM' ? 'Sim' : 'Não'
  if (tipo === 'DATA') return dataBr(valor)
  return valor
}
