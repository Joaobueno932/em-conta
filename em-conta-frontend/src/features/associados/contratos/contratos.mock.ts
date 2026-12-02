/**
 * Contratos de demonstração (pranchas "📄 Associados — Contratos", CT-01 a CT-09). O backend ainda não
 * tem contratos nem assinatura eletrônica: esta é a única fonte dos dados das telas de contratos até
 * o endpoint existir (lacuna registrada em docs/lacunas-backend.md). As linhas visíveis nos quadros
 * vêm do protótipo, na mesma ordem; o restante completa os totais dos indicadores (128 = 96 + 28 + 4)
 * com cadastros ilustrativos.
 */
import { normalizar, paginar, responder, type Pagina } from '../simulacao.mock'

export type SituacaoAssinatura = 'ASSINADO' | 'AGUARDANDO' | 'PARCIAL' | 'RECUSADO' | 'CANCELADO'
export type AbaContratos = 'todos' | 'assinados' | 'aguardando' | 'recusados'
export type OrdemContratos = '' | 'criado' | 'concluido'

export interface ContratoResumo {
  id: number
  documento: string
  associado: string
  situacao: SituacaoAssinatura
  assinaturas: number
  signatarios: number
  criadoEm: string
  concluidoEm: string | null
}

export interface Signatario {
  nome: string
  papel: string
  /** E-mail mascarado, mostrado na janela "Signatários" (OV-C05) no lugar da empresa. */
  contato?: string
  assinadoEm: string | null
}

export type TipoEvento = 'GERADO' | 'ENVIADO' | 'VISUALIZADO' | 'ASSINADO' | 'CONCLUIDO'

export interface EventoContrato {
  tipo: TipoEvento
  titulo: string
  detalhe: string
  em: string
}

export interface UcContrato {
  nome: string
  numero: string
  situacao: 'EM_CONTRATACAO' | 'CONTRATADA' | 'FATURANDO'
}

export interface ContratoDetalhe extends ContratoResumo {
  /** CPF ou CNPJ mascarado do associado, impresso no documento (OV-C06). */
  documentoAssociado?: string
  criadoPor: string
  modelo: string
  versao: number
  link: string | null
  pessoas: Signatario[]
  eventos: EventoContrato[]
  ucs: UcContrato[]
}

export interface FiltroContratos {
  aba: AbaContratos
  /** Situações escolhidas no popover (OV-C01); vazio segue a aba. */
  situacoes: SituacaoAssinatura[]
  /** Tipos de documento ("Aditivo de UC" inclui "Aditivo de UC — Ordenha"); vazio não limita. */
  documentos: string[]
  /** Período de criação, datas ISO inclusivas; vazio não limita. */
  de: string
  ate: string
  busca: string
  ordem: OrdemContratos
  pagina: number
  tamanho: number
}

export interface Contagens {
  todos: number
  assinados: number
  aguardando: number
  recusados: number
}

export const TAMANHOS_PAGINA_CONTRATOS = [8, 16, 32] as const

type Linha = Omit<ContratoResumo, 'id'>
const linha = (
  documento: string,
  associado: string,
  situacao: SituacaoAssinatura,
  assinaturas: number,
  signatarios: number,
  criadoEm: string,
  concluidoEm: string | null = null,
): Linha => ({ documento, associado, situacao, assinaturas, signatarios, criadoEm, concluidoEm })

