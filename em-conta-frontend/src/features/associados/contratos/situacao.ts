import assinatura15 from '@/shared/assets/figma/assinatura-15-alerta.svg'
import check15 from '@/shared/assets/figma/check-circulo-15-destaque-forte.svg'
import proibido15 from '@/shared/assets/figma/proibido-15-texto2.svg'
import relogio15 from '@/shared/assets/figma/relogio-15-info.svg'
import x15 from '@/shared/assets/figma/x-circulo-15-erro.svg'

import type { SituacaoAssinatura, UcContrato } from './contratos-api'

/** Selo da situação da assinatura (variantes do "Assinatura Badge" lidas pelo MCP figma). */
export const SELO_ASSINATURA: Record<
  SituacaoAssinatura,
  { rotulo: string; tom: 'destaque' | 'info' | 'alerta' | 'erro' | 'neutro'; icone: string }
> = {
  RASCUNHO: { rotulo: 'Não enviado', tom: 'neutro', icone: relogio15 },
  ASSINADO: { rotulo: 'Assinado', tom: 'destaque', icone: check15 },
  AGUARDANDO: { rotulo: 'Aguardando assinatura', tom: 'info', icone: relogio15 },
  PARCIAL: { rotulo: 'Assinatura parcial', tom: 'alerta', icone: assinatura15 },
  RECUSADO: { rotulo: 'Recusado', tom: 'erro', icone: x15 },
  CANCELADO: { rotulo: 'Cancelada', tom: 'neutro', icone: proibido15 },
}

/** Selo da UC no contrato (variantes do "UC Badge"). */
export const SELO_UC: Record<
  UcContrato['situacao'],
  { rotulo: string; tom: 'destaque' | 'info' | 'neutro' }
> = {
  FATURANDO: { rotulo: 'Faturando', tom: 'destaque' },
  CONTRATADA: { rotulo: 'Contratada', tom: 'info' },
  EM_CONTRATACAO: { rotulo: 'Em contratação', tom: 'neutro' },
}

export const aguardaAssinatura = (s: SituacaoAssinatura) => s === 'AGUARDANDO' || s === 'PARCIAL'
