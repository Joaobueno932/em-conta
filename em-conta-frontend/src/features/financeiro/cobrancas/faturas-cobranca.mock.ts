import { responder } from '@/features/associados/simulacao.mock'

/**
 * Faturas de demonstração que só Cobranças usa (M12, ainda ilustrativo): as telas de Faturas já leem a
 * API (faturas/faturas-api.ts), e as cobranças continuam cruzando associado, UC e competência com estas
 * faturas até o backend de cobrança existir. Nada é lido de arquivo nem enviado a servidor. Regras das notas do protótipo: fatura é a conta da concessionária e não copia
 * valor para a cobrança; processamento e conferência são situações separadas; dado ausente é "Não
 * identificado", nunca zero; duplicata não sobrescreve; cobrança só com fatura conferida.
 */
export type Processamento = 'ARQUIVO' | 'MANUAL' | 'FALHA'
export type Conferencia = 'CONFERIDA' | 'PENDENTE' | 'DIVERGENCIA' | 'UC_NAO_LOCALIZADA'
/** Situação da coluna "Cobrança Em Conta" quando não há cobrança vinculada. */
export type SemCobranca = 'APTA' | 'SEM' | 'A_DEFINIR'

export interface LinhaDado {
  rotulo: string
  valor: string
  alerta?: boolean
}
export interface PassoHistorico {
  titulo: string
  detalhe: string
  estado: 'CONCLUIDO' | 'FALHA' | 'PENDENTE'
}
export interface DetalheFatura {
  vencimento: string
  leitura: string
  energeticos: LinhaDado[]
  cobranca: LinhaDado[]
  avisoCobranca?: string
  origem: LinhaDado[]
  historico: PassoHistorico[]
  aviso?: { texto: string; acao?: string }
  versao?: string
}

export interface Fatura {
  id: number
  codigo: string
  associado: string | null
  uc: string
  competencia: string
  valor: number
  energiaCompensada: number | null
  processamento: Processamento
  conferencia: Conferencia
  cobranca: string | null
  semCobranca: SemCobranca
  usina: string | null
  arquivo: string
  detalhe?: DetalheFatura
}

