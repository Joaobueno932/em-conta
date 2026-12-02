import { agoraDemo, HOJE_DEMO, responder } from '@/features/associados/simulacao.mock'

/**
 * Dados de demonstração de Financeiro — Cobranças (FN, FD, GC, GL, LK, LD, RN e os overlays OV-F),
 * sem endpoint (docs/lacunas-backend.md). Cobrança é o título Em Conta; nasce de uma fatura conferida
 * e só é disponibilizada ao associado depois do retorno de boleto e Pix do sistema externo. Os
 * indicadores somam só cobranças de origem: links de renegociação não entram.
 */
export type SituacaoFinanceira =
  'PAGA' | 'PARCIAL' | 'VENCIDA' | 'AGUARDANDO' | 'PROCESSANDO' | 'FALHA'

export const ROTULOS_SITUACAO: Record<SituacaoFinanceira, string> = {
  AGUARDANDO: 'Aguardando pagamento',
  VENCIDA: 'Vencida',
  PARCIAL: 'Parcialmente paga',
  PAGA: 'Paga',
  PROCESSANDO: 'Em processamento',
  FALHA: 'Falha na emissão',
}

export interface Passo {
  titulo: string
  detalhe: string
  estado: 'CONCLUIDO' | 'FALHA' | 'PENDENTE' | 'ANDAMENTO'
}
export interface Pagamento {
  data: string
  meio: string
  valor: number
  referencia: string
}
export interface MeioPagamento {
  tipo: 'Boleto' | 'Pix'
  codigo: string | null
  validade: string
}

export interface Cobranca {
  id: number
  codigo: string
  associado: string
  documento: string
  ucs: { nome: string; uc: string; concessionaria?: string }[]
  observacao?: string
  competencia: string
  /** Data em que foi gerada no Em Conta; vale para o período enquanto não há vencimento. */
  gerada: string
  vencimento: string | null
  emissao: string | null
  disponibilizacao: string | null
  valor: number
  recebido: number | null
  situacao: SituacaoFinanceira
  responsavel: string
  faturaOrigem: string | null
  base: string
  pagamentos: Pagamento[]
  meios: MeioPagamento[]
  historico: Passo[]
  idExterno: string
  aviso?: { tom: 'info' | 'erro'; texto: string; acao?: string }
}

export interface FiltroCobrancas {
  busca: string
  inicio: string
  fim: string
  situacao: SituacaoFinanceira[]
  responsavel: string
  associado: string
  uc: string
  competencia: string
  pagina: number
  tamanho: number
}

export const TAMANHOS_COBRANCAS = [10, 20, 50] as const
export const RESPONSAVEIS = ['Pedro Costa', 'Ana Lima', 'João Silva']
export const PERIODOS = [
  { inicio: '2026-10-01', fim: '2026-10-31', rotulo: '01/10/2026 – 31/10/2026' },
  { inicio: '2026-11-01', fim: '2026-11-30', rotulo: '01/11/2026 – 30/11/2026' },
  { inicio: '2026-09-01', fim: '2026-09-30', rotulo: '01/09/2026 – 30/09/2026' },
]

const S360 = 'Solução 360'
/** 19/10/2026: o dia em que as pranchas estão congeladas. */
export const DIA_DEMO = HOJE_DEMO.split('-').reverse().join('/')
const historicoPago = (emissao: string, pagamento?: string): Passo[] => [
  {
    titulo: 'Cobrança gerada no Em Conta',
    detalhe: `${emissao} 09:12 · João Lucas`,
    estado: 'CONCLUIDO',
  },
  {
    titulo: `Enviada ao sistema externo (${S360})`,
    detalhe: `${emissao} 09:12`,
    estado: 'CONCLUIDO',
  },
  {
    titulo: 'Boleto e Pix registrados',
    detalhe: `${emissao} 09:14 · retorno da integração`,
    estado: 'CONCLUIDO',
  },
  {
    titulo: 'Fatura disponibilizada ao associado',
    detalhe: `${emissao} 10:11 · e-mail e WhatsApp`,
    estado: 'CONCLUIDO',
  },
  ...(pagamento
    ? [
        {
          titulo: 'Pagamento confirmado',
          detalhe: `${pagamento} · integração`,
          estado: 'CONCLUIDO' as const,
        },
      ]
    : []),
]
const meiosEmitidos = (validade: string): MeioPagamento[] => [
  { tipo: 'Boleto', codigo: '34191.79001 01043.510047 91020.150008 1 9876…', validade },
  { tipo: 'Pix', codigo: '00020126…5204000053039865802BR', validade },
]
const meiosPendentes: MeioPagamento[] = [
  { tipo: 'Boleto', codigo: null, validade: '' },
  { tipo: 'Pix', codigo: null, validade: '' },
]

