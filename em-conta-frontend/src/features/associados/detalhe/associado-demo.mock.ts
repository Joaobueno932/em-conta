import { reactive } from 'vue'

import { normalizar } from '../simulacao.mock'

/**
 * O que a página do associado mostra e o backend ainda não guarda (docs/lacunas-backend.md):
 * número do cliente, situações, equipe, tags, endereço da sede, datas do ciclo, comunicação,
 * campos personalizados, atividades, conversas, anexos, geradoras, negócios, produtos, faturas,
 * chamados e automações. Os dados ilustrativos são os das pranchas ("🧾 Associados — Detalhes e
 * cadastro") e só valem para os associados de demonstração, reconhecidos pelo nome; qualquer outro
 * associado começa vazio e a tela mostra "—" ou a lista vazia. Fica em memória: o que se registra
 * nas janelas (OV-D) vale até recarregar a página. Nada daqui fala com a API.
 */
export type SituacaoCliente = 'ATIVO' | 'AGUARDANDO_ATIVACAO' | 'EM_CONTRATACAO'
export type SituacaoContratual = 'ASSINADO' | 'PARCIAL' | 'AGUARDANDO'

export interface ItemLateral {
  titulo: string
  detalhe: string
}

export interface EnderecoSede {
  cep: string
  logradouro: string
  numero: string
  complemento: string
  bairro: string
  cidade: string
  uf: string
}

export interface Contratado {
  proposta: string
  consumo: string
  consumoNota: string
  valor: string
  valorNota: string
  desconto: string
  descontoNota: string
  vencimentos: { uc: string; dia: number }[]
}

export interface DadosPessoais {
  nascimento: string
  genero: string
  estadoCivil: string
  nacionalidade: string
  naturalidade: string
}

export interface ComplementoAssociado {
  numeroCliente: string
  /** Só PF (NA-02): dados sensíveis, fora da listagem e da exportação padrão. */
  pessoais: DadosPessoais
  /** "OP-0412": o cadastro nasceu da conversão de uma oportunidade (AD-20). */
  oportunidade: string
  conversaoEm: string
  situacao: SituacaoCliente | null
  situacaoDetalhe: string
  contratual: SituacaoContratual | null
  contratualDetalhe: string
  ucsDetalhe: string
  vendedor: string
  responsaveis: string[]
  compartilhadoCom: string[]
  tags: string[]
  origem: string
  representante: string
  telefone: string
  email: string
  emailFinanceiro: string
  concessionaria: string
  endereco: EnderecoSede
  datas: { captacao: string; assinatura: string; ativacao: string }
  comunicacao: { relatorioEmail: boolean; relatorioWhatsapp: boolean; portal: boolean }
  ultimoAcessoPortal: string
  camposPersonalizados: { nome: string; valor: string }[]
  pendencias: { documento: string; concluida: boolean }[]
  contratado: Contratado | null
  atividadesAbertas: number
  cobrancaAberta: { valor: string; vencimento: string } | null
  conversas: (ItemLateral & { situacao: string })[]
  anexos: { nome: string; tamanho: string }[]
  geradoras: ItemLateral[]
  negocios: ItemLateral[]
  produtos: ItemLateral[]
  faturasCapturadas: { capturadas: number; total: number } | null
  ultimasFaturas: string[]
  capturaAutomatica: boolean
  chamados: ItemLateral[]
  automacoes: (ItemLateral & { executada: boolean })[]
}

export function complementoVazio(): ComplementoAssociado {
  return {
    numeroCliente: '',
    pessoais: { nascimento: '', genero: '', estadoCivil: '', nacionalidade: '', naturalidade: '' },
    oportunidade: '',
    conversaoEm: '',
    situacao: null,
    situacaoDetalhe: '',
    contratual: null,
    contratualDetalhe: '',
    ucsDetalhe: '',
    vendedor: '',
    responsaveis: [],
    compartilhadoCom: [],
    tags: [],
    origem: '',
    representante: '',
    telefone: '',
    email: '',
    emailFinanceiro: '',
    concessionaria: '',
    endereco: {
      cep: '',
      logradouro: '',
      numero: '',
      complemento: '',
      bairro: '',
      cidade: '',
      uf: '',
    },
    datas: { captacao: '', assinatura: '', ativacao: '' },
    comunicacao: { relatorioEmail: false, relatorioWhatsapp: false, portal: false },
    ultimoAcessoPortal: '',
    camposPersonalizados: [],
    pendencias: [],
    contratado: null,
    atividadesAbertas: 0,
    cobrancaAberta: null,
    conversas: [],
    anexos: [],
    geradoras: [],
    negocios: [],
    produtos: [],
    faturasCapturadas: null,
    ultimasFaturas: [],
    capturaAutomatica: false,
    chamados: [],
    automacoes: [],
  }
}

/** Equipe interna que as pranchas usam (responsáveis, compartilhamento, atividades). */
export const EQUIPE_DEMO = ['Pedro Costa', 'João Silva', 'Mariana Alves', 'Ana Lima', 'João Lucas']

