import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

/**
 * Documentos do associado (AT-11/12, NC-04, RV-D e os anexos de AD-01): PDF, JPG ou PNG até 10 MB, de um
 * tipo da lista fixa aprovada (Outro inclusive). A remoção é lógica; o conteúdo é servido pela API com a
 * sessão, por isso a tela usa o endereço direto em <img>, <object> e no download.
 */
export type DocumentoAssociado = components['schemas']['DocumentoAssociado']
export type TipoDocumento = DocumentoAssociado['tipo']

export const LIMITE_DOCUMENTO_BYTES = 10 * 1024 * 1024
export const ACEITOS_DOCUMENTO = '.pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png'

export const ROTULO_TIPO_DOCUMENTO: Record<TipoDocumento, string> = {
  IDENTIFICACAO: 'Documento de identificação com foto',
  COMPROVANTE_ENDERECO: 'Comprovante de endereço',
  CONTRATO_SOCIAL: 'Contrato social',
  CARTAO_CNPJ: 'Cartão CNPJ',
  PROCURACAO: 'Procuração do representante legal',
  CONTA_ENERGIA: 'Conta de energia da UC',
  COMPROVANTE_TITULARIDADE_UC: 'Comprovante de titularidade da UC',
  OUTRO: 'Outro',
}

export const chavesDocumentos = {
  lista: (id: number) => ['associados', 'documentos', id] as const,
}

export function listarDocumentos(http: HttpClient, id: number) {
  return http.get<DocumentoAssociado[]>(`/v1/associados/${id}/documentos`)
}

export function enviarDocumento(
  http: HttpClient,
  id: number,
  arquivo: File,
  tipo: TipoDocumento,
  extra: { descricao?: string; ucId?: number } = {},
) {
  const dados = new FormData()
  dados.append('arquivo', arquivo)
  dados.append('tipo', tipo)
  if (extra.descricao?.trim()) dados.append('descricao', extra.descricao.trim())
  if (extra.ucId) dados.append('ucId', String(extra.ucId))
  return http.request<DocumentoAssociado>('POST', `/v1/associados/${id}/documentos`, {
    body: dados,
  })
}

export function removerDocumento(http: HttpClient, id: number, documento: DocumentoAssociado) {
  return http.request<void>('POST', `/v1/associados/${id}/documentos/${documento.id}/remocao`, {
    body: { versao: documento.versao },
  })
}

/** Endereço do conteúdo (mesma origem, com a sessão); `download` pede o anexo em vez da exibição. */
/** Marca ou desmarca o documento como visível ao cliente no app/portal (entra no histórico do associado). */
export function definirVisibilidadeCliente(
  http: HttpClient,
  id: number,
  documento: DocumentoAssociado,
  visivel: boolean,
) {
  return http.request<void>(
    'PUT',
    `/v1/associados/${id}/documentos/${documento.id}/visibilidade-cliente`,
    {
      body: { visivel },
    },
  )
}

export function enderecoConteudo(id: number, documento: DocumentoAssociado, download = false) {
  return `/api/v1/associados/${id}/documentos/${documento.id}/conteudo${download ? '?download=true' : ''}`
}

/** "290 KB" ou "1,2 MB". */
export function tamanhoLegivel(bytes: number): string {
  if (bytes >= 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`
  }
  return `${Math.max(1, Math.round(bytes / 1024)).toLocaleString('pt-BR')} KB`
}
