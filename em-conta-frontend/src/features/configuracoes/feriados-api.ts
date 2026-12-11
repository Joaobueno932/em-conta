import type { HttpClient } from '@/shared/api/http-client'
import type { components } from '@/shared/api/contract/schema'

/**
 * Tabela de feriados do calendário de dias úteis (Configurações): segunda a sexta, fora os feriados cadastrados.
 * Usada pela inadimplência ("Contatar hoje" e prazos em dias úteis). Editar exige configuracoes:editar e
 * justificativa; tudo vai para a auditoria.
 */
export type Feriado = components['schemas']['Feriado']
export type Abrangencia = Feriado['abrangencia']

export const ROTULO_ABRANGENCIA: Record<Abrangencia, string> = {
  NACIONAL: 'Nacional',
  MS: 'Estadual (MS)',
  CAMPO_GRANDE: 'Municipal (Campo Grande)',
}

export interface DadosFeriado {
  /** aaaa-mm-dd */
  data: string
  nome: string
  abrangencia: Abrangencia
  justificativa: string
}

export const chavesFeriados = {
  todas: ['feriados'] as const,
  ano: (ano: number) => ['feriados', ano] as const,
}

export const listarFeriados = (http: HttpClient, ano: number) =>
  http.get<Feriado[]>(`/v1/feriados?ano=${ano}`)

export const incluirFeriado = (http: HttpClient, dados: DadosFeriado) =>
  http.request<Feriado>('POST', '/v1/feriados', { body: dados })

export const alterarFeriado = (http: HttpClient, id: number, versao: number, dados: DadosFeriado) =>
  http.request<Feriado>('PUT', `/v1/feriados/${id}`, { body: { ...dados, versao } })

export const excluirFeriado = (
  http: HttpClient,
  id: number,
  versao: number,
  justificativa: string,
) => http.request<void>('POST', `/v1/feriados/${id}/exclusao`, { body: { versao, justificativa } })

/** "qua., 26/08/2027" a partir de aaaa-mm-dd, sem fuso (a data é local). */
export function formatarDiaFeriado(data: string): string {
  const [a, m, d] = data.split('-').map(Number)
  const dia = new Date(a!, m! - 1, d!)
  const semana = dia.toLocaleDateString('pt-BR', { weekday: 'short' })
  return `${semana} ${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}/${a}`
}
