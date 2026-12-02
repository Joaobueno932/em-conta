import { avisar } from '@/shared/components/use-avisos'

import { obterContrato, type ContratoResumo } from './contratos.mock'

/**
 * Ações de contrato usadas na lista, no menu da linha, nas janelas e no detalhe. Copiar o link e
 * baixar o documento não gravam nada: só avisam (CT-08 e OV-C12). O protótipo não baixa arquivo.
 */
export async function copiarLinkDeAssinatura(id: number, link?: string | null) {
  const endereco = link ?? (await obterContrato(id))?.link
  if (!endereco) return
  try {
    await navigator.clipboard.writeText(endereco)
  } catch {
    // Sem acesso à área de transferência (permissão negada): o link continua visível no detalhe.
    return
  }
  avisar('Link de assinatura copiado', 'Envie o link pelo canal combinado com o signatário.')
}

export function avisarDownload(
  c: Pick<ContratoResumo, 'documento' | 'associado'>,
  arquivo?: string,
) {
  avisar(
    'Download iniciado',
    `${arquivo ?? c.documento} — ${c.associado} (PDF). Demonstração.`,
    undefined,
    'info',
  )
}
