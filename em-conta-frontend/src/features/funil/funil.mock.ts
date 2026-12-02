import { agoraDemo, responder } from '@/features/associados/simulacao.mock'

/**
 * Funil de vendas (FV, OP, DO e OV-V), sem endpoint (docs/lacunas-backend.md). Cada coluna mostra os
 * cards do quadro; os demais da contagem são ilustrativos ("+ N cards"). Antes da assinatura o
 * potencial cliente não aparece em Associados; a conversão é automática quando todas as assinaturas
 * exigidas são concluídas — nunca por arraste.
 */
export type Etapa =
  'OPORTUNIDADE' | 'NEGOCIACAO' | 'PENDENTE' | 'ASSOCIADO' | 'PERDIDO' | 'NAO_ENCAIXA'
export type Origem = 'WhatsApp' | 'LP NOVO' | 'Indicação'

export const ETAPAS: { valor: Etapa; rotulo: string; resultado?: boolean }[] = [
  { valor: 'OPORTUNIDADE', rotulo: 'Oportunidades' },
  { valor: 'NEGOCIACAO', rotulo: 'Em negociação' },
  { valor: 'PENDENTE', rotulo: 'Pendente assinatura' },
  { valor: 'ASSOCIADO', rotulo: 'Associados', resultado: true },
  { valor: 'PERDIDO', rotulo: 'Perdido', resultado: true },
  { valor: 'NAO_ENCAIXA', rotulo: 'Não se encaixa', resultado: true },
]
export const ORIGENS: Origem[] = ['WhatsApp', 'LP NOVO', 'Indicação']
export const RESPONSAVEIS_FUNIL = ['Pedro Costa', 'Mariana Alves']
export const MOTIVOS_PERDA = [
  'Economia considerada insuficiente',
  'Sem retorno do contato',
  'Desistiu antes da assinatura',
  'Optou por outra empresa',
]
export const CRITERIOS = [
  'Consumo médio mínimo de 155 kWh',
  'Sem benefício social na conta',
  'Concessionária / região atendida',
  'Sem geração/injeção incompatível',
]
/** Rótulos do card "Não se encaixam" da visão geral, na ordem de CRITERIOS. */
const CRITERIOS_RESUMO = [
  'Consumo médio abaixo de 155 kWh',
  'Benefício social na conta',
  'Concessionária ou região não atendida',
  'Geração/injeção incompatível',
]

export interface Tarefa {
  id: number
  titulo: string
  prazo: string
  responsavel: string
  concluida?: string
  descricao?: string
}
export interface Evento {
  tipo: 'Alteração' | 'Nota' | 'WhatsApp' | 'Atividade'
  texto: string
  hora: string
  corpo?: string
}
export interface Criterio {
  titulo: string
  detalhe: string
  resultado: 'ATENDE' | 'INSUFICIENTE' | 'NAO_ATENDE'
}
export interface Contrato {
  codigo: string
  modelo: string
  assinaturas: number
  exigidas: number
  envio: 'PROCESSANDO' | 'ENVIADO' | 'FALHA'
}

export interface Oportunidade {
  id: number
  codigo: string
  nome: string
  feminino: boolean
  origem: Origem
  conversa?: string
  responsavel: string | null
  etapa: Etapa
  entrada: string
  desde: string
  cpf: string
  telefone: string
  email: string
  ucs: { uc: string; nome: string; endereco: string }[]
  criterios: Criterio[]
  proposta?: { codigo: string; situacao: string; consumo: string }
  contrato?: Contrato
  tarefas: Tarefa[]
  historico: Evento[]
  /** Linha de alerta do card ("Dados insuficientes: falta fatura"). */
  pendencia?: string
  resultado?: { data: string; texto: string }
  /** Criada na demonstração: soma às contagens ilustrativas do funil. */
  nova?: boolean
}