type Semente = Omit<Cobranca, 'id' | 'gerada'> & { gerada?: string }
const base = (uc: string, nome = 'Residência') => [{ nome, uc, concessionaria: 'Energisa MS' }]
const SEMENTES: Semente[] = [
  {
    codigo: 'COB-10512',
    associado: 'Maria Eduarda Lopes',
    documento: 'CPF ***.***.301-**',
    ucs: base('6***3301'),
    competencia: '09/2026',
    vencimento: '10/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 186.4,
    recebido: 186.4,
    situacao: 'PAGA',
    responsavel: 'Pedro Costa',
    faturaOrigem: 'FAT-2609-0330',
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [
      { data: '09/10/2026 11:02', meio: 'Pix', valor: 186.4, referencia: 'E3141…7710 · S360' },
    ],
    meios: meiosEmitidos('Pago em 09/10/2026'),
    historico: historicoPago('01/10/2026', '09/10/2026 11:02'),
    idExterno: 'S360-COB-88410',
  },
  {
    codigo: 'COB-10204',
    associado: 'João Pedro Almeida',
    documento: 'CPF ***.***.214-**',
    ucs: base('6***4280'),
    observacao: 'em renegociação (LNK-0042)',
    competencia: '08/2026',
    gerada: '01/09/2026',
    vencimento: '10/09/2026',
    emissao: '01/09/2026',
    disponibilizacao: '01/09/2026',
    valor: 238.4,
    recebido: 0,
    situacao: 'VENCIDA',
    responsavel: 'Pedro Costa',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 08/2026',
    pagamentos: [],
    meios: meiosEmitidos('Validade encerrada em 10/09/2026'),
    historico: [
      ...historicoPago('01/09/2026'),
      { titulo: 'Vencimento sem pagamento', detalhe: 'sistema', estado: 'FALHA' },
    ],
    idExterno: 'S360-COB-87103',
  },
  {
    codigo: 'COB-10221',
    associado: 'Fernanda Oliveira Costa',
    documento: 'CPF ***.***.512-**',
    ucs: base('6***4471'),
    competencia: '08/2026',
    gerada: '01/09/2026',
    vencimento: '10/09/2026',
    emissao: '01/09/2026',
    disponibilizacao: '01/09/2026',
    valor: 301.2,
    recebido: 0,
    situacao: 'VENCIDA',
    responsavel: 'Pedro Costa',
    faturaOrigem: 'FAT-2608-0471',
    base: 'Base: fatura da concessionária 08/2026 · desconto contratado já aplicado',
    pagamentos: [],
    meios: meiosEmitidos('Validade encerrada em 10/09/2026'),
    historico: [
      ...historicoPago('01/09/2026'),
      { titulo: 'Vencimento sem pagamento', detalhe: '11/09/2026 · sistema', estado: 'FALHA' },
    ],
    idExterno: 'S360-COB-87120',
  },
  {
    codigo: 'COB-10513',
    associado: 'João Pedro Almeida',
    documento: 'CPF ***.***.214-**',
    ucs: base('6***4280'),
    observacao: 'em renegociação (LNK-0042)',
    competencia: '09/2026',
    vencimento: '10/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 242.1,
    recebido: 0,
    situacao: 'VENCIDA',
    responsavel: 'Pedro Costa',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [],
    meios: meiosEmitidos('Validade encerrada em 10/10/2026'),
    historico: [
      ...historicoPago('01/10/2026'),
      { titulo: 'Vencimento sem pagamento', detalhe: '11/10/2026 · sistema', estado: 'FALHA' },
      {
        titulo: 'Incluída no link de renegociação LNK-0042',
        detalhe: '15/10/2026 · Pedro Costa',
        estado: 'CONCLUIDO',
      },
    ],
    idExterno: 'S360-COB-88411',
  },
  {
    codigo: 'COB-10514',
    associado: 'Fernanda Oliveira Costa',
    documento: 'CPF ***.***.512-**',
    ucs: base('6***4471'),
    competencia: '09/2026',
    vencimento: '10/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 318.75,
    recebido: 150,
    situacao: 'PARCIAL',
    responsavel: 'Pedro Costa',
    faturaOrigem: 'FAT-2609-0471',
    base: 'Base: fatura da concessionária 09/2026 · desconto contratado já aplicado',
    pagamentos: [
      { data: '12/10/2026 14:33', meio: 'Pix', valor: 150, referencia: 'E3141…9921 · S360' },
    ],
    meios: meiosEmitidos('Validade encerrada em 10/10/2026'),
    historico: [
      ...historicoPago('01/10/2026'),
      {
        titulo: 'Vencimento sem pagamento integral',
        detalhe: '11/10/2026 · sistema',
        estado: 'FALHA',
      },
      {
        titulo: 'Pagamento parcial confirmado — R$ 150,00',
        detalhe: '12/10/2026 14:33 · integração',
        estado: 'CONCLUIDO',
      },
    ],
    idExterno: 'S360-COB-88412',
  },
  {
    codigo: 'COB-10515',
    associado: 'Lucas Henrique Santos',
    documento: 'CPF ***.***.515-**',
    ucs: base('6***5150'),
    competencia: '09/2026',
    vencimento: '20/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 205.3,
    recebido: 0,
    situacao: 'AGUARDANDO',
    responsavel: 'Ana Lima',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [],
    meios: meiosEmitidos('Válido até 20/10/2026'),
    historico: historicoPago('01/10/2026'),
    idExterno: 'S360-COB-88413',
  },
  {
    codigo: 'COB-10516',
    associado: 'Ana Paula Figueiredo',
    documento: 'CPF ***.***.987-**',
    ucs: base('6***1510'),
    competencia: '09/2026',
    vencimento: '10/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 214.9,
    recebido: 214.9,
    situacao: 'PAGA',
    responsavel: 'Ana Lima',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [
      { data: '08/10/2026 16:20', meio: 'Boleto', valor: 214.9, referencia: '34191…0151 · S360' },
    ],
    meios: meiosEmitidos('Pago em 08/10/2026'),
    historico: historicoPago('01/10/2026', '08/10/2026 16:20'),
    idExterno: 'S360-COB-88414',
  },
  {
    codigo: 'COB-10517',
    associado: 'Carlos Eduardo Ribeiro',
    documento: 'CPF ***.***.905-**',
    ucs: base('6***1230'),
    competencia: '09/2026',
    vencimento: '15/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 177.6,
    recebido: 0,
    situacao: 'VENCIDA',
    responsavel: 'João Silva',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [],
    meios: meiosEmitidos('Validade encerrada em 15/10/2026'),
    historico: [
      ...historicoPago('01/10/2026'),
      { titulo: 'Vencimento sem pagamento', detalhe: '16/10/2026 · sistema', estado: 'FALHA' },
    ],
    idExterno: 'S360-COB-88415',
  },
  {
    codigo: 'COB-10518',
    associado: 'Rafael Augusto Lima',
    documento: 'CPF ***.***.537-**',
    ucs: [
      { nome: 'Residência', uc: '6***2190' },
      { nome: 'Chácara', uc: '6***2210' },
    ],
    competencia: '09/2026',
    gerada: '19/10/2026',
    vencimento: null,
    emissao: '19/10/2026',
    disponibilizacao: null,
    valor: 186.4,
    recebido: null,
    situacao: 'PROCESSANDO',
    responsavel: 'Pedro Costa',
    faturaOrigem: 'FAT-2609-0219',
    base: 'Base: faturas da concessionária 09/2026 · 2 UCs',
    pagamentos: [],
    meios: meiosPendentes,
    historico: [
      {
        titulo: 'Cobrança gerada no Em Conta',
        detalhe: '19/10/2026 09:40 · João Lucas',
        estado: 'CONCLUIDO',
      },
      {
        titulo: `Enviada ao sistema externo (${S360})`,
        detalhe: '19/10/2026 09:40',
        estado: 'CONCLUIDO',
      },
      { titulo: 'Aguardando boleto e Pix', detalhe: 'iniciado há 40 min', estado: 'ANDAMENTO' },
      {
        titulo: 'Disponibilização ao associado',
        detalhe: 'bloqueada até o retorno dos meios de pagamento',
        estado: 'PENDENTE',
      },
    ],
    idExterno: 'S360-COB-88416',
    aviso: {
      tom: 'info',
      texto:
        'Aguardando o sistema externo retornar boleto e Pix. A fatura não será disponibilizada ao associado enquanto esses dados estiverem ausentes.',
    },
  },
  {
    codigo: 'COB-10519',
    associado: 'Beatriz Souza Martins',
    documento: 'CPF ***.***.789-**',
    ucs: base('6***5120'),
    competencia: '09/2026',
    vencimento: null,
    emissao: null,
    disponibilizacao: null,
    valor: 233.1,
    recebido: null,
    situacao: 'FALHA',
    responsavel: 'Pedro Costa',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [],
    meios: meiosPendentes,
    historico: [
      {
        titulo: 'Cobrança gerada no Em Conta',
        detalhe: '01/10/2026 09:15 · João Lucas',
        estado: 'CONCLUIDO',
      },
      {
        titulo: `Enviada ao sistema externo (${S360})`,
        detalhe: '01/10/2026 09:15',
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Emissão recusada pela integração',
        detalhe: '01/10/2026 09:16 · código PAGADOR_DOC_INVALIDO',
        estado: 'FALHA',
      },
      { titulo: 'Disponibilização ao associado', detalhe: 'bloqueada', estado: 'PENDENTE' },
    ],
    idExterno: 'S360-COB-88417',
    aviso: {
      tom: 'erro',
      texto:
        'O sistema externo recusou a emissão: CPF do pagador inválido. Corrija o cadastro (pendência “CPF em conflito”) e tente novamente. A nova tentativa reutiliza esta cobrança — não cria duplicidade.',
      acao: 'Abrir pendência',
    },
  },
  {
    codigo: 'COB-10520',
    associado: 'Juliana Martins Rocha',
    documento: 'CPF ***.***.221-**',
    ucs: base('6***2210'),
    competencia: '09/2026',
    vencimento: '25/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 195.2,
    recebido: 0,
    situacao: 'AGUARDANDO',
    responsavel: 'Ana Lima',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [],
    meios: meiosEmitidos('Válido até 25/10/2026'),
    historico: historicoPago('01/10/2026'),
    idExterno: 'S360-COB-88418',
  },
  {
    codigo: 'COB-10521',
    associado: 'Renata Cardoso Silva',
    documento: 'CPF ***.***.342-**',
    ucs: base('6***7342'),
    competencia: '09/2026',
    vencimento: '10/10/2026',
    emissao: '01/10/2026',
    disponibilizacao: '01/10/2026',
    valor: 201.15,
    recebido: 201.15,
    situacao: 'PAGA',
    responsavel: 'João Silva',
    faturaOrigem: null,
    base: 'Base: fatura da concessionária 09/2026',
    pagamentos: [
      { data: '07/10/2026 09:48', meio: 'Pix', valor: 201.15, referencia: 'E3141…3420 · S360' },
    ],
    meios: meiosEmitidos('Pago em 07/10/2026'),
    historico: historicoPago('01/10/2026', '07/10/2026 09:48'),
    idExterno: 'S360-COB-88419',
  },
]

