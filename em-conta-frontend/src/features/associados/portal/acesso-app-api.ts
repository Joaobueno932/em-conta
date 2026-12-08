import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Acesso do associado ao app/portal do cliente (M14), lado da equipe: pessoas com acesso, convites pendentes,
 * convite e revogação. Permissão `portal:gerenciar-acessos` (só administrador). As pessoas usam a API do cliente
 * (/api/v1/cliente), que ainda não tem tela neste frontend: a plataforma do app não foi definida (RN-APP-07).
 */
export type AcessosAssociado = components['schemas']['PortalAcessosAssociado']
export type PessoaComAcesso = components['schemas']['ClientePessoaComAcesso']
export type ConvitePendente = components['schemas']['ClienteConvite']
export type Papel = PessoaComAcesso['papel']

export const ROTULO_PAPEL: Record<Papel, string> = {
  TITULAR: 'Titular',
  REPRESENTANTE: 'Representante',
  MEMBRO: 'Membro',
}

export interface NovoConvite {
  nome: string
  email: string
  cpf: string
  papel: Papel
}

export function listarAcessos(http: HttpClient, associadoId: number) {
  return http.get<AcessosAssociado>(`/v1/portal/associados/${associadoId}/acessos`)
}

export function convidar(http: HttpClient, associadoId: number, convite: NovoConvite) {
  return http.request<components['schemas']['PortalConviteCriado']>(
    'POST',
    `/v1/portal/associados/${associadoId}/convites`,
    { body: convite },
  )
}

export function cancelarConvite(http: HttpClient, associadoId: number, conviteId: number) {
  return http.request<void>(
    'POST',
    `/v1/portal/associados/${associadoId}/convites/${conviteId}/cancelamento`,
  )
}

export function revogarAcesso(http: HttpClient, associadoId: number, contaId: number) {
  return http.request<void>(
    'POST',
    `/v1/portal/associados/${associadoId}/acessos/${contaId}/revogacao`,
  )
}

/** Papéis possíveis pelo tipo do associado: PF só tem o titular; PJ, representantes e membros. */
export function papeisDoTipo(tipo: 'PF' | 'PJ'): Papel[] {
  return tipo === 'PF' ? ['TITULAR'] : ['REPRESENTANTE', 'MEMBRO']
}
