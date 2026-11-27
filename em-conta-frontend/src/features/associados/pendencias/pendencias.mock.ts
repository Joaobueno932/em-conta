/**
 * Pendências cadastrais de demonstração (prancha "⚠️ Associados — Pendências cadastrais", PC-01 a
 * PC-11). O backend ainda não identifica nem guarda pendências: esta é a fonte das telas até o
 * endpoint existir (docs/lacunas-backend.md). As linhas visíveis nos quadros vêm do protótipo, na
 * mesma ordem; as demais completam os totais (24 em aberto de 18 associados, 12 de documentação,
 * 3 de UC e 31 resolvidas) com cadastros ilustrativos.
 */
import { HOJE_DEMO, normalizar, paginar, responder, type Pagina } from '../simulacao.mock'

export type CategoriaPendencia = 'DOCUMENTACAO' | 'CADASTRO' | 'CONTATO' | 'UC' | 'DUPLICIDADE'
export type AbaPendencias = 'abertas' | 'resolvidas'

export interface Pendencia {
  id: number
  associado: string
  tipo: 'PF' | 'PJ'
  descricao: string
  categoria: CategoriaPendencia
  responsavel: string
  identificadaEm: string
  resolvidaEm: string | null
  resolvidaPor: string | null
}

export interface FiltroPendencias {
  aba: AbaPendencias
  busca: string
  categoria: CategoriaPendencia | ''
  responsavel: string
  associado: string
  /** Período de identificação, datas ISO inclusivas; vazio não limita. */
  de: string
  ate: string
  /** Coluna da ordenação; com "-" na frente, decrescente. Vazio mantém a ordem dos quadros. */
  ordem: string
  pagina: number
  tamanho: number
}

export interface ContagensPendencias {
  abertas: number
  associados: number
  documentos: number
  ucs: number
}

export const TAMANHOS_PAGINA_PENDENCIAS = [8, 16, 32] as const

type Linha = Omit<Pendencia, 'id' | 'resolvidaEm' | 'resolvidaPor'>
const p = (
  associado: string,
  tipo: 'PF' | 'PJ',
  descricao: string,
  categoria: CategoriaPendencia,
  responsavel: string,
  identificadaEm: string,
): Linha => ({ associado, tipo, descricao, categoria, responsavel, identificadaEm })

// Em aberto, na ordem dos quadros PC-01, PC-03, PC-04 e PC-08.
const ABERTAS: Linha[] = [
  p(
    'João Pedro Almeida',
    'PF',
    'Documento de identificação ausente',
    'DOCUMENTACAO',
    'Pedro Costa',
    '2026-10-19',
  ),
  p(
    'Lucas Henrique Santos',
    'PF',
    'Endereço incompleto',
    'CADASTRO',
    'Carlos Mendes',
    '2026-10-18',
  ),
  p(
    'Fernanda Oliveira Costa',
    'PF',
    'Documento ilegível',
    'DOCUMENTACAO',
    'Ana Lima',
    '2026-10-18',
  ),
  p(
    'Maria Eduarda Lopes',
    'PF',
    'Telefone não informado',
    'CONTATO',
    'Mariana Alves',
    '2026-10-17',
  ),
  p('Rafael Augusto Lima', 'PF', 'Dados da UC incompletos', 'UC', 'João Silva', '2026-10-17'),
  p(
    'Beatriz Souza Martins',
    'PF',
    'CPF em conflito com outro cadastro',
    'DUPLICIDADE',
    'Maria Souza',
    '2026-10-16',
  ),
  p(
    'Ana Paula Figueiredo',
    'PF',
    'Comprovante de endereço pendente',
    'DOCUMENTACAO',
    'Pedro Costa',
    '2026-10-16',
  ),
  p('Carlos Eduardo Ribeiro', 'PF', 'E-mail não informado', 'CONTATO', 'João Silva', '2026-10-15'),
  p(
    'Roberto Nunes Teixeira',
    'PF',
    'E-mail e telefone não informados',
    'CONTATO',
    'Pedro Costa',
    '2026-10-15',
  ),
  p(
    'Agropecuária Aurora',
    'PJ',
    'Comprovante de endereço da sede',
    'DOCUMENTACAO',
    'Pedro Costa',
    '2026-10-15',
  ),
  p(
    'Agropecuária Aurora',
    'PJ',
    'Contrato social atualizado',
    'DOCUMENTACAO',
    'Pedro Costa',
    '2026-10-15',
  ),
  p(
    'Prefeitura de Bela Vista',
    'PJ',
    'Procuração do representante legal',
    'DOCUMENTACAO',
    'João Silva',
    '2026-10-14',
  ),
  p(
    'Gustavo Ferreira Lima',
    'PF',
    'Distribuidora da UC não informada',
    'UC',
    'Ana Lima',
    '2026-10-14',
  ),
  p(
    'Supermercado Central',
    'PJ',
    'Conta de energia atualizada da UC 4',
    'DOCUMENTACAO',
    'Carlos Mendes',
    '2026-10-13',
  ),
  p(
    'Cooperativa Rio Verde',
    'PJ',
    'Documento do representante ilegível',
    'DOCUMENTACAO',
    'João Silva',
    '2026-10-12',
  ),
  p('Laticínios Bom Gosto', 'PJ', 'Endereço da UC incompleto', 'UC', 'Maria Souza', '2026-10-11'),
  p(
    'Associado ilustrativo P1',
    'PF',
    'Documento de identificação ausente',
    'DOCUMENTACAO',
    'Ana Lima',
    '2026-10-10',
  ),
  p(
    'Associado ilustrativo P1',
    'PF',
    'Telefone não informado',
    'CONTATO',
    'Ana Lima',
    '2026-10-10',
  ),
  p(
    'Associado ilustrativo P2',
    'PJ',
    'Contrato social atualizado',
    'DOCUMENTACAO',
    'João Silva',
    '2026-10-09',
  ),
  p(
    'Associado ilustrativo P2',
    'PJ',
    'Endereço incompleto',
    'CADASTRO',
    'João Silva',
    '2026-10-09',
  ),
  p(
    'Associado ilustrativo P3',
    'PF',
    'Comprovante de endereço pendente',
    'DOCUMENTACAO',
    'Pedro Costa',
    '2026-10-08',
  ),
  p(
    'Associado ilustrativo P3',
    'PF',
    'E-mail não informado',
    'CONTATO',
    'Pedro Costa',
    '2026-10-08',
  ),
  p(
    'Cooperativa Rio Verde',
    'PJ',
    'Estatuto social pendente',
    'DOCUMENTACAO',
    'João Silva',
    '2026-10-07',
  ),
  p(
    'Laticínios Bom Gosto',
    'PJ',
    'Telefone do responsável não informado',
    'CONTATO',
    'Maria Souza',
    '2026-10-07',
  ),
]