// Ordem dos quadros: as oito linhas de "Todos" (CT-01) e, em seguida, as que só aparecem nas abas.
const DO_PROTOTIPO: Linha[] = [
  linha('Termo de Adesão', 'Prefeitura de Maracaju', 'ASSINADO', 2, 2, '2026-10-13', '2026-10-15'),
  linha('Termo de Cancelamento', 'Comércio São Jorge', 'AGUARDANDO', 0, 2, '2026-10-16'),
  linha('Aditivo de UC', 'Hospital Vida', 'ASSINADO', 3, 3, '2026-10-08', '2026-10-10'),
  linha('Aditivo de UC — Ordenha', 'Agropecuária Aurora', 'PARCIAL', 1, 2, '2026-10-16'),
  linha('Termo de Adesão', 'Roberto Nunes Teixeira', 'AGUARDANDO', 0, 2, '2026-10-17'),
  linha('Termo de Adesão', 'Posto Avenida', 'RECUSADO', 0, 2, '2026-10-12'),
  linha('Termo de Adesão', 'Juliana Martins Rocha', 'ASSINADO', 1, 1, '2026-10-17', '2026-10-17'),
  linha('Termo de Adesão', 'Clínica Santa Rita', 'PARCIAL', 2, 3, '2026-10-15'),
  linha('Termo de Adesão', 'Fazenda São Miguel', 'ASSINADO', 2, 2, '2026-10-02', '2026-10-04'),
  linha(
    'Termo de Adesão',
    'Prefeitura de Sidrolândia',
    'ASSINADO',
    2,
    2,
    '2026-09-30',
    '2026-10-02',
  ),
  linha('Termo de Adesão', 'Carlos Eduardo Ramos', 'ASSINADO', 1, 1, '2026-09-29', '2026-09-29'),
  linha('Aditivo de UC', 'Indústria Campo Verde', 'ASSINADO', 2, 2, '2026-09-25', '2026-09-26'),
  linha('Termo de Adesão', 'Escola Novo Saber', 'ASSINADO', 2, 2, '2026-09-05', '2026-09-07'),
  linha('Aditivo de UC — UC 4', 'Supermercado Central', 'PARCIAL', 1, 2, '2026-10-14'),
  linha('Termo de Adesão', 'Construtora Horizonte', 'AGUARDANDO', 0, 2, '2026-10-13'),
  linha('Termo de Adesão', 'Padaria Pão Dourado', 'AGUARDANDO', 0, 1, '2026-10-11'),
  linha('Aditivo de UC', 'Colégio Esperança', 'AGUARDANDO', 0, 2, '2026-10-09'),
  linha('Termo de Adesão', 'Mercado Bom Preço', 'RECUSADO', 0, 2, '2026-10-06'),
  linha('Aditivo de UC', 'Auto Peças Brasil', 'RECUSADO', 1, 2, '2026-09-28'),
  linha('Termo de Adesão', 'Academia Corpo Ativo', 'RECUSADO', 0, 1, '2026-09-21'),
]

function dataAnterior(dias: number): string {
  const d = new Date(Date.UTC(2026, 8, 4) - dias * 86_400_000)
  return d.toISOString().slice(0, 10)
}

function complementos(): Linha[] {
  // O toast de CT-06 cita o Termo de Adesão já assinado da Agropecuária Aurora: ele fica aqui, com
  // as datas e o aditivo de agosto da aba Contratos da página do associado (AD-03).
  const extras: Linha[] = [
    linha('Termo de Adesão', 'Agropecuária Aurora', 'ASSINADO', 2, 2, '2026-03-22', '2026-03-25'),
    linha('Aditivo de UC', 'Agropecuária Aurora', 'ASSINADO', 2, 2, '2026-08-10', '2026-08-12'),
    // AD-20 e AD-21: o Termo de Adesão CT-2026-0188 assinado na conversão da oportunidade OP-0412.
    linha(
      'Termo de Adesão',
      'Larissa Moreira Santos',
      'ASSINADO',
      2,
      2,
      '2026-10-19',
      '2026-10-19',
    ),
    linha('Termo de Adesão', 'Fernando Almeida', 'ASSINADO', 2, 2, '2026-10-19', '2026-10-19'),
  ]
  for (let i = 1; extras.length < 88; i++) {
    const criado = dataAnterior(i)
    extras.push(
      linha('Termo de Adesão', `Associado ilustrativo ${i}`, 'ASSINADO', 2, 2, criado, criado),
    )
  }
  for (let i = 1; i <= 20; i++) {
    extras.push(
      linha('Termo de Adesão', `Associado ilustrativo A${i}`, 'AGUARDANDO', 0, 2, dataAnterior(i)),
    )
  }
  return extras
}