let cobrancas: Cobranca[] = []
let proximoId = 1
let proximoCodigo = 10522

export function reiniciarCobrancasDemo() {
  proximoId = 1
  proximoCodigo = 10522
  cobrancas = SEMENTES.map((s) => ({ gerada: '01/10/2026', ...s, id: proximoId++ }))
}
reiniciarCobrancasDemo()

const iso = (br: string | null) => (br ? br.split('/').reverse().join('-') : '')
const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()

/** Vencimento no período; cobrança ainda sem vencimento (em emissão) conta pela data de geração. */
function noPeriodo(c: Cobranca, inicio: string, fim: string) {
  const data = iso(c.vencimento ?? c.gerada)
  return (!inicio || data >= inicio) && (!fim || data <= fim)
}

export const saldo = (c: Cobranca) => (c.recebido === null ? null : c.valor - c.recebido)

export interface ResumoCobrancas {
  emitido: number
  recebido: number
  aberto: number
  vencido: number
}
export interface PaginaCobrancas {
  itens: Cobranca[]
  totalItens: number
  totalPaginas: number
  /** Todas as cobranças cadastradas (contador da subaba "Cobranças"). */
  total: number
  /** Os resultados de todas as páginas (escopo de OV-F06). */
  todos: Cobranca[]
  resumo: ResumoCobrancas
}

