import type { RouteLocationRaw } from 'vue-router'

import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'
import alerta18 from '@/shared/assets/figma/alerta-18-destaque-forte.svg'
import aperto18 from '@/shared/assets/figma/aperto-18-texto.svg'

/**
 * Notificações do sino (GET /notificacoes, leitura de uma e de todas). Cada usuário só vê as próprias. Quais
 * eventos geram notificação ainda é decisão de negócio; hoje só a transferência de atendimento.
 */
export type Notificacao = components['schemas']['Notificacao']
export type PaginaNotificacoes = components['schemas']['PaginaNotificacoes']

export const chavesNotificacoes = {
  todas: ['notificacoes'] as const,
  lista: (naoLidas: boolean) => ['notificacoes', 'lista', naoLidas] as const,
}

export function listarNotificacoes(http: HttpClient, naoLidas = false, tamanho = 30) {
  return http.get<PaginaNotificacoes>(`/v1/notificacoes?naoLidas=${naoLidas}&tamanho=${tamanho}`)
}

export function lerNotificacao(http: HttpClient, id: number) {
  return http.request<void>('POST', `/v1/notificacoes/${id}/leitura`)
}

export function lerTodas(http: HttpClient) {
  return http.request<void>('POST', '/v1/notificacoes/leitura')
}

/** Onde a notificação leva; sem registro conhecido, nenhum destino (a tela avisa). */
export function destino(n: Notificacao): RouteLocationRaw | undefined {
  if (n.referenciaTipo === 'ATENDIMENTO' && n.referenciaId)
    return { name: 'atendimento', query: { id: String(n.referenciaId) } }
  if (n.referenciaTipo === 'CASO_INADIMPLENCIA' && n.referenciaId)
    return { name: 'inadimplencia', query: { caso: String(n.referenciaId) } }
  return undefined
}

export function iconeNotificacao(n: Notificacao): string {
  return n.tipo.startsWith('ATENDIMENTO') ? aperto18 : alerta18
}

/** "agora", "há 5 min", "há 2 h", "ontem" ou a data. */
export function quando(instante: string, agora = Date.now()): string {
  const minutos = Math.floor((agora - Date.parse(instante)) / 60_000)
  if (minutos < 1) return 'agora'
  if (minutos < 60) return `há ${minutos} min`
  const horas = Math.floor(minutos / 60)
  if (horas < 24) return `há ${horas} h`
  if (horas < 48) return 'ontem'
  return new Date(instante).toLocaleDateString('pt-BR')
}
