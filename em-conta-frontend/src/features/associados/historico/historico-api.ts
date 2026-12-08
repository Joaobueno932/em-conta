import type { components } from '@/shared/api/contract/schema'
import type { HttpClient } from '@/shared/api/http-client'

import { ROTULO_ACAO, ROTULO_CATEGORIA, rotuloCampo } from '../associados-api'
import type {
  AcaoHistorico,
  CategoriaHistorico,
  FiltroHistorico,
  RegistroHistorico,
} from './historico-tipos'

/**
 * Histórico de alterações entre associados (GET /api/v1/historico e /historico/{id}) no formato da
 * tela (historico-tipos.ts). Hoje todos os registros são manuais e vêm do cadastro, dos contatos, das
 * UCs e dos documentos; contratos, origens automáticas, substituição, resolução e mudança de situação
 * chegam com os módulos de contratos e pendências. Remoções entram como alteração.
 */
type RegistroApi = components['schemas']['RegistroHistoricoGeral']
type AcaoApi = RegistroApi['acao']
type CategoriaApi = RegistroApi['categoria']

export interface PaginaHistorico {
  itens: RegistroHistorico[]
  pagina: number
  tamanho: number
  totalItens: number
  totalPaginas: number
}

export const chavesHistoricoGeral = {
  todos: ['historico-geral'] as const,
  lista: (filtro: FiltroHistorico) => ['historico-geral', 'lista', filtro] as const,
  detalhe: (id: number) => ['historico-geral', 'detalhe', id] as const,
}

const CRIACOES: AcaoApi[] = [
  'ASSOCIADO_CADASTRADO',
  'CONTATO_ADICIONADO',
  'UC_CADASTRADA',
  'DOCUMENTO_ENVIADO',
]
const ALTERACOES: AcaoApi[] = [
  'ASSOCIADO_ALTERADO',
  'CONTATO_ALTERADO',
  'CONTATO_REMOVIDO',
  'UC_ALTERADA',
  'DOCUMENTO_REMOVIDO',
  'DOCUMENTO_VISIBILIDADE_CLIENTE',
]
const CATEGORIA_DA_API: Record<CategoriaApi, CategoriaHistorico> = {
  CADASTRO: 'CADASTRO',
  CONTATOS: 'CONTATOS',
  UNIDADES_CONSUMIDORAS: 'UCS',
  DOCUMENTOS: 'DOCUMENTOS',
}
const CATEGORIA_PARA_API: Partial<Record<CategoriaHistorico, CategoriaApi>> = {
  CADASTRO: 'CADASTRO',
  CONTATOS: 'CONTATOS',
  UCS: 'UNIDADES_CONSUMIDORAS',
  DOCUMENTOS: 'DOCUMENTOS',
}

const doisDigitos = (n: number) => String(n).padStart(2, '0')

/** "AAAA-MM-DD" de hoje, no fuso do navegador. */
export function hojeLocal(): string {
  const d = new Date()
  return `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}-${doisDigitos(d.getDate())}`
}

/** Período padrão da tela: os últimos 30 dias, até hoje. */
export function periodoPadrao(): { de: string; ate: string } {
  const inicio = new Date()
  inicio.setDate(inicio.getDate() - 29)
  const de = `${inicio.getFullYear()}-${doisDigitos(inicio.getMonth() + 1)}-${doisDigitos(inicio.getDate())}`
  return { de, ate: hojeLocal() }
}

/** Início do dia local em instante UTC (o fim do período é o início do dia seguinte). */
function inicioDoDia(data: string, diasDepois = 0): string {
  const [ano, mes, dia] = data.split('-').map(Number)
  return new Date(ano ?? 0, (mes ?? 1) - 1, (dia ?? 1) + diasDepois).toISOString()
}