const HOJE = '19/10/2026'
const atende = (titulo: string, detalhe: string): Criterio => ({
  titulo,
  detalhe,
  resultado: 'ATENDE',
})
const CRITERIOS_OK: Criterio[] = [
  atende('Concessionária / região atendida', 'Energisa MS · Campo Grande/MS'),
  atende('Sem benefício social na conta', 'Fatura 09/2026 sem tarifa social'),
  atende('Consumo médio mínimo de 155 kWh', '410 kWh/mês · média das últimas faturas'),
  atende('Sem geração/injeção incompatível', 'Sem geração própria na UC'),
]
const AGUARDANDO_FATURA: Criterio[] = [
  atende('Concessionária / região atendida', 'Energisa MS · Campo Grande/MS'),
  ...CRITERIOS.filter((c) => !c.startsWith('Concessionária')).map((titulo): Criterio => ({
    titulo,
    detalhe: 'Aguardando fatura para verificar',
    resultado: 'INSUFICIENTE',
  })),
]

type Semente = Omit<
  Oportunidade,
  'id' | 'cpf' | 'telefone' | 'email' | 'ucs' | 'criterios' | 'tarefas' | 'historico' | 'feminino'
> &
  Partial<
    Pick<
      Oportunidade,
      'cpf' | 'telefone' | 'email' | 'ucs' | 'criterios' | 'tarefas' | 'historico' | 'feminino'
    >
  >

const tarefa = (titulo: string, prazo: string, responsavel = 'Pedro Costa'): Tarefa => ({
  id: 0,
  titulo,
  prazo,
  responsavel,
})

