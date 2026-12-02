import { agoraDemo } from '@/features/associados/simulacao.mock'
import { faturasDemo, vincularCobranca } from '@/features/financeiro/faturas/faturas.mock'

import {
  associadoCobranca,
  cobrancasDemo,
  concluirEmissao,
  emitirCobranca,
  falharEmissao,
  reenviarEmissao,
  vencimentoSugerido,
  type Cobranca,
} from './cobrancas.mock'

/**
 * Gerar cobrança em lote (GL-01 a GL-06), sem endpoint (docs/lacunas-backend.md). As UCs são as dez
 * do quadro; a aptidão é conferida item a item (RN-FAT-03) e cada item vira uma cobrança própria no
 * mock de Cobranças. Uma UC que já tem cobrança na competência fica fora, para não duplicar.
 */
export interface UcLote {
  uc: string
  associado: string
  usina: string
  responsavel: string
  valor: number
  /** Impeditivo da conferência (fica fora do lote até ser corrigido). */
  impeditivo?: string
  /** Informação incompleta que não impede a emissão. */
  alerta?: string
  /** Sem endereço do pagador: o sistema externo recusa a emissão (GL-04, GL-06). */
  semEndereco?: boolean
}

export const UCS_LOTE: UcLote[] = [
  {
    uc: '6***7710',
    associado: 'Patrícia Gomes Lima',
    usina: 'Sol Nascente',
    responsavel: 'Pedro Costa',
    valor: 196.3,
  },
  {
    uc: '6***3301',
    associado: 'Maria Eduarda Lopes',
    usina: 'Sol Nascente',
    responsavel: 'Pedro Costa',
    valor: 188.1,
    alerta: 'E-mail não informado — não impede a emissão',
  },
  {
    uc: '6***2190',
    associado: 'Rafael Augusto Lima',
    usina: 'Vale Verde',
    responsavel: 'Pedro Costa',
    valor: 102.4,
  },
  {
    uc: '6***2210',
    associado: 'Rafael Augusto Lima',
    usina: 'Vale Verde',
    responsavel: 'Pedro Costa',
    valor: 84,
  },
  {
    uc: '6***4471',
    associado: 'Fernanda Oliveira Costa',
    usina: 'Serra Solar',
    responsavel: 'Pedro Costa',
    valor: 318.75,
  },
  {
    uc: '6***5530',
    associado: 'Fábio Henrique Matos',
    usina: 'Boa Energia',
    responsavel: 'Ana Lima',
    valor: 214.6,
  },
  {
    uc: '6***9021',
    associado: 'Fábio Henrique Matos',
    usina: 'Boa Energia',
    responsavel: 'Ana Lima',
    valor: 0,
    impeditivo: 'Desconto da UC não definido',
  },
  {
    uc: '6***6618',
    associado: 'Lucas Andrade Pires',
    usina: 'Serra Solar',
    responsavel: 'João Silva',
    valor: 241.7,
    alerta: 'Pendência cadastral “Endereço incompleto” — não impede',
    semEndereco: true,
  },
  {
    uc: '6***7342',
    associado: 'Renata Cardoso Silva',
    usina: 'Vale Verde',
    responsavel: 'João Silva',
    valor: 201.15,
  },
  {
    uc: '6***8124',
    associado: 'Gustavo Ferreira Lima',
    usina: 'Boa Energia',
    responsavel: 'Ana Lima',
    valor: 196.5,
    impeditivo: 'Compensação não registrada na fatura 09/2026',
  },
]
/** O quadro (GL-01) traz as oito primeiras marcadas. */
export const MARCADAS_PADRAO = UCS_LOTE.slice(0, 8).map((u) => u.uc)

export type Aptidao = 'APTA' | 'ALERTA' | 'IMPEDITIVA' | 'EMITIDA'
export interface ItemConferido extends UcLote {
  aptidao: Aptidao
  motivo: string
  existente?: Cobranca
}