export function listarCobrancas(f: FiltroCobrancas): Promise<PaginaCobrancas> {
  return responder(() => {
    const termo = normalizar(f.busca.trim())
    const doPeriodo = cobrancas.filter((c) => noPeriodo(c, f.inicio, f.fim))
    const lista = doPeriodo.filter(
      (c) =>
        (!f.situacao.length || f.situacao.includes(c.situacao)) &&
        (!f.responsavel || c.responsavel === f.responsavel) &&
        (!f.associado || c.associado === f.associado) &&
        (!f.uc || c.ucs.some((u) => u.uc === f.uc)) &&
        (!f.competencia || c.competencia === f.competencia) &&
        (!termo || normalizar(`${c.codigo} ${c.associado}`).includes(termo)),
    )
    const emitidas = doPeriodo.filter((c) => c.recebido !== null)
    const resumo = {
      emitido: emitidas.reduce((s, c) => s + c.valor, 0),
      recebido: emitidas.reduce((s, c) => s + (c.recebido ?? 0), 0),
      aberto: emitidas.reduce((s, c) => s + (saldo(c) ?? 0), 0),
      vencido: emitidas
        .filter((c) => c.situacao === 'VENCIDA' || c.situacao === 'PARCIAL')
        .reduce((s, c) => s + (saldo(c) ?? 0), 0),
    }
    const inicio = f.pagina * f.tamanho
    return {
      itens: lista.slice(inicio, inicio + f.tamanho),
      totalItens: lista.length,
      totalPaginas: Math.ceil(lista.length / f.tamanho),
      total: cobrancas.length,
      todos: lista,
      resumo,
    }
  })
}