const SEMENTES: Semente[] = [
  {
    codigo: 'OP-0410',
    nome: 'Bruno Henrique Teles',
    origem: 'LP NOVO',
    responsavel: null,
    etapa: 'OPORTUNIDADE',
    entrada: '18/10/2026',
    desde: '18/10/2026 09:10',
    pendencia: 'Dados insuficientes: falta fatura',
    criterios: AGUARDANDO_FATURA,
  },
  {
    codigo: 'OP-0408',
    nome: 'Camila Duarte Rocha',
    feminino: true,
    origem: 'WhatsApp',
    responsavel: null,
    etapa: 'OPORTUNIDADE',
    entrada: '17/10/2026',
    desde: '17/10/2026 15:20',
    tarefas: [tarefa('Primeiro contato', '20/10/2026', 'João Lucas')],
  },
  {
    codigo: 'OP-0405',
    nome: 'Rodrigo Alves Nunes',
    origem: 'Indicação',
    responsavel: null,
    etapa: 'OPORTUNIDADE',
    entrada: '16/10/2026',
    desde: '16/10/2026 11:00',
    tarefas: [tarefa('Primeiro contato', '18/10/2026', 'João Lucas')],
  },
  {
    codigo: 'OP-0377',
    nome: 'Diego Ramos Vieira',
    origem: 'WhatsApp',
    responsavel: 'Mariana Alves',
    etapa: 'NEGOCIACAO',
    entrada: '03/10/2026',
    desde: '07/10/2026 10:00',
    tarefas: [tarefa('Retornar ligação', '17/10/2026', 'Mariana Alves')],
    criterios: CRITERIOS_OK,
  },
  {
    codigo: 'OP-0399',
    nome: 'Sônia Regina Prado',
    feminino: true,
    origem: 'LP NOVO',
    responsavel: 'Pedro Costa',
    etapa: 'NEGOCIACAO',
    entrada: '12/10/2026',
    desde: '16/10/2026 14:00',
    pendencia: 'Consumo informado: 120 kWh/mês',
    criterios: [
      atende('Concessionária / região atendida', 'Energisa MS · Campo Grande/MS'),
      atende('Sem benefício social na conta', 'Fatura 09/2026 sem tarifa social'),
      {
        titulo: 'Consumo médio mínimo de 155 kWh',
        detalhe: '120 kWh/mês · média das últimas faturas',
        resultado: 'NAO_ATENDE',
      },
      atende('Sem geração/injeção incompatível', 'Sem geração própria na UC'),
    ],
  },
  {
    codigo: 'OP-0391',
    nome: 'Tiago Martins Reis',
    origem: 'Indicação',
    responsavel: 'Pedro Costa',
    etapa: 'NEGOCIACAO',
    entrada: '08/10/2026',
    desde: '13/10/2026 09:30',
    tarefas: [tarefa('Enviar proposta', '21/10/2026')],
    criterios: CRITERIOS_OK,
  },
  {
    codigo: 'OP-0368',
    nome: 'Aline Souza Campos',
    feminino: true,
    origem: 'WhatsApp',
    responsavel: 'Pedro Costa',
    etapa: 'PENDENTE',
    entrada: '01/10/2026',
    desde: '15/10/2026 10:00',
    criterios: CRITERIOS_OK,
    contrato: {
      codigo: 'CT-2026-0181',
      modelo: 'Termo de Adesão PF · v3',
      assinaturas: 1,
      exigidas: 2,
      envio: 'ENVIADO',
    },
    pendencia: 'Assinatura parcial · 1 de 2',
  },
  {
    codigo: 'OP-0372',
    nome: 'Marcos Vinícius Lopes',
    origem: 'LP NOVO',
    responsavel: 'Mariana Alves',
    etapa: 'PENDENTE',
    entrada: '02/10/2026',
    desde: '17/10/2026 16:00',
    tarefas: [tarefa('Reenviar contrato', '20/10/2026', 'Mariana Alves')],
    criterios: CRITERIOS_OK,
    contrato: {
      codigo: 'CT-2026-0184',
      modelo: 'Termo de Adesão PF · v3',
      assinaturas: 0,
      exigidas: 2,
      envio: 'FALHA',
    },
    pendencia: 'Falha no envio para assinatura',
  },
  {
    codigo: 'OP-0381',
    nome: 'Paula Cristina Freitas',
    feminino: true,
    origem: 'Indicação',
    responsavel: 'Pedro Costa',
    etapa: 'PENDENTE',
    entrada: '05/10/2026',
    desde: '18/10/2026 09:00',
    criterios: CRITERIOS_OK,
    contrato: {
      codigo: 'CT-2026-0186',
      modelo: 'Termo de Adesão PF · v3',
      assinaturas: 0,
      exigidas: 2,
      envio: 'ENVIADO',
    },
    pendencia: 'Aguardando assinaturas · enviado 18/10',
  },
  {
    codigo: 'OP-0359',
    nome: 'Henrique Batista Melo',
    origem: 'WhatsApp',
    responsavel: 'Pedro Costa',
    etapa: 'ASSOCIADO',
    entrada: '26/09/2026',
    desde: '17/10/2026 15:00',
    criterios: CRITERIOS_OK,
    resultado: { data: '17/10/2026', texto: 'Ver associado · aguardando 1ª fatura' },
  },
  {
    codigo: 'OP-0352',
    nome: 'Vanessa Lima Prado',
    feminino: true,
    origem: 'Indicação',
    responsavel: 'Mariana Alves',
    etapa: 'ASSOCIADO',
    entrada: '22/09/2026',
    desde: '15/10/2026 11:00',
    criterios: CRITERIOS_OK,
    resultado: { data: '15/10/2026', texto: 'Ver associado · aguardando 1ª fatura' },
  },
  {
    codigo: 'OP-0361',
    nome: 'Gilberto Nunes Farias',
    origem: 'WhatsApp',
    responsavel: 'Mariana Alves',
    etapa: 'PERDIDO',
    entrada: '28/09/2026',
    desde: '16/10/2026 10:00',
    resultado: { data: '16/10/2026', texto: 'Motivo: economia considerada insuficiente' },
  },
  {
    codigo: 'OP-0355',
    nome: 'Raquel Torres Lima',
    feminino: true,
    origem: 'LP NOVO',
    responsavel: 'Pedro Costa',
    etapa: 'PERDIDO',
    entrada: '25/09/2026',
    desde: '13/10/2026 10:00',
    resultado: { data: '13/10/2026', texto: 'Motivo: sem retorno do contato' },
  },
  {
    codigo: 'OP-0364',
    nome: 'Elaine Matos Silva',
    feminino: true,
    origem: 'LP NOVO',
    responsavel: 'Pedro Costa',
    etapa: 'NAO_ENCAIXA',
    entrada: '29/09/2026',
    desde: '15/10/2026 10:00',
    resultado: { data: '15/10/2026', texto: 'Critério: consumo médio de 98 kWh' },
  },
  {
    codigo: 'OP-0350',
    nome: 'Fernando Dias Costa',
    origem: 'WhatsApp',
    responsavel: 'Mariana Alves',
    etapa: 'NAO_ENCAIXA',
    entrada: '21/09/2026',
    desde: '11/10/2026 10:00',
    resultado: { data: '11/10/2026', texto: 'Critério: benefício social na conta' },
  },
]