export interface FiltroFaturas {
  busca: string
  competencia: string
  processamento: Processamento[]
  conferencia: Conferencia[]
  cobranca: ('COM' | 'SEM')[]
  usina: string[]
  associado: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_FATURAS = [10, 20, 50] as const
export const COMPETENCIAS = ['10/2026', '09/2026', '08/2026', '07/2026']
export const USINAS_FATURAS = ['Serra Solar', 'Fazenda Araras', 'Vale Verde']

const linha = (rotulo: string, valor: string, alerta = false): LinhaDado =>
  alerta ? { rotulo, valor, alerta } : { rotulo, valor }

// FE-01 (Fernanda, v1), FE-02 (Larissa), FE-03 (Lucas): as fichas representativas do quadro.
const DETALHE_FERNANDA: DetalheFatura = {
  vencimento: '15/10/2026',
  leitura: '01/09/2026 a 30/09/2026',
  energeticos: [
    linha('Consumo', '420 kWh'),
    linha('Energia compensada', '380 kWh'),
    linha('Usina vinculada', 'Serra Solar (vínculo cadastral)'),
  ],
  cobranca: [
    linha('Cobrança vinculada', 'COB-10514 · Parcialmente paga'),
    linha('Valor calculado Em Conta', 'R$ 318,75 (regra de cobrança aplicada)'),
    linha('Versão dos dados usada', 'v1 · 01/10/2026'),
  ],
  origem: [
    linha('Origem', 'Importação de arquivo PDF'),
    linha('Importada em', '01/10/2026 08:40 · João Lucas'),
    linha('Conferida em', '01/10/2026 09:05 · João Lucas'),
  ],
  historico: [
    { titulo: 'Arquivo importado e processado', detalhe: '01/10/2026 08:40', estado: 'CONCLUIDO' },
    {
      titulo: 'Dados conferidos',
      detalhe: '01/10/2026 09:05 · João Lucas',
      estado: 'CONCLUIDO',
    },
    {
      titulo: 'Cobrança COB-10514 gerada com os dados v1',
      detalhe: '01/10/2026 09:12',
      estado: 'CONCLUIDO',
    },
  ],
}

// FE-04: a segunda via da Fernanda, depois de "Reprocessar" em FE-01.
const DETALHE_FERNANDA_V2: DetalheFatura = {
  vencimento: '15/10/2026',
  leitura: '01/09/2026 a 30/09/2026',
  energeticos: [
    linha('Consumo', '420 kWh'),
    linha('Energia compensada', '382 kWh (v1: 380 kWh)', true),
    linha('Usina vinculada', 'Serra Solar (vínculo cadastral)'),
  ],
  cobranca: [
    linha('Cobrança vinculada', 'COB-10514 · baseada na v1'),
    linha('Efeito da v2', 'Nenhum até decisão sobre revisão de cobrança emitida'),
  ],
  origem: [
    linha('Origem', 'Importação de arquivo PDF (segunda via)'),
    linha('Importada em', '18/10/2026 11:02 · João Lucas'),
    linha('Versão anterior', 'v1 · preservada'),
  ],
  historico: [
    { titulo: 'v1 importada e conferida', detalhe: '01/10/2026', estado: 'CONCLUIDO' },
    { titulo: 'COB-10514 gerada com a v1', detalhe: '01/10/2026', estado: 'CONCLUIDO' },
    { titulo: 'v2 importada como segunda via', detalhe: '18/10/2026 11:02', estado: 'CONCLUIDO' },
    { titulo: 'Conferência da v2', detalhe: 'aguardando revisão', estado: 'PENDENTE' },
  ],
  aviso: {
    texto:
      'Segunda via importada para a mesma UC e competência. A cobrança COB-10514 foi gerada com a v1 e não é alterada automaticamente.',
  },
  versao: 'v2',
}

const DETALHE_LARISSA: DetalheFatura = {
  vencimento: '15/10/2026',
  leitura: '01/09/2026 a 30/09/2026',
  energeticos: [
    linha('Consumo', '410 kWh'),
    linha('Energia compensada', '395 kWh'),
    linha('Endereço no arquivo', 'Rua das Acácias, 128 · Campo Grande/MS', true),
    linha('Endereço no cadastro', 'Rua das Acácias, 120 · Campo Grande/MS'),
  ],
  cobranca: [
    linha('Cobrança vinculada', 'Nenhuma'),
    linha('Gerar cobrança', 'Bloqueado até resolver a divergência'),
  ],
  origem: [
    linha('Origem', 'Importação de arquivo PDF'),
    linha('Importada em', '19/10/2026 16:30 · João Lucas'),
    linha('Conferência', 'Pendente'),
  ],
  historico: [
    { titulo: 'Arquivo importado e processado', detalhe: '19/10/2026 16:30', estado: 'CONCLUIDO' },
    { titulo: 'Divergência de endereço detectada', detalhe: '19/10/2026 16:30', estado: 'FALHA' },
    { titulo: 'Conferência', detalhe: 'aguardando revisão', estado: 'PENDENTE' },
  ],
  aviso: {
    texto:
      '1 divergência impede gerar a cobrança: endereço da UC no arquivo diferente do cadastro.',
    acao: 'Ver cadastro da UC',
  },
}

const DETALHE_LUCAS: DetalheFatura = {
  vencimento: '15/10/2026',
  leitura: '01/09/2026 a 30/09/2026',
  energeticos: [
    linha('Consumo', '310 kWh'),
    linha('Energia compensada', '0 kWh (informado na fatura)'),
    linha('Usina vinculada', 'Serra Solar (vínculo cadastral)'),
  ],
  cobranca: [
    linha('Cobrança vinculada', 'Nenhuma'),
    linha('Valor calculado Em Conta', 'R$ 0,00 pela regra aplicada'),
  ],
  avisoCobranca:
    'Fatura válida sem compensação: não é erro de importação. O tratamento de valor Em Conta zerado (emitir ou não um título) ainda não está definido.',
  origem: [
    linha('Origem', 'Importação de arquivo PDF'),
    linha('Importada em', '01/10/2026 08:40 · João Lucas'),
    linha('Conferida em', '01/10/2026 09:20 · João Lucas'),
  ],
  historico: [
    { titulo: 'Arquivo importado e processado', detalhe: '01/10/2026 08:40', estado: 'CONCLUIDO' },
    {
      titulo: 'Dados conferidos — sem compensação no período',
      detalhe: '01/10/2026 09:20',
      estado: 'CONCLUIDO',
    },
  ],
}

type Semente = Omit<Fatura, 'id' | 'arquivo'> & { arquivo?: string }
const SEMENTES: Semente[] = [
  // FA-01: competência 09/2026.
  {
    codigo: 'FAT-2609-0471',
    associado: 'Fernanda Oliveira Costa',
    uc: '6***4471',
    competencia: '09/2026',
    valor: 412.3,
    energiaCompensada: 380,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: 'COB-10514',
    semCobranca: 'SEM',
    usina: 'Serra Solar',
    arquivo: 'fatura-energisa-6xxx4471-09-2026.pdf',
    detalhe: DETALHE_FERNANDA,
  },
  {
    codigo: 'FAT-2609-0330',
    associado: 'Maria Eduarda Lopes',
    uc: '6***3301',
    competencia: '09/2026',
    valor: 228.9,
    energiaCompensada: 210,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: 'COB-10512',
    semCobranca: 'SEM',
    usina: null,
  },
  {
    codigo: 'FAT-2609-0771',
    associado: 'Patrícia Gomes Lima',
    uc: '6***7710',
    competencia: '09/2026',
    valor: 162.4,
    energiaCompensada: 412,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: null,
    semCobranca: 'APTA',
    usina: null,
  },
  {
    codigo: 'FAT-2609-0884',
    associado: 'Larissa Moreira Santos',
    uc: '6***8840',
    competencia: '09/2026',
    valor: 318.2,
    energiaCompensada: 395,
    processamento: 'ARQUIVO',
    conferencia: 'DIVERGENCIA',
    cobranca: null,
    semCobranca: 'SEM',
    usina: null,
    detalhe: DETALHE_LARISSA,
  },
  {
    codigo: 'FAT-2609-0661',
    associado: 'Lucas Andrade Pires',
    uc: '6***6618',
    competencia: '09/2026',
    valor: 241.7,
    energiaCompensada: 0,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: null,
    semCobranca: 'A_DEFINIR',
    usina: 'Serra Solar',
    detalhe: DETALHE_LUCAS,
  },
  {
    codigo: 'FAT-2609-0812',
    associado: 'Gustavo Ferreira Lima',
    uc: '6***8124',
    competencia: '09/2026',
    valor: 196.5,
    energiaCompensada: null,
    processamento: 'ARQUIVO',
    conferencia: 'PENDENTE',
    cobranca: null,
    semCobranca: 'SEM',
    usina: null,
  },
  {
    codigo: 'FAT-2609-0993',
    associado: null,
    uc: '6***9930',
    competencia: '09/2026',
    valor: 288,
    energiaCompensada: 352,
    processamento: 'ARQUIVO',
    conferencia: 'UC_NAO_LOCALIZADA',
    cobranca: null,
    semCobranca: 'SEM',
    usina: null,
  },
  {
    codigo: 'FAT-2609-0219',
    associado: 'Rafael Augusto Lima',
    uc: '6***2190',
    competencia: '09/2026',
    valor: 205.1,
    energiaCompensada: 298,
    processamento: 'MANUAL',
    conferencia: 'CONFERIDA',
    cobranca: 'COB-10518',
    semCobranca: 'SEM',
    usina: null,
  },
  // FA-08: as competências anteriores da Fernanda.
  {
    codigo: 'FAT-2608-0471',
    associado: 'Fernanda Oliveira Costa',
    uc: '6***4471',
    competencia: '08/2026',
    valor: 398.1,
    energiaCompensada: 366,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: 'COB-10221',
    semCobranca: 'SEM',
    usina: 'Serra Solar',
  },
  {
    codigo: 'FAT-2607-0471',
    associado: 'Fernanda Oliveira Costa',
    uc: '6***4471',
    competencia: '07/2026',
    valor: 389.6,
    energiaCompensada: 0,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: null,
    semCobranca: 'A_DEFINIR',
    usina: 'Serra Solar',
  },
]

/** FA-06: as três faturas de 10/2026 que a importação demonstrativa (IM-01 a IM-03) acrescenta. */
const IMPORTADAS: Semente[] = [
  {
    codigo: 'FAT-2610-0151',
    associado: 'Ana Paula Figueiredo',
    uc: '6***1510',
    competencia: '10/2026',
    valor: 233.8,
    energiaCompensada: 305,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: null,
    semCobranca: 'APTA',
    usina: null,
    arquivo: 'fatura-6xxx1510-10-2026.pdf',
  },
  {
    codigo: 'FAT-2610-0734',
    associado: 'Renata Cardoso Silva',
    uc: '6***7342',
    competencia: '10/2026',
    valor: 201.4,
    energiaCompensada: 262,
    processamento: 'ARQUIVO',
    conferencia: 'CONFERIDA',
    cobranca: null,
    semCobranca: 'APTA',
    usina: null,
    arquivo: 'fatura-6xxx7342-10-2026.pdf',
  },
  {
    codigo: 'FAT-2610-0221',
    associado: 'Juliana Martins Rocha',
    uc: '6***2210',
    competencia: '10/2026',
    valor: 188.9,
    energiaCompensada: null,
    processamento: 'ARQUIVO',
    conferencia: 'PENDENTE',
    cobranca: null,
    semCobranca: 'SEM',
    usina: null,
    arquivo: 'fatura-6xxx2210-10-2026.xml',
  },
]

let faturas: Fatura[] = []
let proximoId = 1

function criar(s: Semente): Fatura {
  const sufixo = s.uc.replace('***', 'xxx')
  const [mes, ano] = s.competencia.split('/')
  return {
    ...s,
    id: proximoId++,
    arquivo: s.arquivo ?? `fatura-energisa-${sufixo}-${mes}-${ano}.pdf`,
  }
}

export function reiniciarFaturasDemo() {
  proximoId = 1
  faturas = SEMENTES.map(criar)
}
reiniciarFaturasDemo()

const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()

function filtrar(f: FiltroFaturas): Fatura[] {
  const termo = normalizar(f.busca.trim())
  return faturas.filter(
    (x) =>
      (!f.competencia || x.competencia === f.competencia) &&
      (!f.processamento.length || f.processamento.includes(x.processamento)) &&
      (!f.conferencia.length || f.conferencia.includes(x.conferencia)) &&
      (!f.cobranca.length || f.cobranca.includes(x.cobranca ? 'COM' : 'SEM')) &&
      (!f.usina.length || (x.usina !== null && f.usina.includes(x.usina))) &&
      (!f.associado || x.associado === f.associado) &&
      (!termo ||
        normalizar(`${x.associado ?? ''} ${x.uc} ${x.codigo}`).includes(termo) ||
        x.uc.replace('***', '').includes(termo)),
  )
}

export interface PaginaFaturas {
  itens: Fatura[]
  totalItens: number
  totalPaginas: number
  /** Todas as faturas cadastradas (contador da subaba "Faturas"). */
  total: number
}

/**
 * `destaque`: faturas recém-importadas, inseridas ou com cobrança recém-gerada, mostradas no topo
 * mesmo fora da competência e dos filtros (FA-06, FA-07).
 */
export function listarFaturas(
  filtro: FiltroFaturas,
  destaque: number[] = [],
): Promise<PaginaFaturas> {
  return responder(() => {
    const fixadas = faturas.filter((x) => destaque.includes(x.id))
    const lista = [...fixadas, ...filtrar(filtro).filter((x) => !destaque.includes(x.id))]
    const inicio = filtro.pagina * filtro.tamanho
    return {
      itens: lista.slice(inicio, inicio + filtro.tamanho),
      totalItens: lista.length,
      totalPaginas: Math.ceil(lista.length / filtro.tamanho),
      total: faturas.length,
    }
  })
}

export function obterFatura(id: number): Promise<Fatura | null> {
  return responder(() => faturas.find((x) => x.id === id) ?? null)
}

export function associadosComFatura(): string[] {
  return [...new Set(faturas.map((x) => x.associado).filter((x): x is string => !!x))].sort(
    (a, b) => a.localeCompare(b, 'pt-BR'),
  )
}

/** UCs já cadastradas (as que têm associado) para a inserção manual (MN-01: "Somente UCs já cadastradas"). */
export function ucsCadastradas(): { uc: string; associado: string }[] {
  const vistas = new Map<string, string>()
  for (const x of faturas) if (x.associado && !vistas.has(x.uc)) vistas.set(x.uc, x.associado)
  for (const s of IMPORTADAS) if (s.associado && !vistas.has(s.uc)) vistas.set(s.uc, s.associado)
  return [...vistas].map(([uc, associado]) => ({ uc, associado }))
}

/**
 * Gerar cobrança (GC-05) e o lote (GL-03), em Financeiro — Cobranças: vincula à fatura conferida e
 * apta a cobrança que o fluxo criou (FA-07 mostra o código na coluna "Cobrança Em Conta").
 */
export function vincularCobranca(id: number, cobranca: string) {
  faturas = faturas.map((x) => (x.id === id ? { ...x, cobranca, semCobranca: 'SEM' } : x))
}

/** Leitura síncrona para os fluxos de cobrança, que cruzam associado, UC e competência. */
export const faturasDemo = (): readonly Fatura[] => faturas

/** IM-03 "Ver faturas importadas": acrescenta as faturas do lote demonstrativo (FA-06). */
export function concluirImportacaoDemo(): Fatura[] {
  const novas = IMPORTADAS.filter((s) => !faturas.some((x) => x.codigo === s.codigo)).map(criar)
  faturas = [...novas, ...faturas]
  return novas
}

/** FE-01 "Reprocessar": a fatura da Fernanda recebe a segunda via (FE-04); a v1 fica preservada. */
export function reprocessar(id: number): boolean {
  const alvo = faturas.find((x) => x.id === id)
  if (!alvo || alvo.detalhe !== DETALHE_FERNANDA) return false
  faturas = faturas.map((x) =>
    x.id === id ? { ...x, valor: 415.1, conferencia: 'PENDENTE', detalhe: DETALHE_FERNANDA_V2 } : x,
  )
  return true
}

/** Detalhe da versão 1 preservada (FE-04 "Comparar com v1"). */
export function detalheDaV1(): DetalheFatura {
  return DETALHE_FERNANDA
}

/** FE-02/FE-04 "Confirmar conferência": a fatura fica conferida e, sem cobrança, apta a gerar. */
export function confirmarConferencia(id: number) {
  faturas = faturas.map((x) =>
    x.id === id
      ? {
          ...x,
          conferencia: 'CONFERIDA',
          semCobranca: x.cobranca ? x.semCobranca : 'APTA',
          detalhe: x.detalhe && {
            ...x.detalhe,
            aviso: undefined,
            historico: x.detalhe.historico
              .filter((p) => p.estado !== 'PENDENTE')
              .concat({ titulo: 'Dados conferidos', detalhe: 'agora · você', estado: 'CONCLUIDO' }),
          },
        }
      : x,
  )
}

export interface DadosManuais {
  uc: string
  competencia: string
  valor: number
  vencimento: string
  consumo: number | null
  energiaCompensada: number | null
  documento: string | null
}

/** MN-03 "Salvar fatura": sem energia compensada, a conferência fica pendente (não vira zero). */
export function inserirManual(d: DadosManuais): Fatura {
  const associado = ucsCadastradas().find((u) => u.uc === d.uc)?.associado ?? null
  const [mes, ano] = d.competencia.split('/')
  const nova = criar({
    codigo: `FAT-${ano!.slice(2)}${mes}-${String(900 + proximoId).padStart(4, '0')}`,
    associado,
    uc: d.uc,
    competencia: d.competencia,
    valor: d.valor,
    energiaCompensada: d.energiaCompensada,
    processamento: 'MANUAL',
    conferencia: d.energiaCompensada === null ? 'PENDENTE' : 'CONFERIDA',
    cobranca: null,
    semCobranca: d.energiaCompensada === null ? 'SEM' : 'APTA',
    usina: null,
    arquivo: d.documento ?? '',
  })
  faturas = [nova, ...faturas]
  return nova
}

export const chavesFaturas = {
  todas: ['faturas-demo'] as const,
  lista: (filtro: FiltroFaturas, destaque: number[] = []) =>
    ['faturas-demo', 'lista', filtro, destaque] as const,
  detalhe: (id: number) => ['faturas-demo', 'detalhe', id] as const,
}