function criarBase(): ContratoResumo[] {
  return [...DO_PROTOTIPO, ...complementos()].map((l, i) => ({ id: i + 1, ...l }))
}

let contratos = criarBase()

/** Volta os dados ao estado inicial (testes). */
export function reiniciarContratosDemo() {
  contratos = criarBase()
  cancelamentos.clear()
}

const NA_ABA: Record<AbaContratos, (s: SituacaoAssinatura) => boolean> = {
  todos: () => true,
  assinados: (s) => s === 'ASSINADO',
  aguardando: (s) => s === 'AGUARDANDO' || s === 'PARCIAL',
  recusados: (s) => s === 'RECUSADO',
}

function contar(): Contagens {
  const quantos = (aba: AbaContratos) => contratos.filter((c) => NA_ABA[aba](c.situacao)).length
  return {
    todos: contratos.length,
    assinados: quantos('assinados'),
    aguardando: quantos('aguardando'),
    recusados: quantos('recusados'),
  }
}

export const SITUACOES_DA_ABA: Record<AbaContratos, SituacaoAssinatura[]> = {
  todos: [],
  assinados: ['ASSINADO'],
  aguardando: ['AGUARDANDO', 'PARCIAL'],
  recusados: ['RECUSADO'],
}

export const TIPOS_DOCUMENTO = ['Termo de Adesão', 'Aditivo de UC', 'Termo de Cancelamento']

function filtrar(filtro: Omit<FiltroContratos, 'ordem' | 'pagina' | 'tamanho'>) {
  const termo = normalizar(filtro.busca.trim())
  return contratos.filter(
    (c) =>
      (filtro.situacoes.length
        ? filtro.situacoes.includes(c.situacao)
        : NA_ABA[filtro.aba](c.situacao)) &&
      (!filtro.documentos.length || filtro.documentos.some((d) => c.documento.startsWith(d))) &&
      (!filtro.de || c.criadoEm >= filtro.de) &&
      (!filtro.ate || c.criadoEm <= filtro.ate) &&
      (!termo || normalizar(`${c.documento} ${c.associado}`).includes(termo)),
  )
}

export function listarContratos(
  filtro: FiltroContratos,
): Promise<Pagina<ContratoResumo> & { contagens: Contagens }> {
  return responder(() => {
    let lista = filtrar(filtro)
    if (filtro.ordem === 'criado') {
      lista = [...lista].sort((a, b) => b.criadoEm.localeCompare(a.criadoEm))
    } else if (filtro.ordem === 'concluido') {
      lista = [...lista].sort((a, b) => (b.concluidoEm ?? '').localeCompare(a.concluidoEm ?? ''))
    }
    return { ...paginar(lista, filtro.pagina, filtro.tamanho), contagens: contar() }
  })
}