export function obterCobranca(id: number): Promise<Cobranca | null> {
  return responder(() => cobrancas.find((c) => c.id === id) ?? null)
}

export function buscarPorCodigo(codigo: string): Cobranca | undefined {
  return cobrancas.find((c) => c.codigo === codigo)
}

/** FD-03 → FD-04: a nova tentativa reaproveita a cobrança (não cria outra). */
export function tentarNovamente(id: number) {
  cobrancas = cobrancas.map((c) =>
    c.id === id
      ? {
          ...c,
          situacao: 'PROCESSANDO',
          historico: [
            ...c.historico.filter((p) => p.estado !== 'PENDENTE'),
            { titulo: 'CPF corrigido no cadastro', detalhe: 'agora · você', estado: 'CONCLUIDO' },
            {
              titulo: 'Nova tentativa de emissão',
              detalhe: 'agora · aguardando retorno',
              estado: 'ANDAMENTO',
            },
            {
              titulo: 'Disponibilização ao associado',
              detalhe: 'aguardando retorno da emissão',
              estado: 'PENDENTE',
            },
          ],
          aviso: {
            tom: 'info',
            texto: `Nova tentativa enviada para ${c.codigo}. Nenhuma nova cobrança foi criada.`,
          },
        }
      : c,
  )
}

