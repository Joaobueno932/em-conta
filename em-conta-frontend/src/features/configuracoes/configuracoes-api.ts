import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

export type Empresa = components['schemas']['Empresa']
export type DadosEmpresa = Omit<components['schemas']['EmpresaRequest'], 'versao' | 'justificativa'>
export type Parametro = components['schemas']['ParametroSistema']
export type RegistroAuditoria = components['schemas']['RegistroAuditoria']
export type PaginaAuditoria = components['schemas']['PaginaAuditoria']
export type AreaAuditoria = RegistroAuditoria['area']
export type MinhaConta = components['schemas']['MinhaConta']
export type Tema = NonNullable<components['schemas']['PreferenciasUsuario']['tema']>

export const chavesConfiguracoes = {
  todas: ['configuracoes'] as const,
  empresa: ['configuracoes', 'empresa'] as const,
  parametros: ['configuracoes', 'parametros'] as const,
  historicoParametro: (chave: string) =>
    ['configuracoes', 'parametros', chave, 'historico'] as const,
  auditoria: (area: AreaAuditoria | '', pagina: number) =>
    ['configuracoes', 'auditoria', area, pagina] as const,
  minhaConta: ['configuracoes', 'minha-conta'] as const,
  tema: ['configuracoes', 'tema'] as const,
}

export const ROTULO_AREA: Record<AreaAuditoria, string> = {
  EMPRESA: 'Empresa',
  PARAMETROS: 'Parâmetros',
}

export const ROTULO_UNIDADE: Record<Parametro['unidade'], [string, string]> = {
  HORAS: ['hora', 'horas'],
  DIAS: ['dia', 'dias'],
}

export const ROTULO_CAMPO_EMPRESA: Record<string, string> = {
  razaoSocial: 'Razão social',
  nomeFantasia: 'Nome fantasia',
  cnpj: 'CNPJ',
  email: 'E-mail institucional',
  telefone: 'Telefone',
  endereco: 'Endereço',
  cidade: 'Cidade',
  uf: 'UF',
  cep: 'CEP',
}

/** "24 horas"; sem valor, "Não definido". */
export function valorParametro(p: Pick<Parametro, 'valor' | 'unidade'>): string {
  if (p.valor == null) return 'Não definido'
  const [um, varios] = ROTULO_UNIDADE[p.unidade]
  return `${p.valor} ${p.valor === 1 ? um : varios}`
}

export function obterEmpresa(http: HttpClient) {
  return http.get<Empresa>('/v1/empresa')
}

export function editarEmpresa(
  http: HttpClient,
  dados: DadosEmpresa,
  versao: number,
  justificativa?: string,
) {
  return http.request<Empresa>('PUT', '/v1/empresa', {
    body: { ...dados, versao, justificativa: justificativa?.trim() || undefined },
  })
}

export function listarParametros(http: HttpClient) {
  return http.get<Parametro[]>('/v1/parametros')
}

export function alterarParametro(
  http: HttpClient,
  chave: string,
  valor: number,
  versao: number,
  justificativa: string,
) {
  return http.request<Parametro>('PUT', `/v1/parametros/${chave}`, {
    body: { valor, versao, justificativa },
  })
}

export function historicoParametro(http: HttpClient, chave: string) {
  return http.get<PaginaAuditoria>(`/v1/parametros/${chave}/historico?tamanho=20`)
}

export function listarAuditoria(
  http: HttpClient,
  filtro: { area?: AreaAuditoria | ''; pagina?: number; tamanho?: number } = {},
) {
  const params = new URLSearchParams({
    pagina: String(filtro.pagina ?? 0),
    tamanho: String(filtro.tamanho ?? 20),
  })
  if (filtro.area) params.set('area', filtro.area)
  return http.get<PaginaAuditoria>(`/v1/auditoria?${params}`)
}

export function obterMinhaConta(http: HttpClient) {
  return http.get<MinhaConta>('/v1/usuarios/eu')
}

export function alterarMeuTelefone(http: HttpClient, telefone: string) {
  return http.request<MinhaConta>('PATCH', '/v1/usuarios/eu', {
    body: { telefone: telefone.trim() || null },
  })
}

export function enviarMinhaFoto(http: HttpClient, arquivo: File) {
  const corpo = new FormData()
  corpo.append('arquivo', arquivo)
  return http.request<MinhaConta>('PUT', '/v1/usuarios/eu/foto', { body: corpo })
}

export function removerMinhaFoto(http: HttpClient) {
  return http.request<void>('DELETE', '/v1/usuarios/eu/foto')
}

/** Endereço da foto, com a data da última troca para o navegador não mostrar a antiga do cache. */
export function enderecoMinhaFoto(conta: Pick<MinhaConta, 'fotoAtualizadaEm'>): string {
  return `/api/v1/usuarios/eu/foto?v=${encodeURIComponent(conta.fotoAtualizadaEm ?? '')}`
}

export function obterPreferencias(http: HttpClient) {
  return http.get<components['schemas']['PreferenciasUsuario']>('/v1/usuarios/eu/preferencias')
}

export function definirTema(http: HttpClient, tema: Tema) {
  return http.request<components['schemas']['PreferenciasUsuario']>(
    'PUT',
    '/v1/usuarios/eu/preferencias',
    { body: { tema } },
  )
}

/** "(67) 99999-0000" a partir dos dígitos. */
export function formatarTelefone(digitos: string | null | undefined): string {
  if (!digitos) return '—'
  const ddd = digitos.slice(0, 2)
  const resto = digitos.slice(2)
  const corte = resto.length === 9 ? 5 : 4
  return `(${ddd}) ${resto.slice(0, corte)}-${resto.slice(corte)}`
}

export function formatarCnpj(d: string | null | undefined): string {
  if (!d) return '—'
  return `${d.slice(0, 2)}.${d.slice(2, 5)}.${d.slice(5, 8)}/${d.slice(8, 12)}-${d.slice(12)}`
}

export function formatarCep(d: string | null | undefined): string {
  return d ? `${d.slice(0, 5)}-${d.slice(5)}` : '—'
}