/** Contagens do quadro (OP-01) e da visão geral (FV-01): os cards acima mais os ilustrativos. */
const TOTAIS: Record<Etapa, number> = {
  OPORTUNIDADE: 18,
  NEGOCIACAO: 20,
  PENDENTE: 12,
  ASSOCIADO: 35,
  PERDIDO: 20,
  NAO_ENCAIXA: 15,
}
const ALCANCARAM = { NEGOCIACAO: 90, PENDENTE: 50 }
const PERDAS_BASE = [7, 6, 4, 3]
const NAO_ENCAIXA_BASE = [7, 4, 3, 1]

let oportunidades: Oportunidade[] = []
let ocultos: Record<Etapa, number> = { ...TOTAIS }
let perdas = [...PERDAS_BASE]
let naoEncaixa = [...NAO_ENCAIXA_BASE]
let proximoId = 1
let proximoNumero = 412
let proximaTarefa = 1

export function reiniciarFunilDemo() {
  proximoId = 1
  proximoNumero = 412
  proximaTarefa = 1
  perdas = [...PERDAS_BASE]
  naoEncaixa = [...NAO_ENCAIXA_BASE]
  oportunidades = SEMENTES.map((s, i) => ({
    feminino: false,
    cpf: `***.***.${String(300 + i * 37).slice(-3)}-**`,
    telefone: `(67) 9****-${String(4100 + i * 113).slice(-4)}`,
    email: `${s.nome.slice(0, 3).toLowerCase()}***@email.com`,
    ucs: [
      {
        uc: `6***${String(5100 + i * 71).slice(-4)}`,
        nome: 'Residência',
        endereco: 'Energisa MS · Campo Grande/MS',
      },
    ],
    criterios: CRITERIOS_OK,
    historico: [
      { tipo: 'Alteração', texto: `Oportunidade criada (${s.origem})`, hora: `${s.entrada} 09:00` },
    ],
    ...s,
    proposta:
      s.etapa !== 'OPORTUNIDADE' && (s.criterios ?? CRITERIOS_OK) === CRITERIOS_OK
        ? {
            codigo: `PC-2026-${s.codigo.slice(3)}`,
            situacao: `Aceita em ${s.entrada}`,
            consumo: '410 kWh/mês',
          }
        : undefined,
    tarefas: (s.tarefas ?? []).map((t) => ({ ...t, id: proximaTarefa++ })),
    id: proximoId++,
  }))
  ocultos = { ...TOTAIS }
  for (const o of oportunidades) ocultos[o.etapa]--
}
reiniciarFunilDemo()

const paraData = (br: string) => {
  const [d, m, a] = br.slice(0, 10).split('/').map(Number)
  return new Date(a!, m! - 1, d!)
}
export const diasDesde = (br: string) =>
  Math.max(0, Math.round((paraData(HOJE).getTime() - paraData(br).getTime()) / 86400000))
export const contagem = (etapa: Etapa) =>
  ocultos[etapa] + oportunidades.filter((o) => o.etapa === etapa).length
export const ocultosDe = (etapa: Etapa) => ocultos[etapa]
export const rotuloEtapa = (e: Etapa) => ETAPAS.find((x) => x.valor === e)!.rotulo
export const abertas = () =>
  contagem('OPORTUNIDADE') + contagem('NEGOCIACAO') + contagem('PENDENTE')

export interface FiltroOportunidades {
  busca: string
  etapas: Etapa[]
  origens: Origem[]
  responsaveis: string[]
  tarefas: ('PENDENTE' | 'VENCIDA')[]
}

const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
export const tarefaAberta = (o: Oportunidade) => o.tarefas.find((t) => !t.concluida)
export const vencida = (t: Tarefa) => paraData(t.prazo) < paraData(HOJE)