type Resolvida = Linha & { resolvidaEm: string; resolvidaPor: string }
const r = (l: Linha, resolvidaEm: string, resolvidaPor: string): Resolvida => ({
  ...l,
  resolvidaEm,
  resolvidaPor,
})

// Resolvidas, na ordem do quadro PC-02; as seguintes completam as 31.
function resolvidasBase(): Resolvida[] {
  const lista: Resolvida[] = [
    r(
      p(
        'Juliana Martins Rocha',
        'PF',
        'Comprovante de endereço pendente',
        'DOCUMENTACAO',
        'Pedro Costa',
        '2026-10-10',
      ),
      '2026-10-14',
      'Pedro Costa',
    ),
    r(
      p(
        'Carlos Eduardo Ramos',
        'PF',
        'Telefone inválido',
        'CONTATO',
        'Mariana Alves',
        '2026-10-09',
      ),
      '2026-10-12',
      'Mariana Alves',
    ),
    r(
      p(
        'Ana Paula Figueiredo',
        'PF',
        'Documento de identificação ilegível',
        'DOCUMENTACAO',
        'Ana Lima',
        '2026-10-05',
      ),
      '2026-10-11',
      'Ana Lima',
    ),
    r(
      p(
        'Fábio Henrique Matos',
        'PF',
        'Dados da UC incompletos',
        'UC',
        'Mariana Alves',
        '2026-10-04',
      ),
      '2026-10-09',
      'Mariana Alves',
    ),
    r(
      p('Patrícia Gomes Lima', 'PF', 'E-mail não informado', 'CONTATO', 'João Silva', '2026-10-03'),
      '2026-10-08',
      'João Silva',
    ),
    r(
      p(
        'Renata Cardoso Silva',
        'PF',
        'Endereço incompleto',
        'CADASTRO',
        'Maria Souza',
        '2026-10-02',
      ),
      '2026-10-07',
      'Maria Souza',
    ),
    r(
      p(
        'Lucas Andrade Pires',
        'PF',
        'CPF em conflito com outro cadastro',
        'DUPLICIDADE',
        'Carlos Mendes',
        '2026-10-01',
      ),
      '2026-10-06',
      'Carlos Mendes',
    ),
    r(
      p(
        'Marcos Vinícius Duarte',
        'PF',
        'Comprovante de titularidade da UC',
        'DOCUMENTACAO',
        'Pedro Costa',
        '2026-09-30',
      ),
      '2026-10-03',
      'Pedro Costa',
    ),
  ]
  for (let i = 1; lista.length < 31; i++) {
    const dia = String(30 - (i % 28)).padStart(2, '0')
    lista.push(
      r(
        p(
          `Associado ilustrativo R${i}`,
          'PF',
          'Telefone não informado',
          'CONTATO',
          'Ana Lima',
          `2026-09-${dia}`,
        ),
        `2026-09-${dia}`,
        'Ana Lima',
      ),
    )
  }
  return lista
}