/** Cadastro que a geração consulta (GC-01 a GC-04, OV-F07): documento, UCs, contato e endereço. */
export interface AssociadoCobranca {
  nome: string
  tipo: 'PF' | 'PJ'
  documento: string
  ucs: { nome: string; uc: string }[]
  email: string | null
  whatsapp: string
  diaVencimento: number
}
export const ASSOCIADOS_COBRANCA: AssociadoCobranca[] = [
  ['Ana Paula Figueiredo', '987', [['Residência', '6***1510']], 'ana***@email.com', '1510'],
  ['Beatriz Souza Martins', '789', [['Residência', '6***5120']], 'bea***@email.com', '5120'],
  ['Carlos Eduardo Ribeiro', '905', [['Residência', '6***1230']], 'car***@email.com', '1230'],
  [
    'Fábio Henrique Matos',
    '553',
    [
      ['Residência', '6***5530'],
      ['Comércio', '6***9021'],
    ],
    'fab***@email.com',
    '5530',
  ],
  ['Fernanda Oliveira Costa', '512', [['Residência', '6***4471']], 'fer***@email.com', '0912'],
  ['Gustavo Ferreira Lima', '812', [['Residência', '6***8124']], 'gus***@email.com', '8124'],
  ['João Pedro Almeida', '214', [['Residência', '6***4280']], 'joa***@email.com', '4280'],
  ['Juliana Martins Rocha', '221', [['Residência', '6***2210']], 'jul***@email.com', '2219'],
  ['Larissa Moreira Santos', '884', [['Residência', '6***8840']], 'lar***@email.com', '8840'],
  ['Lucas Andrade Pires', '661', [['Residência', '6***6618']], 'luc***@email.com', '6618'],
  ['Lucas Henrique Santos', '515', [['Residência', '6***5150']], 'lhs***@email.com', '5150'],
  ['Maria Eduarda Lopes', '301', [['Residência', '6***3301']], 'mar***@email.com', '3301'],
  ['Patrícia Gomes Lima', '633', [['Residência', '6***7710']], null, '2210'],
  [
    'Rafael Augusto Lima',
    '537',
    [
      ['Residência', '6***2190'],
      ['Chácara', '6***2210'],
    ],
    'raf***@email.com',
    '2190',
  ],
  ['Renata Cardoso Silva', '342', [['Residência', '6***7342']], 'ren***@email.com', '7342'],
].map(([nome, cpf, ucs, email, fone]) => ({
  nome: nome as string,
  tipo: 'PF' as const,
  documento: `CPF ***.***.${cpf as string}-**`,
  ucs: (ucs as string[][]).map(([n, uc]) => ({ nome: n!, uc: uc! })),
  email: email as string | null,
  whatsapp: `(67) 9****-${fone as string}`,
  diaVencimento: 10,
}))

export const associadoCobranca = (nome: string) => ASSOCIADOS_COBRANCA.find((a) => a.nome === nome)

/** Cobrança já gerada para o associado na competência (GC-02 bloqueia a duplicidade). */
export function cobrancaExistente(associado: string, competencia: string): Cobranca | undefined {
  return cobrancas.find((c) => c.associado === associado && c.competencia === competencia)
}