export function listarOportunidades(f: FiltroOportunidades) {
  return responder(() => {
    const termo = normalizar(f.busca.trim())
    const digitos = f.busca.replace(/\D/g, '')
    return oportunidades.filter((o) => {
      const t = tarefaAberta(o)
      return (
        (!termo ||
          normalizar(`${o.nome} ${o.codigo}`).includes(termo) ||
          (digitos.length >= 4 && o.telefone.replace(/\D/g, '').includes(digitos))) &&
        (!f.etapas.length || f.etapas.includes(o.etapa)) &&
        (!f.origens.length || f.origens.includes(o.origem)) &&
        (!f.responsaveis.length || f.responsaveis.includes(o.responsavel ?? 'Sem responsável')) &&
        (!f.tarefas.length || (!!t && f.tarefas.includes(vencida(t) ? 'VENCIDA' : 'PENDENTE')))
      )
    })
  })
}

export function obterOportunidade(id: number) {
  return oportunidades.find((o) => o.id === id)
}

export interface ResumoFunil {
  entradas: number
  convertidas: number
  abertas: number
  perdidas: number
  naoEncaixam: number
  funil: { negociacao: number; pendente: number }
  perdas: { motivo: string; total: number }[]
  naoEncaixa: { criterio: string; total: number }[]
  porEtapa: { etapa: Etapa; total: number }[]
}

/**
 * Visão geral (FV-01 a FV-06). Sem filtro, as contagens ilustrativas do quadro; com responsável ou
 * origem, só a amostra de cards (os ilustrativos não têm esses dados). Período sem entradas (FV-03)
 * zera tudo.
 */
export function resumoFunil(f: { periodo: string; responsavel: string; origem: string }) {
  return responder((): ResumoFunil => {
    if (f.periodo !== '2026-10') return vazio()
    if (f.responsavel || f.origem) {
      const amostra = oportunidades.filter(
        (o) =>
          (!f.responsavel || o.responsavel === f.responsavel) &&
          (!f.origem || o.origem === f.origem),
      )
      if (!amostra.length) return vazio()
      const n = (e: Etapa) => amostra.filter((o) => o.etapa === e).length
      return montar(
        n,
        amostra.length,
        n('NEGOCIACAO') + n('PENDENTE') + n('ASSOCIADO'),
        n('PENDENTE') + n('ASSOCIADO'),
        MOTIVOS_PERDA.map(
          (m) =>
            amostra.filter(
              (o) =>
                o.etapa === 'PERDIDO' && o.resultado?.texto.toLowerCase().includes(m.toLowerCase()),
            ).length,
        ),
        CRITERIOS_RESUMO.map(() => 0),
      )
    }
    const novas = oportunidades.filter((o) => o.nova)
    const alcancou = (etapas: Etapa[]) =>
      novas.filter((o) => etapas.includes(o.etapa) || o.contrato).length
    return montar(
      contagem,
      ETAPAS.reduce((s, e) => s + contagem(e.valor), 0),
      ALCANCARAM.NEGOCIACAO + alcancou(['NEGOCIACAO', 'PENDENTE', 'ASSOCIADO']),
      ALCANCARAM.PENDENTE + alcancou(['PENDENTE', 'ASSOCIADO']),
      perdas,
      naoEncaixa,
    )
  })
}

function montar(
  n: (e: Etapa) => number,
  entradas: number,
  negociacao: number,
  pendente: number,
  motivos: number[],
  criterios: number[],
): ResumoFunil {
  return {
    entradas,
    convertidas: n('ASSOCIADO'),
    abertas: n('OPORTUNIDADE') + n('NEGOCIACAO') + n('PENDENTE'),
    perdidas: n('PERDIDO'),
    naoEncaixam: n('NAO_ENCAIXA'),
    funil: { negociacao, pendente },
    perdas: MOTIVOS_PERDA.map((motivo, i) => ({ motivo, total: motivos[i] ?? 0 })),
    naoEncaixa: CRITERIOS_RESUMO.map((criterio, i) => ({ criterio, total: criterios[i] ?? 0 })),
    porEtapa: (['OPORTUNIDADE', 'NEGOCIACAO', 'PENDENTE'] as Etapa[]).map((etapa) => ({
      etapa,
      total: n(etapa),
    })),
  }
}
const vazio = () => montar(() => 0, 0, 0, 0, [], [])

const hora = () => `${HOJE} ${agoraDemo().slice(11, 16)}`
function atualizar(
  id: number,
  mudar: (o: Oportunidade) => Partial<Oportunidade>,
  evento?: Omit<Evento, 'hora'>,
) {
  oportunidades = oportunidades.map((o) =>
    o.id === id
      ? {
          ...o,
          ...mudar(o),
          historico: evento ? [...o.historico, { ...evento, hora: hora() }] : o.historico,
        }
      : o,
  )
  return obterOportunidade(id)
}

