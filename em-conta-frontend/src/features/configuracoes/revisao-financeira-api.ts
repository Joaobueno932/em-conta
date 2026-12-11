import type { HttpClient } from '@/shared/api/http-client'
import type { components } from '@/shared/api/contract/schema'

/**
 * Relatório de revisão do administrador (auditoria:consultar-financeiro, decisão de 10/12/2026): cancelamentos de
 * cobrança, mudanças de vencimento e baixas manuais do GDASH, com autor, data, valor e motivo.
 */
export type RegistroRevisao = components['schemas']['RegistroRevisaoFinanceira']
export type TipoRevisao = RegistroRevisao['tipo']
type PaginaApi = components['schemas']['PaginaRevisaoFinanceira']

export const ROTULO_TIPO_REVISAO: Record<TipoRevisao, string> = {
  CANCELAMENTO_COBRANCA: 'Cancelamento de cobrança',
  VENCIMENTO_ALTERADO: 'Mudança de vencimento',
  BAIXA_MANUAL_GDASH: 'Baixa manual do GDASH',
  RETROCESSO_INADIMPLENCIA: 'Retrocesso no quadro de inadimplência',
  EXCLUSAO_USINA: 'Exclusão da usina por inadimplência',
  ACORDO_INADIMPLENCIA: 'Acordo de inadimplência',
  RETIRADA_PROTESTO_NEGATIVACAO: 'Retirada de protesto/negativação',
  PRESCRICAO: 'Prescrição',
}

export interface FiltroRevisao {
  /** aaaa-mm-dd */
  de: string
  ate: string
  /** Id do usuário (texto, como no seletor); vazio = todos. */
  usuario: string
  tipo: TipoRevisao | ''
  pagina: number
}

export const TAMANHO_REVISAO = 50

export const chavesRevisao = {
  lista: (f: FiltroRevisao) => ['revisao-financeira', f] as const,
}

function parametros(f: Omit<FiltroRevisao, 'pagina'>) {
  const p = new URLSearchParams({ de: f.de, ate: f.ate })
  if (f.usuario) p.set('usuarioId', f.usuario)
  if (f.tipo) p.set('tipo', f.tipo)
  return p
}

export async function listarRevisao(http: HttpClient, f: FiltroRevisao) {
  const p = parametros(f)
  p.set('pagina', String(f.pagina))
  p.set('tamanho', String(TAMANHO_REVISAO))
  const r = await http.get<PaginaApi>(`/v1/auditoria/financeiro?${p}`)
  return {
    itens: r.itens,
    totalItens: r.total,
    totalPaginas: Math.max(1, Math.ceil(r.total / TAMANHO_REVISAO)),
  }
}

export const urlExportacaoRevisao = (f: Omit<FiltroRevisao, 'pagina'>) =>
  `/api/v1/auditoria/financeiro/exportacao?${parametros(f)}`

/** Primeiro dia do mês corrente e hoje, no fuso do navegador (aaaa-mm-dd). */
export function periodoDoMes(hoje = new Date()): { de: string; ate: string } {
  const iso = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  return { de: iso(new Date(hoje.getFullYear(), hoje.getMonth(), 1)), ate: iso(hoje) }
}