let abertas: Pendencia[] = []
let resolvidas: Pendencia[] = []
function criarBase() {
  let id = 1
  abertas = ABERTAS.map((l) => ({ id: id++, ...l, resolvidaEm: null, resolvidaPor: null }))
  resolvidas = resolvidasBase().map((l) => ({ id: id++, ...l }))
}
criarBase()

/** Volta os dados ao estado inicial (testes). */
export function reiniciarPendenciasDemo() {
  criarBase()
}

function contar(): ContagensPendencias {
  return {
    abertas: abertas.length,
    associados: new Set(abertas.map((x) => x.associado)).size,
    documentos: abertas.filter((x) => x.categoria === 'DOCUMENTACAO').length,
    ucs: abertas.filter((x) => x.categoria === 'UC').length,
  }
}

function filtrar(lista: Pendencia[], filtro: FiltroPendencias) {
  const termo = normalizar(filtro.busca.trim())
  return lista.filter(
    (x) =>
      (!filtro.categoria || x.categoria === filtro.categoria) &&
      (!filtro.responsavel || x.responsavel === filtro.responsavel) &&
      (!filtro.associado || x.associado === filtro.associado) &&
      (!filtro.de || x.identificadaEm >= filtro.de) &&
      (!filtro.ate || x.identificadaEm <= filtro.ate) &&
      (!termo || normalizar(`${x.associado} ${x.descricao}`).includes(termo)),
  )
}

export function listarPendencias(
  filtro: FiltroPendencias,
): Promise<Pagina<Pendencia> & { contagens: ContagensPendencias }> {
  return responder(() => {
    const lista = filtrar(filtro.aba === 'abertas' ? abertas : resolvidas, filtro)
    return {
      ...paginar(ordenar(lista, filtro.ordem), filtro.pagina, filtro.tamanho),
      contagens: contar(),
    }
  })
}

export interface TotaisExportacao {
  abertas: number
  resolvidas: number
}

/** Totais da exportação (OV-P04): com a busca e os filtros atuais e sem eles. */
export function contarParaExportacao(
  filtro: FiltroPendencias,
): Promise<{ atuais: TotaisExportacao; todos: TotaisExportacao }> {
  return responder(() => ({
    atuais: {
      abertas: filtrar(abertas, filtro).length,
      resolvidas: filtrar(resolvidas, filtro).length,
    },
    todos: { abertas: abertas.length, resolvidas: resolvidas.length },
  }))
}

/** Associados com pendência, para o campo "Associado" dos filtros. */
export function associadosComPendencias(): string[] {
  return [...new Set([...abertas, ...resolvidas].map((x) => x.associado))].sort((a, b) =>
    a.localeCompare(b, 'pt-BR'),
  )
}

const CHAVE_ORDEM: Record<string, (x: Pendencia) => string> = {
  associado: (x) => x.associado,
  pendencia: (x) => x.descricao,
  categoria: (x) => x.categoria,
  responsavel: (x) => x.responsavel,
  identificada: (x) => x.identificadaEm,
  resolvida: (x) => x.resolvidaEm ?? '',
  resolvidaPor: (x) => x.resolvidaPor ?? '',
}

function ordenar(lista: Pendencia[], ordem: string): Pendencia[] {
  const chave = CHAVE_ORDEM[ordem.replace(/^-/, '')]
  if (!chave) return lista
  const sinal = ordem.startsWith('-') ? -1 : 1
  return [...lista].sort((a, b) => sinal * chave(a).localeCompare(chave(b), 'pt-BR'))
}

export function obterPendencia(id: number): Promise<Pendencia | null> {
  return responder(() => [...abertas, ...resolvidas].find((x) => x.id === id) ?? null)
}

/**
 * Marca a pendência como resolvida por `quem` no dia da demonstração: ela sai das abertas e vai
 * para o topo das resolvidas.
 */
export function resolverPendencia(id: number, quem: string): Promise<Pendencia> {
  return responder(() => {
    const pendencia = abertas.find((x) => x.id === id)
    if (!pendencia) throw new Error('Esta pendência já foi resolvida.')
    abertas = abertas.filter((x) => x.id !== id)
    const resolvida = {
      ...pendencia,
      resolvidaEm: HOJE_DEMO,
      resolvidaPor: quem,
    }
    resolvidas = [resolvida, ...resolvidas]
    return resolvida
  })
}

export const RESPONSAVEIS = [
  'Ana Lima',
  'Carlos Mendes',
  'João Silva',
  'Maria Souza',
  'Mariana Alves',
  'Pedro Costa',
]

export const chavesPendencias = {
  todas: ['pendencias-demo'] as const,
  lista: (filtro: FiltroPendencias) => ['pendencias-demo', 'lista', filtro] as const,
  exportacao: (filtro: FiltroPendencias) => ['pendencias-demo', 'exportacao', filtro] as const,
  detalhe: (id: number) => ['pendencias-demo', 'detalhe', id] as const,
}
