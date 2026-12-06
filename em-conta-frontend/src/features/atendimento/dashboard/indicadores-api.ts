import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Indicadores do Dashboard do atendimento, calculados no backend das tabelas do atendimento. Tempos em
 * segundos, corridos (sem horário comercial). Definições: espera = da entrada na fila até a primeira
 * atribuição; 1ª resposta = da atribuição até a primeira mensagem do atendente; duração = da atribuição
 * até o encerramento. O período conta os atendimentos encerrados nele.
 */
export type AoVivo = components['schemas']['IndicadoresAoVivo']
export type Periodo = components['schemas']['IndicadoresPeriodo']
export type ContagemIndicador = components['schemas']['ContagemIndicador']

export const chavesIndicadores = {
  aoVivo: (setorId: number | null) => ['atendimento', 'indicadores', 'ao-vivo', setorId] as const,
  periodo: (de: string, ate: string, setorId: number | null) =>
    ['atendimento', 'indicadores', 'periodo', de, ate, setorId] as const,
}

export function indicadoresAoVivo(http: HttpClient, setorId: number | null) {
  return http.get<AoVivo>(
    `/v1/atendimento/indicadores/ao-vivo${setorId ? `?setorId=${setorId}` : ''}`,
  )
}

export function indicadoresPeriodo(
  http: HttpClient,
  de: string,
  ate: string,
  setorId: number | null,
) {
  const params = new URLSearchParams({ de, ate })
  if (setorId) params.set('setorId', String(setorId))
  return http.get<Periodo>(`/v1/atendimento/indicadores/periodo?${params}`)
}

/** 260 s → "04min 20s"; 3 900 s → "1h 05min"; sem dado → "—". */
export function duracao(segundos: number | null | undefined): string {
  if (segundos == null) return '—'
  const dois = (n: number) => String(n).padStart(2, '0')
  const h = Math.floor(segundos / 3600)
  const m = Math.floor((segundos % 3600) / 60)
  const s = Math.round(segundos % 60)
  return h ? `${h}h ${dois(m)}min` : `${dois(m)}min ${dois(s)}s`
}

/** Barras dos gráficos de volume; sem setor vira "Sem setor". */
export function barras(lista: ContagemIndicador[] | undefined) {
  return (lista ?? []).map((c) => ({ rotulo: c.nome ?? 'Sem setor', valor: c.quantidade }))
}

/** Cinco marcas do eixo Y, arredondadas para cima a partir do maior valor. */
export function marcas(valores: number[]): number[] {
  const maior = Math.max(4, ...valores)
  const passo = Math.ceil(maior / 4)
  return [0, passo, passo * 2, passo * 3, passo * 4]
}

/** Data de hoje e o primeiro dia do mês, em AAAA-MM-DD no fuso do navegador. */
export function periodoPadrao(hoje = new Date()): { de: string; ate: string } {
  const dois = (n: number) => String(n).padStart(2, '0')
  const ano = hoje.getFullYear()
  const mes = dois(hoje.getMonth() + 1)
  return { de: `${ano}-${mes}-01`, ate: `${ano}-${mes}-${dois(hoje.getDate())}` }
}