/** Regra de cobrança ilustrativa: energia compensada × tarifa, com o desconto contratado de 15%. */
export const DESCONTO_DEMO = 0.15
const TARIFA_DEMO = 0.56055
export const valorDaRegra = (kwh: number) =>
  Math.round(kwh * TARIFA_DEMO * (1 - DESCONTO_DEMO) * 100) / 100

/** Vencimento sugerido: o dia preferencial do associado, dois meses após a competência. */
export function vencimentoSugerido(competencia: string, dia: number) {
  const [mes, ano] = competencia.split('/').map(Number)
  const d = new Date(ano!, mes! + 1, dia)
  return d.toLocaleDateString('pt-BR')
}

const horaDemo = () => agoraDemo().slice(11, 16)

export interface NovaCobranca {
  associado: AssociadoCobranca
  ucs: { nome: string; uc: string }[]
  competencia: string
  valor: number
  faturaOrigem: string | null
  vencimento: string
}

/** GC-05 "Gerar cobrança": registra a cobrança e a envia ao sistema externo (GC-06). */
export function emitirCobranca(n: NovaCobranca): Cobranca {
  const hora = horaDemo()
  const id = proximoId++
  const nova: Cobranca = {
    id,
    codigo: `COB-${proximoCodigo++}`,
    associado: n.associado.nome,
    documento: n.associado.documento,
    ucs: n.ucs.map((u) => ({ ...u, concessionaria: 'Energisa MS' })),
    competencia: n.competencia,
    gerada: DIA_DEMO,
    vencimento: null,
    emissao: DIA_DEMO,
    disponibilizacao: null,
    valor: n.valor,
    recebido: null,
    situacao: 'PROCESSANDO',
    responsavel: 'Pedro Costa',
    faturaOrigem: n.faturaOrigem,
    base: `Base: fatura da concessionária ${n.competencia} · desconto contratado já aplicado`,
    pagamentos: [],
    meios: meiosPendentes,
    historico: [
      {
        titulo: 'Cobrança registrada no Em Conta',
        detalhe: `${DIA_DEMO} ${hora} · João Lucas`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: `Enviada ao sistema externo (${S360})`,
        detalhe: `${DIA_DEMO} ${hora}`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Aguardando boleto e Pix',
        detalhe: 'pode levar alguns minutos — você pode sair desta tela',
        estado: 'ANDAMENTO',
      },
      {
        titulo: 'Disponibilização ao associado',
        detalhe: 'liberada após o retorno dos meios',
        estado: 'PENDENTE',
      },
    ],
    idExterno: `S360-COB-${88400 + id * 2}`,
    aviso: {
      tom: 'info',
      texto:
        'Aguardando o sistema externo retornar boleto e Pix. A fatura não será disponibilizada ao associado enquanto esses dados estiverem ausentes.',
    },
  }
  cobrancas = [nova, ...cobrancas]
  return nova
}

function atualizar(id: number, mudar: (c: Cobranca) => Partial<Cobranca>): Cobranca | undefined {
  cobrancas = cobrancas.map((c) => (c.id === id ? { ...c, ...mudar(c) } : c))
  return cobrancas.find((c) => c.id === id)
}

const registrada = (c: Cobranca) => c.historico.find((p) => p.titulo.startsWith('Cobrança'))!

/** GC-07: o sistema externo devolve boleto e Pix; a cobrança passa a aguardar pagamento. */
export function concluirEmissao(id: number, vencimento: string) {
  return atualizar(id, (c) => ({
    situacao: 'AGUARDANDO',
    vencimento,
    recebido: 0,
    meios: meiosEmitidos(`Válido até ${vencimento}`).map((m) =>
      m.tipo === 'Boleto' ? { ...m, codigo: '34191.79001 01043.510047 91020.150008 1 9921…' } : m,
    ),
    historico: [
      registrada(c),
      {
        titulo: 'Boleto e Pix registrados',
        detalhe: `${DIA_DEMO} ${horaDemo()} · retorno da integração`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Disponibilização ao associado',
        detalhe: 'aguardando sua confirmação',
        estado: 'PENDENTE',
      },
    ],
    aviso: undefined,
  }))
}