const AURORA_UCS = [
  ['Sede administrativa', 10],
  ['Silo 1', 10],
  ['Silo 2', 10],
  ['Galpão de máquinas', 15],
  ['Escritório da fazenda', 10],
  ['Irrigação — pivô 1', 15],
  ['Irrigação — pivô 2', 15],
  ['Casa sede', 10],
  ['Armazém norte', 10],
  ['Armazém sul', 10],
  ['Poço artesiano', 20],
  ['Ordenha', 20],
] as const

// AD-01, AD-04 e AD-07: Agropecuária Aurora.
function aurora(): ComplementoAssociado {
  return {
    ...complementoVazio(),
    numeroCliente: '282334417',
    situacao: 'ATIVO',
    situacaoDetalhe: 'Ativo desde 05/09/2026 — 1ª fatura emitida (R$ 3.987,40). Automático.',
    contratual: 'PARCIAL',
    contratualDetalhe: '2 assinados · Aditivo de UC aguardando 1 de 2 signatários.',
    ucsDetalhe: '8 faturando · 2 contratadas · 1 em contratação · 1 só com vínculo cadastral.',
    vendedor: 'Pedro Costa',
    responsaveis: ['Pedro Costa'],
    compartilhadoCom: ['João Silva', 'Mariana Alves', 'Ana Lima'],
    tags: ['Agronegócio', 'Alta prioridade'],
    origem: 'Prospecção comercial',
    representante: 'Ricardo Alves',
    telefone: '(67) 9****-4410',
    email: 'ric***@aurora.com.br',
    emailFinanceiro: 'fin***@aurora.com.br',
    concessionaria: 'Energisa MS',
    endereco: {
      cep: '79***-000',
      logradouro: 'Rodovia MS-080, km 12',
      numero: 's/n',
      complemento: '',
      bairro: 'Zona Rural',
      cidade: 'Campo Grande',
      uf: 'MS',
    },
    datas: { captacao: '12/03/2026', assinatura: '25/03/2026', ativacao: '05/09/2026' },
    comunicacao: { relatorioEmail: true, relatorioWhatsapp: false, portal: true },
    ultimoAcessoPortal: '15/10/2026',
    camposPersonalizados: [{ nome: 'Segmento', valor: 'Agronegócio — grãos' }],
    pendencias: [
      { documento: 'Comprovante de endereço da sede', concluida: false },
      { documento: 'Contrato social atualizado', concluida: false },
      { documento: 'Documento de identificação do representante', concluida: true },
      { documento: 'Cartão CNPJ', concluida: true },
    ],
    contratado: {
      proposta: 'Proposta aceita PC-2026-0311 · média de 12 UCs',
      consumo: '2.779 kWh/mês',
      consumoNota: 'Média por UC — consumo da fatura fornecida pelo associado',
      valor: 'R$ 611,90/mês',
      valorNota: 'Média por UC do valor simulado Em Conta · total previsto R$ 7.342,80',
      desconto: '14,5%',
      descontoNota: 'Média das 10 UCs com desconto definido',
      vencimentos: AURORA_UCS.map(([uc, dia]) => ({ uc, dia })),
    },
    atividadesAbertas: 2,
    cobrancaAberta: { valor: 'R$ 4.380,12', vencimento: '10/11/2026' },
    conversas: [
      { titulo: 'Ricardo Alves', detalhe: '5 mensagens · última há 2 dias', situacao: 'Aberta' },
    ],
    anexos: [
      { nome: 'cnh-representante.pdf', tamanho: '290 KB' },
      { nome: 'conta-energisa-ago.pdf', tamanho: '1.187 KB' },
      { nome: 'proposta-comercial.pdf', tamanho: '1.001 KB' },
    ],
    geradoras: [{ titulo: 'Serra Solar', detalhe: 'Potência: 1,2 MWp · vínculo cadastral' }],
    negocios: [{ titulo: 'Expansão — UC Ordenha', detalhe: 'Fase: Contrato · R$ 312,00/mês' }],
    produtos: [{ titulo: 'Energia compartilhada', detalhe: 'Desconto de 15% sobre a tarifa' }],
    faturasCapturadas: { capturadas: 8, total: 10 },
    ultimasFaturas: ['09/2026', '08/2026', '07/2026'],
    capturaAutomatica: true,
    automacoes: [
      { titulo: 'Enviar cobrança', detalhe: 'Executada em 05/10/2026, 10:11', executada: true },
      {
        titulo: 'Relatório mensal de geração',
        detalhe: 'Agendada para 01/11/2026',
        executada: false,
      },
    ],
  }
}

