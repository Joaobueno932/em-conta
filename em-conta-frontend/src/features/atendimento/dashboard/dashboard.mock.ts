/**
 * Dados do "📊 Atendimento — Dashboard" (DA-01..DA-04, lidos pelo MCP figma). Não há endpoint de
 * indicadores do atendimento nem de metas e comissões: tudo aqui é ilustrativo, num conjunto só
 * (os quadros repetem números entre as abas com pequenas diferenças; valem os do DA-01, ver
 * docs/progresso-figma.md). Os filtros (instituição, equipe, período) só mudam o rótulo.
 */

export const INSTITUICOES = ['FIEMS', 'Adilson', 'SEMAPA', 'Vista Gestão']
export const EQUIPES = ['Comercial', 'Financeiro', 'Suporte']
export const MESES = [
  'Janeiro',
  'Fevereiro',
  'Março',
  'Abril',
  'Maio',
  'Junho',
  'Julho',
  'Agosto',
  'Setembro',
  'Outubro',
  'Novembro',
  'Dezembro',
]
/** Mês corrente da demonstração (os quadros são de outubro de 2026); meses depois dele ficam apagados. */
export const MES_DEMO = { ano: 2026, mes: 9 }
export const PERIODO_DEMO = { de: '2026-10-01', ate: '2026-10-13' }
export const ATUALIZADO_EM = 'Dados atualizados em 13/10/2026 às 18:00'

export interface Barra {
  rotulo: string
  valor: number
}

export const AO_VIVO = {
  emEspera: 12,
  emAndamento: 3,
  esperaMedia: '04min 20s',
  esperaMaxima: '12min 40s',
  primeiraResposta: '01min 35s',
  atendimentoMedio: '12min 10s',
  porFila: {
    espera: [
      { rotulo: 'Comercial', valor: 6 },
      { rotulo: 'Financeiro', valor: 4 },
      { rotulo: 'Suporte', valor: 2 },
    ],
    andamento: [
      { rotulo: 'Comercial', valor: 2 },
      { rotulo: 'Financeiro', valor: 1 },
      { rotulo: 'Suporte', valor: 0 },
    ],
  } satisfies Record<string, Barra[]>,
  porEtiqueta: [
    { rotulo: 'Segunda via', valor: 5 },
    { rotulo: 'Contrato', valor: 4 },
    { rotulo: 'Cadastro', valor: 3 },
  ] satisfies Barra[],
  /** Abertos hoje, das 08h às 18h. */
  porHora: [3, 6, 9, 7, 11, 9, 24, 17, 13, 10, 6],
}

export type StatusAtendente = 'Disponível' | 'Em atendimento' | 'Ausente'

export const EQUIPE_AO_VIVO: {
  nome: string
  setor: string
  status: StatusAtendente
  emAndamento: number
  tempo: string
}[] = [
  {
    nome: 'Paula Martins',
    setor: 'Comercial',
    status: 'Disponível',
    emAndamento: 1,
    tempo: '08min 20s',
  },
  {
    nome: 'Bruno Costa',
    setor: 'Financeiro',
    status: 'Em atendimento',
    emAndamento: 1,
    tempo: '15min 10s',
  },
  {
    nome: 'Ana Souza',
    setor: 'Comercial',
    status: 'Em atendimento',
    emAndamento: 1,
    tempo: '13min 00s',
  },
  { nome: 'Rafael Lima', setor: 'Suporte', status: 'Disponível', emAndamento: 0, tempo: '—' },
  { nome: 'Julia Santos', setor: 'Financeiro', status: 'Ausente', emAndamento: 0, tempo: '—' },
]

export const MAIOR_ESPERA = [
  { contato: 'Fernando Almeida', fila: 'Financeiro', espera: '12min 40s' },
  { contato: 'Carla Mendes', fila: 'Comercial', espera: '09min 15s' },
  { contato: 'Rafael Costa', fila: 'Suporte', espera: '07min 30s' },
]

export const HISTORICO = {
  finalizados: 248,
  respostaMedia: '02min 10s',
  esperaMedia: '03min 45s',
  primeiraResposta: '01min 20s',
  atendimentoMedio: '11min 30s',
  /** Finalizados no período pela hora de abertura, das 08h às 18h. */
  porHora: [8, 18, 27, 22, 30, 21, 34, 28, 25, 20, 15],
  porFila: [
    { rotulo: 'Comercial', valor: 120 },
    { rotulo: 'Financeiro', valor: 80 },
    { rotulo: 'Suporte', valor: 48 },
  ] satisfies Barra[],
  porEtiqueta: [
    { rotulo: 'Segunda via', valor: 96 },
    { rotulo: 'Contrato', valor: 84 },
    { rotulo: 'Cadastro', valor: 68 },
  ] satisfies Barra[],
  desempenho: [
    {
      nome: 'Paula Martins',
      finalizados: 62,
      espera: '03min 20s',
      primeira: '01min 10s',
      resposta: '02min 00s',
      medio: '10min 40s',
    },
    {
      nome: 'Bruno Costa',
      finalizados: 54,
      espera: '04min 10s',
      primeira: '01min 30s',
      resposta: '02min 20s',
      medio: '12min 00s',
    },
    {
      nome: 'Ana Souza',
      finalizados: 51,
      espera: '03min 35s',
      primeira: '01min 15s',
      resposta: '02min 05s',
      medio: '11min 20s',
    },
    {
      nome: 'Rafael Lima',
      finalizados: 43,
      espera: '04min 00s',
      primeira: '01min 25s',
      resposta: '02min 15s',
      medio: '12min 10s',
    },
    {
      nome: 'Julia Santos',
      finalizados: 38,
      espera: '03min 50s',
      primeira: '01min 20s',
      resposta: '02min 10s',
      medio: '11min 30s',
    },
  ],
}

export const COMERCIAL = {
  contratos: 129,
  valor: 24672.82,
  meta: 50000,
  rankingValor: [
    { nome: 'Paula Martins', valor: 6113.87 },
    { nome: 'Bruno Costa', valor: 5663.94 },
    { nome: 'Ana Souza', valor: 5451.87 },
    { nome: 'Rafael Lima', valor: 4795.89 },
    { nome: 'Julia Santos', valor: 2647.25 },
  ],
  rankingQuantidade: [
    { nome: 'Paula Martins', valor: 35 },
    { nome: 'Ana Souza', valor: 29 },
    { nome: 'Bruno Costa', valor: 25 },
    { nome: 'Rafael Lima', valor: 23 },
    { nome: 'Julia Santos', valor: 17 },
  ],
  /** 12% sobre o valor recebido da primeira fatura no mês. */
  comissoes: [
    { nome: 'Julia Santos', associados: 29, recebido: 5253.05 },
    { nome: 'Bruno Costa', associados: 27, recebido: 4844.53 },
    { nome: 'Rafael Lima', associados: 24, recebido: 4782.13 },
    { nome: 'Ana Souza', associados: 20, recebido: 3047.59 },
    { nome: 'Paula Martins', associados: 10, recebido: 1435.3 },
  ],
  taxaComissao: 0.12,
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
export const reais = (valor: number) => moeda.format(valor).replace(/ /g, ' ')
export const porcento = (parte: number, total: number) =>
  `${((parte / total) * 100).toFixed(1).replace('.', ',')}%`
export const arredondar = (valor: number) => Math.round(valor * 100) / 100