export interface NovaOportunidade {
  nome: string
  telefone: string
  cpf: string
  email: string
  origem: Origem
  responsavel: string
}

/** OV-V03: telefone de quem já tem cadastro (Maria Eduarda Lopes, associada). */
export const CADASTROS_EXISTENTES = [
  {
    telefone: '67999990912',
    nome: 'Maria Eduarda Lopes',
    descricao: 'Associada · CPF ***.***.789-**',
  },
]
export const duplicidade = (telefone: string) =>
  CADASTROS_EXISTENTES.find(
    (c) =>
      telefone.replace(/\D/g, '').endsWith(c.telefone.slice(-4)) &&
      telefone.replace(/\D/g, '').length >= 10,
  )

/** OV-V01 → OP-06/DO-01: a oportunidade entra em "Oportunidades", sem cadastro em Associados. */
export function criarOportunidade(n: NovaOportunidade): Oportunidade {
  const o: Oportunidade = {
    id: proximoId++,
    codigo: `OP-${String(proximoNumero++).padStart(4, '0')}`,
    nome: n.nome,
    feminino: /a$/i.test(n.nome.split(' ')[0] ?? ''),
    origem: n.origem,
    conversa: n.origem === 'WhatsApp' ? 'conversa #1842' : undefined,
    responsavel: n.responsavel || null,
    etapa: 'OPORTUNIDADE',
    entrada: HOJE,
    desde: hora(),
    cpf: n.cpf || '—',
    telefone: n.telefone,
    email: n.email || '—',
    ucs: [],
    criterios: AGUARDANDO_FATURA,
    tarefas: [],
    historico: [
      {
        tipo: 'Alteração',
        texto: `Oportunidade criada a partir do ${n.origem} por João Lucas`,
        hora: hora(),
      },
    ],
    pendencia: 'Dados insuficientes: falta fatura',
    nova: true,
  }
  oportunidades = [o, ...oportunidades]
  return o
}

/** OV-V04 → OP-07/DO-02. A fatura recebida completa a qualificação da demonstração. */
export function iniciarNegociacao(id: number, responsavel: string) {
  return atualizar(
    id,
    (o) => ({
      etapa: 'NEGOCIACAO',
      responsavel,
      desde: hora(),
      pendencia: undefined,
      criterios: o.nova ? CRITERIOS_OK : o.criterios,
      ucs:
        o.nova && !o.ucs.length
          ? [
              {
                uc: '6***8840',
                nome: 'Residência',
                endereco: 'Energisa MS · Rua das Acácias, 120 · Campo Grande/MS',
              },
            ]
          : o.ucs,
      proposta:
        o.proposta ??
        (o.nova
          ? {
              codigo: `PC-2026-${o.codigo.slice(3)}`,
              situacao: `Aceita em ${HOJE}`,
              consumo: '410 kWh/mês',
            }
          : undefined),
    }),
    {
      tipo: 'Atividade',
      texto: `Negociação iniciada · responsável ${responsavel} (por João Lucas)`,
    },
  )
}

/** OV-V05 → OP-08/DO-03: o documento é gerado pelo modelo interno e vai para assinatura. */
export function gerarContrato(id: number, modelo: string) {
  return atualizar(
    id,
    () => ({
      etapa: 'PENDENTE',
      desde: hora(),
      contrato: {
        codigo: `CT-2026-0${188 + proximoId}`,
        modelo,
        assinaturas: 0,
        exigidas: 2,
        envio: 'PROCESSANDO',
      },
      pendencia: 'Aguardando envio para assinatura',
    }),
    { tipo: 'Atividade', texto: `Contrato gerado pelo modelo ${modelo}` },
  )
}