// AD-20 e AD-21: pessoas físicas recém-convertidas pela oportunidade OP-0412.
function convertido(telefone: string, email: string): ComplementoAssociado {
  return {
    ...complementoVazio(),
    numeroCliente: '282334590',
    oportunidade: 'OP-0412',
    conversaoEm: '19/10/2026 16:05',
    situacao: 'AGUARDANDO_ATIVACAO',
    situacaoDetalhe:
      'Associada desde 19/10/2026. Passa a Ativo com a 1ª fatura Em Conta acima de R$ 0,00.',
    contratual: 'ASSINADO',
    contratualDetalhe: 'Termo de Adesão CT-2026-0188 assinado em 19/10/2026.',
    ucsDetalhe: '1 contratada · aguardando primeira fatura.',
    vendedor: 'Pedro Costa',
    responsaveis: ['Pedro Costa'],
    origem: 'WhatsApp · oportunidade OP-0412',
    telefone,
    email,
    concessionaria: 'Energisa MS',
    datas: { captacao: '19/10/2026', assinatura: '19/10/2026', ativacao: '' },
    contratado: {
      proposta: '',
      consumo: '410 kWh/mês',
      consumoNota: '',
      valor: 'Conforme proposta PC-2026-0412 v2',
      valorNota: '',
      desconto: 'Conforme regra comercial aprovada',
      descontoNota: '',
      vencimentos: [{ uc: 'UC 6***8840', dia: 10 }],
    },
  }
}

const DEMO: Record<string, () => ComplementoAssociado> = {
  'agropecuaria aurora': aurora,
  'larissa moreira santos': () => convertido('(67) 9****-7731', 'lar***@email.com'),
  'fernando almeida': () => convertido('(67) 9****-0000', 'fer***@exemplo.com'),
}

const complementos = reactive(new Map<number, ComplementoAssociado>())

/** O complemento do associado: o da demonstração para os nomes das pranchas, vazio para os outros. */
export function complementoDo(id: number, nome: string): ComplementoAssociado {
  if (!complementos.has(id)) {
    complementos.set(id, (DEMO[normalizar(nome).trim()] ?? complementoVazio)())
  }
  return complementos.get(id) as ComplementoAssociado
}

// Registros das janelas da página (OV-D06, OV-D07, OV-D09): ficam no complemento em memória.
export function registrarAtividade(c: ComplementoAssociado) {
  c.atividadesAbertas += 1
}

export function registrarChamado(c: ComplementoAssociado, chamado: ItemLateral) {
  c.chamados.push(chamado)
}

export function definirCapturaAutomatica(c: ComplementoAssociado, ligada: boolean) {
  c.capturaAutomatica = ligada
}

/** Para os testes: volta ao estado inicial, sem nada registrado pelas janelas. */
export function reiniciarComplementosAssociado() {
  complementos.clear()
}

export const ROTULO_SITUACAO: Record<SituacaoCliente, string> = {
  ATIVO: 'Ativo',
  AGUARDANDO_ATIVACAO: 'Aguardando ativação',
  EM_CONTRATACAO: 'Em contratação',
}

/** "Campo Grande / MS" ou "—". */
export function cidadeUf(e: EnderecoSede, separador = ' / '): string {
  return e.cidade ? `${e.cidade}${e.uf ? `${separador}${e.uf}` : ''}` : '—'
}

/** "Rodovia MS-080, km 12 · Zona Rural · Campo Grande/MS", só com as partes preenchidas. */
export function enderecoResumido(e: EnderecoSede): string {
  const partes = [e.logradouro, e.bairro, e.cidade ? cidadeUf(e, '/') : ''].filter(Boolean)
  return partes.join(' · ') || '—'
}

// Opções das janelas de vínculo (OV-D02 a OV-D04): o catálogo ilustrativo das pranchas.
export const GERADORAS_DEMO: ItemLateral[] = [
  { titulo: 'Vale Verde', detalhe: '2,0 MWp · Terenos/MS' },
  { titulo: 'Sol Nascente', detalhe: '1,6 MWp · Sidrolândia/MS' },
  { titulo: 'Boa Energia', detalhe: '0,9 MWp · Campo Grande/MS' },
]
export const NEGOCIOS_DEMO: ItemLateral[] = [
  { titulo: 'Expansão — Armazéns', detalhe: 'Fase: Proposta · R$ 540,00/mês' },
  { titulo: 'Renovação 2027', detalhe: 'Fase: Qualificação' },
]
export const PRODUTOS_DEMO: ItemLateral[] = [
  { titulo: 'Monitoramento premium', detalhe: 'Relatórios semanais de geração' },
  { titulo: 'Gestão de faturas', detalhe: 'Captura e conferência mensal' },
]
export const PROPOSTAS_DEMO = ['PC-2026-0311 · Expansão — Armazéns']
/** UCs sem associado de OV-D05 (o backend só cria UC já dentro de um associado). */
export const UCS_LIVRES_DEMO: ItemLateral[] = [
  {
    titulo: 'UC 6***2450 · Secador de grãos',
    detalhe: 'Instalação D62***2450 · Energisa MS · sem associado',
  },
  {
    titulo: 'UC 6***2451 · Refeitório',
    detalhe: 'Instalação D62***2451 · Energisa MS · sem associado',
  },
]