// Detalhes dos dois contratos abertos nos quadros (CT-07 e CT-08); os demais seguem o mesmo molde.
const DETALHES: Record<string, Omit<ContratoDetalhe, keyof ContratoResumo>> = {
  'Agropecuária Aurora|Aditivo de UC — Ordenha': {
    documentoAssociado: 'CNPJ 22.333.***/0001-55',
    criadoPor: 'Pedro Costa',
    modelo: 'Aditivo de UC',
    versao: 3,
    link: 'https://assina.exemplo/d/k7Q2m9Xa',
    pessoas: [
      {
        nome: 'Ricardo Alves',
        papel: 'Representante legal · Agropecuária Aurora',
        contato: 'ric***@aurora.com.br',
        assinadoEm: '2026-10-18T16:42',
      },
      { nome: 'Pedro Costa', papel: 'Responsável · Em Conta', assinadoEm: null },
    ],
    eventos: [
      {
        tipo: 'ASSINADO',
        titulo: 'Assinado por Ricardo Alves',
        detalhe: 'Representante legal · via sistema de assinatura',
        em: '2026-10-18T16:42',
      },
      {
        tipo: 'VISUALIZADO',
        titulo: 'Documento visualizado',
        detalhe: 'Ricardo Alves abriu o link de assinatura',
        em: '2026-10-18T16:30',
      },
      {
        tipo: 'ENVIADO',
        titulo: 'Enviado para assinatura',
        detalhe: '2 signatários notificados',
        em: '2026-10-16T10:05',
      },
      {
        tipo: 'GERADO',
        titulo: 'Documento gerado',
        detalhe: 'Modelo “Aditivo de UC” · versão 3',
        em: '2026-10-16T10:02',
      },
    ],
    ucs: [{ nome: 'Ordenha', numero: 'UC 6***4817', situacao: 'EM_CONTRATACAO' }],
  },
  'Prefeitura de Maracaju|Termo de Adesão': {
    documentoAssociado: 'CNPJ 12.345.***/0001-90',
    criadoPor: 'João Silva',
    modelo: 'Termo de Adesão',
    versao: 5,
    link: null,
    pessoas: [
      {
        nome: 'Marcos Lima',
        papel: 'Prefeito · Prefeitura de Maracaju',
        assinadoEm: '2026-10-15T09:12',
      },
      { nome: 'João Silva', papel: 'Responsável · Em Conta', assinadoEm: '2026-10-14T17:40' },
    ],
    eventos: [
      {
        tipo: 'CONCLUIDO',
        titulo: 'Assinaturas concluídas',
        detalhe: 'Documento assinado e evidências disponíveis',
        em: '2026-10-15T09:12',
      },
      {
        tipo: 'ASSINADO',
        titulo: 'Assinado por João Silva',
        detalhe: 'Responsável · Em Conta',
        em: '2026-10-14T17:40',
      },
      {
        tipo: 'ENVIADO',
        titulo: 'Enviado para assinatura',
        detalhe: '2 signatários notificados',
        em: '2026-10-13T15:20',
      },
      {
        tipo: 'GERADO',
        titulo: 'Documento gerado',
        detalhe: 'Modelo “Termo de Adesão” · versão 5 · 3 de 8 UCs',
        em: '2026-10-13T15:18',
      },
    ],
    ucs: [
      { nome: 'Paço municipal', numero: 'UC 6***1021', situacao: 'FATURANDO' },
      { nome: 'Escola municipal Centro', numero: 'UC 6***1150', situacao: 'FATURANDO' },
      { nome: 'UBS Vila Juquita', numero: 'UC 6***1207', situacao: 'CONTRATADA' },
    ],
  },
}

function detalheIlustrativo(c: ContratoResumo): Omit<ContratoDetalhe, keyof ContratoResumo> {
  const modelo = c.documento.startsWith('Aditivo') ? 'Aditivo de UC' : c.documento
  const pessoas: Signatario[] = Array.from({ length: c.signatarios }, (_, i) => ({
    nome: i === c.signatarios - 1 && c.signatarios > 1 ? 'Pedro Costa' : `Signatário ${i + 1}`,
    papel:
      i === c.signatarios - 1 && c.signatarios > 1
        ? 'Responsável · Em Conta'
        : `Representante · ${c.associado}`,
    assinadoEm: i < c.assinaturas ? `${c.concluidoEm ?? c.criadoEm}T10:00` : null,
  }))
  const eventos: EventoContrato[] = [
    {
      tipo: 'ENVIADO',
      titulo: 'Enviado para assinatura',
      detalhe: `${c.signatarios} ${c.signatarios === 1 ? 'signatário notificado' : 'signatários notificados'}`,
      em: `${c.criadoEm}T09:05`,
    },
    {
      tipo: 'GERADO',
      titulo: 'Documento gerado',
      detalhe: `Modelo “${modelo}” · versão 1`,
      em: `${c.criadoEm}T09:02`,
    },
  ]
  if (c.situacao === 'ASSINADO') {
    eventos.unshift({
      tipo: 'CONCLUIDO',
      titulo: 'Assinaturas concluídas',
      detalhe: 'Documento assinado e evidências disponíveis',
      em: `${c.concluidoEm ?? c.criadoEm}T10:00`,
    })
  }
  return {
    criadoPor: 'Pedro Costa',
    modelo,
    versao: 1,
    link:
      c.situacao === 'AGUARDANDO' || c.situacao === 'PARCIAL'
        ? `https://assina.exemplo/d/demo${c.id}`
        : null,
    pessoas,
    eventos,
    ucs: [
      {
        nome: 'UC principal',
        numero: 'UC 6***0000',
        situacao: c.situacao === 'ASSINADO' ? 'CONTRATADA' : 'EM_CONTRATACAO',
      },
    ],
  }
}