/** DO-03 → DO-04/DO-05 → DO-06: retorno do envio e das assinaturas (simulação). */
export function concluirEnvio(id: number, falhou: boolean) {
  return atualizar(
    id,
    (o) => ({
      contrato: o.contrato && { ...o.contrato, envio: falhou ? 'FALHA' : 'ENVIADO' },
      pendencia: falhou
        ? 'Falha no envio para assinatura'
        : `Aguardando assinaturas · enviado ${HOJE.slice(0, 5)}`,
    }),
    falhou
      ? undefined
      : { tipo: 'Atividade', texto: 'Contrato enviado para assinatura (2 signatários)' },
  )
}
export function registrarAssinatura(id: number) {
  const o = obterOportunidade(id)
  if (!o?.contrato) return o
  const assinaturas = o.contrato.assinaturas + 1
  if (assinaturas < o.contrato.exigidas)
    return atualizar(
      id,
      () => ({
        contrato: { ...o.contrato!, assinaturas },
        pendencia: `Assinatura parcial · ${assinaturas} de ${o.contrato!.exigidas}`,
      }),
      {
        tipo: 'Atividade',
        texto: `Assinatura registrada (${assinaturas} de ${o.contrato.exigidas})`,
      },
    )
  return atualizar(
    id,
    () => ({
      etapa: 'ASSOCIADO',
      contrato: { ...o.contrato!, assinaturas },
      pendencia: undefined,
      resultado: { data: HOJE, texto: 'Ver associado · aguardando 1ª fatura' },
      desde: hora(),
    }),
    { tipo: 'Atividade', texto: 'Assinaturas concluídas · convertida em associado' },
  )
}

/** OV-V06 → OP-10. */
export function marcarPerdido(id: number, motivo: string, observacao: string) {
  const i = MOTIVOS_PERDA.indexOf(motivo)
  if (i >= 0) perdas[i]!++
  return atualizar(
    id,
    () => ({
      etapa: 'PERDIDO',
      resultado: {
        data: HOJE,
        texto: `Motivo: ${motivo.charAt(0).toLowerCase()}${motivo.slice(1)}`,
      },
      pendencia: undefined,
      desde: hora(),
    }),
    { tipo: 'Nota', texto: `Marcado como perdido: ${motivo}`, corpo: observacao || undefined },
  )
}

/** OV-V07 → OP-11. */
export function registrarNaoEncaixa(id: number, criterio: string, motivo: string) {
  const i = CRITERIOS.indexOf(criterio)
  if (i >= 0) naoEncaixa[i]!++
  return atualizar(
    id,
    () => ({
      etapa: 'NAO_ENCAIXA',
      resultado: { data: HOJE, texto: `Critério: ${motivo.replace(/\.$/, '')}` },
      pendencia: undefined,
      desde: hora(),
    }),
    { tipo: 'Nota', texto: `Registrado “Não se encaixa”: ${criterio}`, corpo: motivo },
  )
}

/** OV-V08. */
export function salvarTarefa(id: number, t: Omit<Tarefa, 'id'>) {
  return atualizar(id, (o) => ({ tarefas: [...o.tarefas, { ...t, id: proximaTarefa++ }] }), {
    tipo: 'Atividade',
    texto: `Tarefa criada: ${t.titulo} · ${t.responsavel} · prazo ${t.prazo}`,
  })
}
export function concluirTarefa(id: number, tarefaId: number) {
  return atualizar(id, (o) => ({
    tarefas: o.tarefas.map((t) => (t.id === tarefaId ? { ...t, concluida: HOJE } : t)),
  }))
}

/** Regras de movimentação do quadro (OV-V09, OV-V10). */
export function motivoBloqueio(o: Oportunidade, destino: Etapa): string | null {
  const ordem: Etapa[] = ['OPORTUNIDADE', 'NEGOCIACAO', 'PENDENTE']
  if (destino === o.etapa) return null
  if (['ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA'].includes(o.etapa))
    return 'Resultado final: a oportunidade não volta ao funil.'
  if (destino === 'ASSOCIADO') return 'Exige assinaturas concluídas'
  if (ordem.indexOf(destino) >= 0 && ordem.indexOf(destino) < ordem.indexOf(o.etapa))
    return 'Retrocesso de etapa: regra não definida'
  if (destino === 'PENDENTE' && o.etapa === 'OPORTUNIDADE') return 'Exige negociação iniciada'
  return null
}

export const chavesFunil = {
  todas: ['funil-demo'] as const,
  lista: (f: FiltroOportunidades) => ['funil-demo', 'lista', f] as const,
  resumo: (f: object) => ['funil-demo', 'resumo', f] as const,
}