function quandoLocal(instante: string): string {
  const d = new Date(instante)
  return `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}-${doisDigitos(d.getDate())}T${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
}

function titulo(r: RegistroApi): string {
  const [unica] = r.alteracoes
  if (r.acao === 'ASSOCIADO_ALTERADO' && r.alteracoes.length === 1 && unica) {
    return `${rotuloCampo(unica.campo)} alterado`
  }
  return ROTULO_ACAO[r.acao]
}

/** Registro da API no formato da tela. Valores nulos dos dois lados: o campo mudou, sem exibir valor. */
export function registroDaApi(r: RegistroApi): RegistroHistorico {
  const criacao = CRIACOES.includes(r.acao)
  const valor = (texto: string | null | undefined) => texto ?? '—'
  return {
    id: r.id,
    evento: r.evento,
    em: quandoLocal(r.ocorridoEm),
    associado: r.associado.nome,
    tipo: r.associado.tipo,
    titulo: titulo(r),
    complemento: r.referencia ?? ROTULO_CATEGORIA[r.categoria],
    categoria: CATEGORIA_DA_API[r.categoria],
    autor: r.autor.nome,
    origem: 'MANUAL',
    acao: criacao ? 'CRIACAO' : 'ALTERACAO',
    pendencia: null,
    detalhe: {
      registroAfetado: r.referencia ?? 'Cadastro do associado',
      ...(criacao
        ? {
            dadosIniciais: r.alteracoes.map((a) => ({
              rotulo: rotuloCampo(a.campo),
              valor: a.depois ?? 'informado (valor não exibido)',
            })),
          }
        : {
            campos: r.alteracoes.map((a) => {
              // A API manda null (não undefined) para valor vazio ou não exibido.
              const oculto = a.antes == null && a.depois == null
              return {
                campo: rotuloCampo(a.campo),
                antes: oculto ? 'não exibido' : valor(a.antes),
                depois: oculto ? 'não exibido' : valor(a.depois),
                alterado: true,
              }
            }),
          }),
    },
  }
}

const VAZIA = (filtro: FiltroHistorico): PaginaHistorico => ({
  itens: [],
  pagina: filtro.pagina,
  tamanho: filtro.tamanho,
  totalItens: 0,
  totalPaginas: 0,
})

function acoesDoFiltro(acao: AcaoHistorico | ''): AcaoApi[] | null {
  if (!acao) return []
  if (acao === 'CRIACAO') return CRIACOES
  if (acao === 'ALTERACAO') return ALTERACOES
  return null
}

export async function consultarHistoricoGeral(
  http: HttpClient,
  filtro: FiltroHistorico,
): Promise<PaginaHistorico> {
  const acoes = acoesDoFiltro(filtro.acao)
  const categoria = filtro.categoria ? CATEGORIA_PARA_API[filtro.categoria] : undefined
  // Sem registros possíveis ainda (contratos, origens automáticas, outras ações): página vazia.
  if (
    acoes === null ||
    (filtro.categoria && !categoria) ||
    (filtro.origem && filtro.origem !== 'MANUAL')
  ) {
    return VAZIA(filtro)
  }
  const params = new URLSearchParams({
    pagina: String(filtro.pagina),
    tamanho: String(filtro.tamanho),
    ordem: filtro.ordem === 'em' ? 'ANTIGOS' : 'RECENTES',
  })
  if (filtro.busca.trim()) params.set('busca', filtro.busca.trim())
  if (categoria) params.set('categoria', categoria)
  acoes.forEach((a) => params.append('acao', a))
  if (filtro.associado) params.set('associadoId', filtro.associado)
  if (filtro.autor) params.set('autorId', filtro.autor)
  if (filtro.de) params.set('desde', inicioDoDia(filtro.de))
  if (filtro.ate) params.set('ate', inicioDoDia(filtro.ate, 1))
  const pagina = await http.get<components['schemas']['PaginaHistoricoGeral']>(
    `/v1/historico?${params}`,
  )
  return { ...pagina, itens: pagina.itens.map(registroDaApi) }
}

export async function obterRegistroHistorico(http: HttpClient, id: number) {
  return registroDaApi(await http.get<RegistroApi>(`/v1/historico/${id}`))
}