export function obterContrato(id: number): Promise<ContratoDetalhe | null> {
  return responder(() => {
    const c = contratos.find((x) => x.id === id)
    if (!c) return null
    const extra = DETALHES[`${c.associado}|${c.documento}`] ?? detalheIlustrativo(c)
    return { ...c, ...extra, link: c.situacao === 'CANCELADO' ? null : extra.link }
  })
}

/** Totais da exportação (OV-C09): todos os contratos e os da busca e dos filtros atuais. */
export function contarParaExportacao(
  filtro: FiltroContratos,
): Promise<{ todos: number; atuais: number }> {
  return responder(() => ({ todos: contratos.length, atuais: filtrar(filtro).length }))
}

/**
 * Motivos do cancelamento (OV-C07). O quadro mostra só "Dados do documento incorretos"; os demais
 * são a lista provisória até o backend definir a sua (docs/lacunas-backend.md).
 */
export const MOTIVOS_CANCELAMENTO = [
  'Dados do documento incorretos',
  'Signatário incorreto',
  'Documento enviado em duplicidade',
  'Associado desistiu da adesão',
  'Outro motivo',
]

const cancelamentos = new Map<number, { motivo: string; observacao: string }>()

/** Cancela a solicitação de assinatura (só enquanto aguarda assinatura), guardando o motivo. */
export function cancelarSolicitacao(
  id: number,
  motivo: string,
  observacao = '',
): Promise<ContratoResumo> {
  return responder(() => {
    const c = contratos.find((x) => x.id === id)
    if (!c || (c.situacao !== 'AGUARDANDO' && c.situacao !== 'PARCIAL')) {
      throw new Error('Esta solicitação não está mais aguardando assinatura.')
    }
    c.situacao = 'CANCELADO'
    cancelamentos.set(id, { motivo, observacao: observacao.trim() })
    return { ...c }
  })
}

/** Inclui no topo da lista o contrato enviado pelo assistente de Novo contrato. */
export function registrarContrato(novo: Omit<ContratoResumo, 'id'>): ContratoResumo {
  const contrato = { id: Math.max(...contratos.map((c) => c.id)) + 1, ...novo }
  contratos = [contrato, ...contratos]
  return { ...contrato }
}

/** Contratos de um associado, do mais antigo ao mais novo (aba Contratos da página, AD-03). */
export function contratosDoAssociado(associado: string): ContratoResumo[] {
  const alvo = normalizar(associado)
  return contratos
    .filter((c) => normalizar(c.associado) === alvo)
    .sort((a, b) => a.criadoEm.localeCompare(b.criadoEm))
    .map((c) => ({ ...c }))
}

/** "O Termo de Adesão já assinado continua vigente." quando o associado tem um. */
export function temAdesaoAssinada(associado: string): boolean {
  return contratos.some(
    (c) =>
      c.associado === associado && c.documento === 'Termo de Adesão' && c.situacao === 'ASSINADO',
  )
}

export const chavesContratos = {
  todos: ['contratos-demo'] as const,
  lista: (filtro: FiltroContratos) => ['contratos-demo', 'lista', filtro] as const,
  exportacao: (filtro: FiltroContratos) => ['contratos-demo', 'exportacao', filtro] as const,
  detalhe: (id: number) => ['contratos-demo', 'detalhe', id] as const,
}
