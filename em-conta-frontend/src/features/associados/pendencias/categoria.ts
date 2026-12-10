import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import arquivo14 from '@/shared/assets/figma/arquivo-14-texto.svg'
import casaRaio from '@/shared/assets/figma/casa-raio-24-texto.svg'
import identidade14 from '@/shared/assets/figma/identidade-14-destaque-forte.svg'
import telefone14 from '@/shared/assets/figma/telefone-14-destaque-forte.svg'

import type { CategoriaPendencia } from './pendencias-api'

/** Selo de categoria ("CategoriaPendencia" do protótipo, lido pelo MCP figma) e o valor na URL. */
export const CATEGORIAS: Record<
  CategoriaPendencia,
  { rotulo: string; tom: 'neutro' | 'destaque' | 'erro'; icone: string; slug: string }
> = {
  DOCUMENTACAO: { rotulo: 'Documentação', tom: 'neutro', icone: arquivo14, slug: 'documentacao' },
  CADASTRO: { rotulo: 'Cadastro', tom: 'destaque', icone: identidade14, slug: 'cadastro' },
  CONTATO: { rotulo: 'Contato', tom: 'destaque', icone: telefone14, slug: 'contato' },
  UC: { rotulo: 'Unidade consumidora', tom: 'neutro', icone: casaRaio, slug: 'uc' },
  DUPLICIDADE: { rotulo: 'Duplicidade', tom: 'erro', icone: alerta14, slug: 'duplicidade' },
  FINANCEIRO: { rotulo: 'Financeiro', tom: 'erro', icone: alerta14, slug: 'financeiro' },
  RATEIO: { rotulo: 'Rateio', tom: 'destaque', icone: casaRaio, slug: 'rateio' },
}

export function categoriaDoSlug(slug: string): CategoriaPendencia | '' {
  const achada = (Object.keys(CATEGORIAS) as CategoriaPendencia[]).find(
    (c) => CATEGORIAS[c].slug === slug,
  )
  return achada ?? ''
}
