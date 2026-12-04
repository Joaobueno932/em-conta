import automatica14 from '@/shared/assets/figma/raio-14-texto2.svg'
import importacao14 from '@/shared/assets/figma/upload-14-alerta.svg'
import integracao14 from '@/shared/assets/figma/link-14-info.svg'
import manual14 from '@/shared/assets/figma/usuario-14-destaque-forte.svg'

import type { AcaoHistorico, CategoriaHistorico, OrigemHistorico } from './historico-tipos'

/** Rótulos do histórico (HA-01, OV-H01, lidos pelo MCP figma) e o valor de cada um na URL. */
export const CATEGORIAS_HISTORICO: Record<CategoriaHistorico, { rotulo: string; slug: string }> = {
  CADASTRO: { rotulo: 'Cadastro', slug: 'cadastro' },
  CONTATOS: { rotulo: 'Contatos', slug: 'contatos' },
  UCS: { rotulo: 'Unidades consumidoras', slug: 'ucs' },
  CONTRATOS: { rotulo: 'Contratos', slug: 'contratos' },
  DOCUMENTOS: { rotulo: 'Documentos', slug: 'documentos' },
}

export const ACOES_HISTORICO: Record<AcaoHistorico, { rotulo: string; slug: string }> = {
  CRIACAO: { rotulo: 'Criação', slug: 'criacao' },
  ALTERACAO: { rotulo: 'Alteração', slug: 'alteracao' },
  SUBSTITUICAO: { rotulo: 'Substituição', slug: 'substituicao' },
  RESOLUCAO: { rotulo: 'Resolução', slug: 'resolucao' },
  MUDANCA_SITUACAO: { rotulo: 'Mudança de situação', slug: 'mudanca-situacao' },
}

/** Selo "Origem": fundo, cor do texto e ícone de 13,92 px de cada origem. */
export const ORIGENS_HISTORICO: Record<
  OrigemHistorico,
  { rotulo: string; slug: string; icone: string; tom: 'destaque' | 'neutro' | 'info' | 'alerta' }
> = {
  MANUAL: { rotulo: 'Manual', slug: 'manual', icone: manual14, tom: 'destaque' },
  AUTOMATICA: { rotulo: 'Automática', slug: 'automatica', icone: automatica14, tom: 'neutro' },
  INTEGRACAO: { rotulo: 'Integração', slug: 'integracao', icone: integracao14, tom: 'info' },
  IMPORTACAO: { rotulo: 'Importação', slug: 'importacao', icone: importacao14, tom: 'alerta' },
}

export function chaveDoSlug<T extends string>(
  mapa: Record<T, { slug: string }>,
  slug: string,
): T | '' {
  return (Object.keys(mapa) as T[]).find((chave) => mapa[chave].slug === slug) ?? ''
}

export const opcoesDe = <T extends string>(mapa: Record<T, { rotulo: string }>) =>
  (Object.keys(mapa) as T[]).map((valor) => ({ valor, rotulo: mapa[valor].rotulo }))

const CONECTIVOS = new Set(['de', 'da', 'do', 'das', 'dos', 'e'])

/**
 * Iniciais dos avatares: as das duas primeiras palavras, sem conectivos ("Prefeitura de Maracaju"
 * → "PM"); com uma palavra só, as duas primeiras letras ("Sistema" → "SI").
 */
export function iniciais(nome: string): string {
  const palavras = nome.split(/\s+/).filter((p) => p && !CONECTIVOS.has(p.toLowerCase()))
  const texto =
    palavras.length > 1 ? `${palavras[0]![0]}${palavras[1]![0]}` : (palavras[0] ?? '').slice(0, 2)
  return texto.toUpperCase()
}
