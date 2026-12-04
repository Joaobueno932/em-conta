import type { RouteLocationRaw } from 'vue-router'

/**
 * Modelo de exibição do Histórico de alterações (HA-01 a HA-08, DT-01 a DT-11): a tabela e o painel
 * de detalhes leem este formato, montado a partir de GET /api/v1/historico (historico-api.ts).
 */
export type CategoriaHistorico = 'CADASTRO' | 'CONTATOS' | 'UCS' | 'CONTRATOS' | 'DOCUMENTOS'
export type OrigemHistorico = 'MANUAL' | 'AUTOMATICA' | 'INTEGRACAO' | 'IMPORTACAO'
export type AcaoHistorico =
  'CRIACAO' | 'ALTERACAO' | 'SUBSTITUICAO' | 'RESOLUCAO' | 'MUDANCA_SITUACAO'

export interface CampoAlterado {
  campo: string
  antes: string
  depois: string
  alterado: boolean
}

export interface ReferenciaHistorico {
  icone: 'ARQUIVO' | 'LINK' | 'USUARIO' | 'HISTORICO' | 'UPLOAD'
  texto: string
  /** Link à direita: `evento` abre outro registro no mesmo painel; `para`, outra tela. */
  link?: { rotulo: string; para?: RouteLocationRaw; evento?: string }
}

export interface DetalheAlteracao {
  registroAfetado: string
  /** Autor como aparece no painel, quando difere da lista ("Sistema (regra de ativação)"). */
  autor?: string
  /** Ação como aparece no painel, quando difere do tipo filtrável ("Criação de pendência"). */
  acao?: string
  campos?: CampoAlterado[]
  dadosIniciais?: { rotulo: string; valor: string }[]
  motivo?: string
  referencia?: ReferenciaHistorico
  aviso?: { tom: 'alerta' | 'info'; texto: string }
}

export interface RegistroHistorico {
  id: number
  /** "EVT-000123". */
  evento: string
  /** "2026-10-19T08:42", na hora local. */
  em: string
  associado: string
  /** Iniciais do avatar, quando não são as das duas primeiras palavras do nome. */
  iniciais?: string
  tipo: 'PF' | 'PJ'
  titulo: string
  complemento: string
  categoria: CategoriaHistorico
  autor: string
  origem: OrigemHistorico
  acao: AcaoHistorico
  /** Pendência cadastral ligada ao registro (o "Ver detalhes" das resolvidas destaca estes). */
  pendencia: number | null
  detalhe?: DetalheAlteracao
}

export interface FiltroHistorico {
  busca: string
  categoria: CategoriaHistorico | ''
  /** Id do associado; vazio = todos. */
  associado: string
  /** Id do usuário; vazio = todos. */
  autor: string
  acao: AcaoHistorico | ''
  origem: OrigemHistorico | ''
  /** Período, datas ISO inclusivas (dia local). */
  de: string
  ate: string
  /** Coluna da ordenação; com "-" na frente, decrescente. Vazio: mais recentes primeiro. */
  ordem: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_PAGINA_HISTORICO = [9, 18, 36] as const