/** GC-08: o envio não teve retorno; nenhum boleto ou Pix foi gerado. */
export function falharEmissao(id: number) {
  return atualizar(id, (c) => ({
    situacao: 'FALHA',
    historico: [
      registrada(c),
      {
        titulo: 'Envio ao sistema externo',
        detalhe: `${DIA_DEMO} ${horaDemo()} · tempo esgotado`,
        estado: 'FALHA',
      },
      { titulo: 'Disponibilização ao associado', detalhe: 'bloqueada', estado: 'PENDENTE' },
    ],
    aviso: {
      tom: 'erro',
      texto: `Sistema externo indisponível (tempo de resposta esgotado). Nenhum boleto ou Pix foi gerado. Tentar novamente reutiliza ${c.codigo} — não cria outra cobrança.`,
    },
  }))
}

/** GC-08 "Tentar novamente": reenvia a mesma cobrança (volta ao GC-06). */
export function reenviarEmissao(id: number) {
  return atualizar(id, (c) => ({
    situacao: 'PROCESSANDO',
    historico: [
      registrada(c),
      {
        titulo: `Enviada ao sistema externo (${S360})`,
        detalhe: `${DIA_DEMO} ${horaDemo()} · nova tentativa`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Aguardando boleto e Pix',
        detalhe: 'pode levar alguns minutos — você pode sair desta tela',
        estado: 'ANDAMENTO',
      },
      {
        titulo: 'Disponibilização ao associado',
        detalhe: 'liberada após o retorno dos meios',
        estado: 'PENDENTE',
      },
    ],
    aviso: undefined,
  }))
}

/** OV-F07 "Confirmar envio": registra a disponibilização nos canais escolhidos (demonstrativo). */
export function disponibilizar(id: number, canais: string[]) {
  return atualizar(id, (c) => ({
    disponibilizacao: DIA_DEMO,
    historico: [
      ...c.historico.filter((p) => !p.titulo.startsWith('Disponibilização')),
      {
        titulo: 'Fatura disponibilizada ao associado',
        detalhe: `${DIA_DEMO} ${horaDemo()} · ${canais.join(' e ')}`,
        estado: 'CONCLUIDO',
      },
    ],
  }))
}

/** Cobranças vencidas com saldo, do vencimento mais recente ao mais antigo (RN-01, RN-02). */
export function debitosVencidos(associado: string): Cobranca[] {
  return cobrancas
    .filter(
      (c) =>
        c.associado === associado &&
        (c.situacao === 'VENCIDA' || c.situacao === 'PARCIAL') &&
        (saldo(c) ?? 0) > 0,
    )
    .sort((a, b) => iso(b.vencimento).localeCompare(iso(a.vencimento)))
}

export function associadosComDebitos() {
  return [...new Set(cobrancas.map((c) => c.associado))]
    .map((nome) => {
      const debitos = debitosVencidos(nome)
      return { nome, debitos, total: debitos.reduce((s, c) => s + (saldo(c) ?? 0), 0) }
    })
    .filter((a) => a.debitos.length)
}

/** Juros e multa ilustrativos (a fórmula da configuração do cliente está pendente, DP-11). */
const JUROS_DEMO = 0.03047
export const jurosDaRegra = (valor: number) => Math.round(valor * JUROS_DEMO * 100) / 100

export const totalCobrancas = () => cobrancas.length
export const cobrancasDemo = (): readonly Cobranca[] => cobrancas

export const chavesCobrancas = {
  todas: ['cobrancas-demo'] as const,
  lista: (f: FiltroCobrancas) => ['cobrancas-demo', 'lista', f] as const,
  detalhe: (id: number) => ['cobrancas-demo', 'detalhe', id] as const,
}
