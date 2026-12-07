import { avisar } from '@/shared/components/use-avisos'

import { enderecoDocumento, type ContratoResumo } from './contratos-api'

/**
 * Ações de contrato usadas na lista, no menu da linha, nas janelas e no detalhe. O sistema de
 * assinatura desta etapa (adaptador falso) não devolve link de assinatura: copiar o link fica
 * indisponível. Baixar abre o PDF gerado do contrato.
 */
export async function copiarLinkDeAssinatura(_id: number, link?: string | null) {
  if (!link) return
  try {
    await navigator.clipboard.writeText(link)
  } catch {
    // Sem acesso à área de transferência (permissão negada): o link continua visível no detalhe.
    return
  }
  avisar('Link de assinatura copiado', 'Envie o link pelo canal combinado com o signatário.')
}

export function avisarDownload(c: Pick<ContratoResumo, 'id' | 'documento' | 'associado'>) {
  window.open(enderecoDocumento(c.id), '_blank', 'noopener')
}