/** GL-02: aptidão individual. Já emitida vem antes dos impeditivos (não há o que corrigir). */
export function conferir(ucs: string[], competencia: string): ItemConferido[] {
  return UCS_LOTE.filter((u) => ucs.includes(u.uc)).map((u) => {
    const existente = cobrancasDemo().find(
      (c) => c.competencia === competencia && c.ucs.some((x) => x.uc === u.uc),
    )
    if (existente)
      return {
        ...u,
        aptidao: 'EMITIDA',
        motivo: `${existente.codigo} já existe para ${competencia} — não será duplicada`,
        existente,
      }
    if (u.impeditivo)
      return {
        ...u,
        aptidao: 'IMPEDITIVA',
        motivo: u.impeditivo.replace('09/2026', competencia),
      }
    if (u.alerta) return { ...u, aptidao: 'ALERTA', motivo: u.alerta }
    return { ...u, aptidao: 'APTA', motivo: '—' }
  })
}

export interface ItemLote {
  uc: string
  associado: string
  idCobranca: number
  codigo: string
  resultado: 'EMITIDA' | 'REPROCESSADA' | 'TEMPO' | 'ENDERECO'
}
export interface Lote {
  codigo: string
  iniciado: string
  itens: ItemLote[]
}

let numeroLote = 19

/**
 * GL-03 "Gerar lote": uma cobrança por item apto. Na demonstração, a UC 6***5530 tem o tempo
 * esgotado na primeira tentativa e a sem endereço do pagador é recusada (GL-04).
 */
export function gerarLote(itens: ItemConferido[], competencia: string): Lote {
  const resultado: ItemLote[] = []
  for (const item of itens.filter((i) => i.aptidao === 'APTA' || i.aptidao === 'ALERTA')) {
    const cadastro = associadoCobranca(item.associado)
    if (!cadastro) continue
    const uc = cadastro.ucs.find((u) => u.uc === item.uc) ?? { nome: 'Residência', uc: item.uc }
    const fatura = faturasDemo().find((f) => f.uc === item.uc && f.competencia === competencia)
    const vencimento = vencimentoSugerido(competencia, cadastro.diaVencimento)
    const c = emitirCobranca({
      associado: cadastro,
      ucs: [uc],
      competencia,
      valor: item.valor,
      faturaOrigem: fatura?.codigo ?? null,
      vencimento,
    })
    if (fatura && fatura.semCobranca === 'APTA') vincularCobranca(fatura.id, c.codigo)
    const tempo = item.uc === '6***5530'
    if (item.semEndereco || tempo) falharEmissao(c.id)
    else concluirEmissao(c.id, vencimento)
    resultado.push({
      uc: item.uc,
      associado: item.associado,
      idCobranca: c.id,
      codigo: c.codigo,
      resultado: item.semEndereco ? 'ENDERECO' : tempo ? 'TEMPO' : 'EMITIDA',
    })
  }
  return {
    codigo: `LOT-2026-10-${String(numeroLote++).padStart(3, '0')}`,
    iniciado: agoraDemo().slice(11, 16),
    itens: resultado,
  }
}

/** GL-05 → GL-06: reenvia só as falhas, com o mesmo identificador; o endereço ausente continua. */
export function reprocessarFalhas(lote: Lote, competencia: string): Lote {
  return {
    ...lote,
    itens: lote.itens.map((i) => {
      if (i.resultado !== 'TEMPO' && i.resultado !== 'ENDERECO') return i
      reenviarEmissao(i.idCobranca)
      if (i.resultado === 'ENDERECO') {
        falharEmissao(i.idCobranca)
        return i
      }
      const cadastro = associadoCobranca(i.associado)
      concluirEmissao(i.idCobranca, vencimentoSugerido(competencia, cadastro?.diaVencimento ?? 10))
      return { ...i, resultado: 'REPROCESSADA' }
    }),
  }
}
