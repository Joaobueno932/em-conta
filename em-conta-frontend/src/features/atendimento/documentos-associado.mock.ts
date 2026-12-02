import casa20 from '@/shared/assets/figma/casa-20-texto.svg'
import identidade20 from '@/shared/assets/figma/identidade-20-texto.svg'
import prancheta20 from '@/shared/assets/figma/prancheta-20-texto.svg'

/**
 * Documentos do associado na seção "Documentos" do painel do Atendimento (AT-11/AT-12) e no modal
 * "Visualizar Documento" (777:64222). Não há endpoint de documentos do associado: a lista são os
 * três tipos dos quadros, com a prévia ilustrativa do modal (ver docs/lacunas-backend.md).
 */
export interface DocumentoAssociado {
  id: 'identificacao' | 'endereco' | 'adesao'
  titulo: string
  icone: string
  paginas: number
}

export const DOCUMENTOS_ASSOCIADO: DocumentoAssociado[] = [
  { id: 'identificacao', titulo: 'Identificação do titular', icone: identidade20, paginas: 2 },
  { id: 'endereco', titulo: 'Comprovante de endereço', icone: casa20, paginas: 1 },
  { id: 'adesao', titulo: 'Termo de Adesão', icone: prancheta20, paginas: 1 },
]
