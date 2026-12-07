import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

import { dataTela } from './cobrancas-api'

/**
 * Links de pagamento (LK, LD e a renegociação) lidos da API (/links, M12). Só Pix: o cartão existe na Solução 360
 * mas está fora do escopo atual. A situação do link (ativo, expirado, falha) é independente do pagamento, que é
 * consultado na Solução 360 ao abrir o detalhe. As cobranças de origem não mudam ao criar ou pagar o link — a
 * política de baixa ainda não foi definida — e os links não entram nos indicadores de Cobranças.
 */
type LinkApi = components['schemas']['LinkPagamento']

export type SituacaoLink = LinkApi['situacao']
export type Finalidade = LinkApi['finalidade']
export type MeioLink = 'Pix'

export interface PassoLink {
  titulo: string
  detalhe: string
  estado: 'CONCLUIDO' | 'PENDENTE' | 'FALHA'
}

export interface Link {
  id: number
  codigo: string
  nome: string
  associado: string
  associadoId: number
  finalidade: Finalidade
  meio: MeioLink
  criado: string
  vencimento: string
  situacao: SituacaoLink
  pago: boolean
  valor: number
  descricao: string
  /** Códigos das cobranças renegociadas. */
  origem: string | null
  pixCopiaCola: string | null
  idExterno: string | null
  criadoPor: string
  falha: string | null
  historico: PassoLink[]
}

function deApi(l: LinkApi): Link {
  const criado = dataTela(l.criadoEm)
  const tipo = l.finalidade === 'RENEGOCIACAO' ? 'Renegociação' : 'Cobrança avulsa'
  const historico: PassoLink[] = [
    {
      titulo: `${tipo} criada no Em Conta`,
      detalhe: `${criado} · ${l.criadoPor}`,
      estado: 'CONCLUIDO',
    },
    l.situacao === 'FALHA'
      ? { titulo: 'Solução 360 recusou o link', detalhe: l.falhaMotivo ?? '', estado: 'FALHA' }
      : { titulo: 'Pix retornado pela Solução 360', detalhe: criado, estado: 'CONCLUIDO' },
    l.pago
      ? { titulo: 'Pagamento confirmado', detalhe: 'Solução 360', estado: 'CONCLUIDO' }
      : {
          titulo: 'Confirmação de pagamento',
          detalhe: 'consultada na Solução 360',
          estado: 'PENDENTE',
        },
  ]
  return {
    id: l.id,
    codigo: l.codigo,
    nome: `${tipo} — ${l.associadoNome.split(' ')[0]}`,
    associado: l.associadoNome,
    associadoId: l.associadoId,
    finalidade: l.finalidade,
    meio: 'Pix',
    criado,
    vencimento: dataTela(l.validoAte),
    situacao: l.situacao,
    pago: l.pago,
    valor: Number(l.valor),
    descricao: l.descricao,
    origem: l.cobrancasOrigem ?? null,
    pixCopiaCola: l.pixCopiaCola ?? null,
    idExterno: l.idExterno ?? null,
    criadoPor: l.criadoPor,
    falha: l.falhaMotivo ?? null,
    historico,
  }
}

export interface FiltroLinks {
  busca: string
  situacao: SituacaoLink[]
  pagamento: ('PAGO' | 'NAO_CONFIRMADO')[]
  finalidade: Finalidade[]
  pagina: number
  tamanho: number
}

export interface ResumoLinks {
  ativos: number
  aguardando: number
  pagos: number
}

export interface PaginaLinks {
  itens: Link[]
  totalItens: number
  totalPaginas: number
  total: number
  resumo: ResumoLinks
}

/** A API filtra por busca e finalidade única; o resto (até 500 links) é filtrado aqui. */
export async function listarLinks(http: HttpClient, f: FiltroLinks): Promise<PaginaLinks> {
  const params = new URLSearchParams()
  if (f.busca.trim()) params.set('busca', f.busca.trim())
  if (f.finalidade.length === 1) params.set('finalidade', f.finalidade[0]!)
  const todos = (await http.get<LinkApi[]>(`/v1/links?${params}`)).map(deApi)
  const lista = todos.filter(
    (l) =>
      (!f.situacao.length || f.situacao.includes(l.situacao)) &&
      (!f.pagamento.length || f.pagamento.includes(l.pago ? 'PAGO' : 'NAO_CONFIRMADO')) &&
      (!f.finalidade.length || f.finalidade.includes(l.finalidade)),
  )
  const ativos = todos.filter((l) => l.situacao === 'ATIVO')
  const inicio = f.pagina * f.tamanho
  return {
    itens: lista.slice(inicio, inicio + f.tamanho),
    totalItens: lista.length,
    totalPaginas: Math.ceil(lista.length / f.tamanho),
    total: todos.length,
    resumo: {
      ativos: ativos.length,
      aguardando: ativos.filter((l) => !l.pago).reduce((s, l) => s + l.valor, 0),
      pagos: todos.filter((l) => l.pago).reduce((s, l) => s + l.valor, 0),
    },
  }
}

export async function obterLink(http: HttpClient, id: number): Promise<Link> {
  return deApi(await http.get<LinkApi>(`/v1/links/${id}`))
}

/** Prazo em dias úteis a partir de hoje (sábados e domingos não contam), em aaaa-mm-dd. */
export function vencimentoEmDiasUteis(dias: number, hoje = new Date()) {
  const data = new Date(hoje.getFullYear(), hoje.getMonth(), hoje.getDate())
  for (let n = 0; n < dias;) {
    data.setDate(data.getDate() + 1)
    if (data.getDay() % 6) n++
  }
  const mm = String(data.getMonth() + 1).padStart(2, '0')
  const dd = String(data.getDate()).padStart(2, '0')
  return `${data.getFullYear()}-${mm}-${dd}`
}

export interface NovoLink {
  associadoId: number
  finalidade: Finalidade
  valor: number
  descricao: string
  /** aaaa-mm-dd */
  validoAte: string
  cobrancaIds?: number[]
}

export async function criarLink(http: HttpClient, n: NovoLink): Promise<Link> {
  return deApi(await http.request<LinkApi>('POST', '/v1/links', { body: n }))
}

export const chavesLinks = {
  todas: ['links'] as const,
  lista: (f: FiltroLinks) => ['links', 'lista', f] as const,
  detalhe: (id: number) => ['links', 'detalhe', id] as const,
}
