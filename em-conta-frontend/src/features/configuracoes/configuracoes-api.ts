import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

export type Empresa = components['schemas']['Empresa']
export type DadosEmpresa = Omit<components['schemas']['EmpresaRequest'], 'versao' | 'justificativa'>
export type Parametro = components['schemas']['ParametroSistema']
export type RegistroAuditoria = components['schemas']['RegistroAuditoria']
export type PaginaAuditoria = components['schemas']['PaginaAuditoria']
export type AreaAuditoria = RegistroAuditoria['area']
export type TipoAuditoria = RegistroAuditoria['tipo']
export type PreferenciaNotificacao = components['schemas']['PreferenciaNotificacao']
export type TipoNotificacao = PreferenciaNotificacao['tipo']
export type MinhaConta = components['schemas']['MinhaConta']
export type Tema = NonNullable<components['schemas']['PreferenciasUsuario']['tema']>

export const chavesConfiguracoes = {
  todas: ['configuracoes'] as const,
  empresa: ['configuracoes', 'empresa'] as const,
  parametros: ['configuracoes', 'parametros'] as const,
  historicoParametro: (chave: string) =>
    ['configuracoes', 'parametros', chave, 'historico'] as const,
  auditoria: (tipo: TipoAuditoria | '', pagina: number) =>
    ['configuracoes', 'auditoria', tipo, pagina] as const,
  notificacoes: ['configuracoes', 'notificacoes'] as const,
  minhaConta: ['configuracoes', 'minha-conta'] as const,
  tema: ['configuracoes', 'tema'] as const,
}

/** Auditoria unificada (decisão provisória de 06/12/2026): segurança, configurações e cadastro. */
export const ROTULO_TIPO: Record<TipoAuditoria, string> = {
  SEGURANCA: 'Segurança',
  CONFIGURACOES: 'Configurações',
  CADASTRO: 'Cadastro de associados',
}

export const ROTULO_AREA: Record<string, string> = {
  EMPRESA: 'Empresa',
  PARAMETROS: 'Parâmetros',
  SEGURANCA: 'Segurança',
  CADASTRO: 'Cadastro',
  CONTATOS: 'Contatos',
  UNIDADES_CONSUMIDORAS: 'UCs',
  DOCUMENTOS: 'Documentos',
}

/** Eventos de segurança e do cadastro, em linguagem da tela; o desconhecido aparece como veio. */
export const ROTULO_ACAO: Record<string, string> = {
  ADMINISTRADOR_INICIAL_CRIADO: 'Administrador inicial criado',
  LOGIN_SUCESSO: 'Entrou no sistema',
  LOGIN_FALHA: 'Tentativa de entrada recusada',
  LOGIN_BLOQUEADO: 'Entrada bloqueada por tentativas',
  LOGOUT: 'Saiu do sistema',
  CONVITE_CRIADO: 'Convidou usuário',
  CONVITE_REENVIADO: 'Reenviou convite',
  CONVITE_ACEITO: 'Aceitou convite',
  CONVITE_EMAIL_FALHOU: 'Falha no e-mail de convite',
  RECUPERACAO_SOLICITADA: 'Pediu recuperação de senha',
  RECUPERACAO_EMAIL_FALHOU: 'Falha no e-mail de recuperação',
  SENHA_REDEFINIDA: 'Redefiniu a senha',
  SENHA_ALTERADA: 'Alterou a senha',
  SENHA_ATUAL_INCORRETA: 'Senha atual incorreta',
  USUARIO_RENOMEADO: 'Renomeou usuário',
  PERFIS_ALTERADOS: 'Alterou perfis',
  USUARIO_DESATIVADO: 'Desativou usuário',
  USUARIO_REATIVADO: 'Reativou usuário',
  ASSOCIADO_CADASTRADO: 'Cadastrou associado',
  ASSOCIADO_ALTERADO: 'Alterou associado',
  CONTATO_ADICIONADO: 'Adicionou contato',
  CONTATO_ALTERADO: 'Alterou contato',
  CONTATO_REMOVIDO: 'Removeu contato',
  UC_CADASTRADA: 'Cadastrou UC',
  UC_ALTERADA: 'Alterou UC',
  DOCUMENTO_ENVIADO: 'Enviou documento',
  DOCUMENTO_REMOVIDO: 'Removeu documento',
}

export const ROTULO_UNIDADE: Record<Parametro['unidade'], [string, string]> = {
  HORAS: ['hora', 'horas'],
  DIAS: ['dia', 'dias'],
  PERCENTUAL: ['%', '%'],
  DIA_DO_MES: ['(dia do mês)', '(dia do mês)'],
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
  filtro: { tipo?: TipoAuditoria | ''; pagina?: number; tamanho?: number } = {},
) {
  const params = new URLSearchParams({
    pagina: String(filtro.pagina ?? 0),
    tamanho: String(filtro.tamanho ?? 20),
  })
  if (filtro.tipo) params.set('tipo', filtro.tipo)
  return http.get<PaginaAuditoria>(`/v1/auditoria?${params}`)
}

export function listarPreferenciasNotificacao(http: HttpClient) {
  return http.get<PreferenciaNotificacao[]>('/v1/notificacoes/preferencias')
}

export function definirPreferenciaNotificacao(
  http: HttpClient,
  tipo: TipoNotificacao,
  ativa: boolean,
) {
  return http.request<PreferenciaNotificacao[]>('PUT', `/v1/notificacoes/preferencias/${tipo}`, {
    body: { ativa },
  })
}

/** Área de cada tipo na tela de preferências. */
export const AREA_NOTIFICACAO: Record<TipoNotificacao, string> = {
  ATENDIMENTO_TRANSFERIDO: 'Atendimento',
  MENCAO_EM_NOTA: 'Associados',
  PENDENCIA_ATRIBUIDA: 'Associados',
  CONTRATO_ASSINADO: 'Contratos e assinaturas',
  CONTRATO_RECUSADO: 'Contratos e assinaturas',
  IMPORTACAO_FATURA_COM_ERRO: 'Faturas',
  COBRANCA_VENCIDA: 'Cobranças',
  INADIMPLENCIA_PROMESSA_VENCIDA: 'Inadimplência',
  INADIMPLENCIA_PARCELA_VENCIDA: 'Inadimplência',
  INADIMPLENCIA_ATRASADO_NA_REGUA: 'Inadimplência',
  INADIMPLENCIA_RETIRADA_PRAZO: 'Inadimplência',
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
