import { reactive } from 'vue'

import type { VinculoUsina } from '@/features/usinas/usinas-api'

import type { RegistroHistorico } from '../associados-api'
import type { NotaAssociado } from '../cadastro/cadastro-api'
import { normalizar } from '../simulacao.mock'

/**
 * Linha do tempo e atendimentos da aba Histórico do associado (AD-05, AD-10 a AD-19). As
 * alterações de cadastro, contatos e UCs (GET /associados/{id}/historico) e as notas
 * (GET /associados/{id}/notas) vêm da API; e-mails, mensagens, atividades, cobranças, automações e
 * atendimentos por associado não existem no backend (docs/lacunas-backend.md). Os eventos
 * ilustrativos são os das pranchas, só para a Agropecuária Aurora; e-mails e mensagens registrados
 * pelo compositor ficam em memória até recarregar.
 */
export type TipoEvento =
  | 'NOTA'
  | 'ALTERACAO'
  | 'COBRANCA'
  | 'AUTOMACAO'
  | 'ATIVIDADE'
  | 'WHATSAPP'
  | 'EMAIL'
  /** O que a pessoa fez pelo app/portal do cliente (trilha da API do cliente). */
  | 'APP'

export type FiltroLinha =
  | 'tudo'
  | 'notas'
  | 'emails'
  | 'anexos'
  | 'atividades'
  | 'mensagens'
  | 'cobrancas'
  | 'alteracoes'
  | 'atendimentos'
  | 'app'

export interface EventoLinha {
  id: string
  tipo: TipoEvento
  texto: string
  /** "2026-10-19T08:50" (hora local). */
  quando: string
  filtros: FiltroLinha[]
  corpo?: string
  anexo?: string
  /** Rodapé dos cartões de mensagem e e-mail. */
  rodape?: { atendimento?: boolean; texto?: string }
}

export interface AtendimentoAssociado {
  protocolo: string
  iniciadoEm: string
  setor: string
  atendente: string
  encerradoPor: string
  etiqueta: string
  emAndamento: boolean
}

export const FILTROS_LINHA: { id: FiltroLinha; rotulo: string }[] = [
  { id: 'tudo', rotulo: 'Tudo' },
  { id: 'notas', rotulo: 'Notas' },
  { id: 'emails', rotulo: 'Emails' },
  { id: 'anexos', rotulo: 'Anexos' },
  { id: 'atividades', rotulo: 'Atividades' },
  { id: 'mensagens', rotulo: 'Mensagens' },
  { id: 'cobrancas', rotulo: 'Cobranças' },
  { id: 'alteracoes', rotulo: 'Alterações' },
  { id: 'atendimentos', rotulo: 'Atendimentos' },
  { id: 'app', rotulo: 'App do cliente' },
]

const ev = (
  id: string,
  tipo: TipoEvento,
  texto: string,
  quando: string,
  filtros: FiltroLinha[],
  extra: Partial<EventoLinha> = {},
): EventoLinha => ({ id, tipo, texto, quando, filtros, ...extra })

// AD-05 e AD-10: os eventos da Agropecuária Aurora, do mais novo ao mais antigo.
const EVENTOS_AURORA: EventoLinha[] = [
  ev(
    'a1',
    'ATIVIDADE',
    'Aditivo de UC — Ordenha: assinado por Ricardo Alves (1 de 2)',
    '2026-10-18T16:42',
    ['atividades', 'anexos'],
  ),
  ev(
    'c1',
    'ALTERACAO',
    'Pedro Costa atualizou o cadastro: E-mail do financeiro',
    '2026-10-18T14:02',
    ['alteracoes', 'anexos'],
  ),
  ev(
    'w1',
    'WHATSAPP',
    'Mariana Alves enviou mensagem por WhatsApp para Ricardo Alves',
    '2026-10-17T10:15',
    ['mensagens'],
    {
      corpo:
        'Olá, Ricardo! Para concluir o aditivo da UC Ordenha, precisamos do comprovante de endereço da sede.',
      rodape: { atendimento: true },
    },
  ),
  ev(
    't1',
    'ATIVIDADE',
    'Atendimento ATD-2026-0163 iniciado por WhatsApp · Comercial · Mariana Alves',
    '2026-10-17T10:02',
    ['atendimentos'],
  ),
  ev(
    'a2',
    'ATIVIDADE',
    'Pedro Costa concluiu a atividade “Ligação de follow-up”',
    '2026-10-16T11:30',
    ['atividades'],
  ),
  ev('w2', 'WHATSAPP', 'Ricardo Alves respondeu por WhatsApp', '2026-10-14T16:40', ['mensagens'], {
    corpo: 'Bom dia! Vou separar o contrato social atualizado e envio ainda esta semana.',
    rodape: { atendimento: true },
  }),
  ev(
    'e1',
    'EMAIL',
    'Em Conta enviou a fatura de setembro/2026 por e-mail',
    '2026-10-05T10:11',
    ['emails'],
    {
      corpo:
        'Olá, Agropecuária Aurora! A fatura de setembro/2026 está disponível. Valor: R$ 4.105,33 · vencimento 10/10/2026.',
      anexo: 'fatura-2026-09.pdf',
      rodape: { texto: 'Enviado para ric***@aurora.com.br' },
    },
  ),
  ev(
    'au1',
    'AUTOMACAO',
    'Automação “Enviar cobrança” executada com sucesso',
    '2026-10-05T10:11',
    [],
  ),
  ev(
    'cb1',
    'COBRANCA',
    'Pedro Costa gerou a cobrança de 09/2026 — R$ 4.105,33',
    '2026-10-05T09:27',
    ['cobrancas'],
  ),
  ev(
    't2',
    'ATIVIDADE',
    'Atendimento ATD-2026-0131 encerrado por Pedro Costa · Financeiro · Segunda via',
    '2026-10-02T15:05',
    ['atendimentos'],
  ),
  ev(
    's1',
    'ALTERACAO',
    'Sistema alterou a situação do cliente para Ativo — 1ª fatura acima de R$ 0,00 (R$ 3.987,40)',
    '2026-09-05T08:00',
    ['alteracoes'],
  ),
  ev('c0', 'ALTERACAO', 'Pedro Costa cadastrou o associado', '2026-03-12T09:12', ['alteracoes']),
]

// AD-12: atendimentos da Agropecuária Aurora.
const ATENDIMENTOS_AURORA: AtendimentoAssociado[] = [
  {
    protocolo: 'ATD-2026-0163',
    iniciadoEm: '17/10/2026 10:02',
    setor: 'Comercial',
    atendente: 'Mariana Alves',
    encerradoPor: '',
    etiqueta: 'Documentação',
    emAndamento: true,
  },
  {
    protocolo: 'ATD-2026-0131',
    iniciadoEm: '02/10/2026 14:20',
    setor: 'Financeiro',
    atendente: 'Pedro Costa',
    encerradoPor: 'Pedro Costa',
    etiqueta: 'Segunda via',
    emAndamento: false,
  },
  {
    protocolo: 'ATD-2026-0097',
    iniciadoEm: '11/09/2026 09:15',
    setor: 'Suporte',
    atendente: 'João Lucas',
    encerradoPor: 'João Lucas',
    etiqueta: 'Cadastro',
    emAndamento: false,
  },
  {
    protocolo: 'ATD-2026-0042',
    iniciadoEm: '20/03/2026 16:40',
    setor: 'Comercial',
    atendente: 'Mariana Alves',
    encerradoPor: 'Mariana Alves',
    etiqueta: 'Contrato',
    emAndamento: false,
  },
]

const DE_AURORA = (nome: string) => normalizar(nome).trim() === 'agropecuaria aurora'

const registrados = reactive(new Map<number, EventoLinha[]>())

/** Eventos ilustrativos do associado mais os registrados pelo compositor nesta sessão. */
export function eventosDemo(id: number, nome: string): EventoLinha[] {
  return [...(registrados.get(id) ?? []), ...(DE_AURORA(nome) ? EVENTOS_AURORA : [])]
}

export function atendimentosDoAssociado(nome: string): AtendimentoAssociado[] {
  return DE_AURORA(nome) ? ATENDIMENTOS_AURORA.map((a) => ({ ...a })) : []
}

export function registrarEvento(id: number, evento: Omit<EventoLinha, 'id'>): EventoLinha {
  const novo = { ...evento, id: `r${Date.now()}-${Math.random().toString(36).slice(2, 7)}` }
  registrados.set(id, [novo, ...(registrados.get(id) ?? [])])
  return novo
}

/** Para os testes: apaga o que o compositor registrou. */
export function reiniciarLinhaDoTempo() {
  registrados.clear()
}

const VERBOS: Record<RegistroHistorico['acao'], string> = {
  ASSOCIADO_CADASTRADO: 'cadastrou o associado',
  ASSOCIADO_ALTERADO: 'atualizou o cadastro',
  CONTATO_ADICIONADO: 'adicionou o contato',
  CONTATO_ALTERADO: 'atualizou o contato',
  CONTATO_REMOVIDO: 'removeu o contato',
  UC_CADASTRADA: 'cadastrou a UC',
  UC_ALTERADA: 'atualizou a UC',
  DOCUMENTO_ENVIADO: 'enviou o documento',
  DOCUMENTO_REMOVIDO: 'removeu o documento',
  DOCUMENTO_VISIBILIDADE_CLIENTE: 'alterou a visibilidade do documento no app',
  SITUACAO_ALTERADA: 'alterou a situação',
  DADOS_COMERCIAIS_ALTERADOS: 'atualizou os dados comerciais',
  IMPORTADO_GDASH: 'importou do GDASH',
}

/** Instante UTC da API na hora local da linha do tempo ("2026-10-19T08:50"). */
function quandoLocal(instante: string): string {
  const local = new Date(instante)
  const doisDigitos = (n: number) => String(n).padStart(2, '0')
  return `${local.getFullYear()}-${doisDigitos(local.getMonth() + 1)}-${doisDigitos(local.getDate())}T${doisDigitos(local.getHours())}:${doisDigitos(local.getMinutes())}`
}

/** Registro do histórico da API na forma de evento da linha do tempo ("Alterações"). */
export function eventoDaApi(
  r: RegistroHistorico,
  rotuloCampo: (campo: string) => string,
): EventoLinha {
  const campos = r.alteracoes.map((a) => rotuloCampo(a.campo)).join(', ')
  const alvo = r.referencia ? ` ${r.referencia}` : ''
  const detalhe = r.acao === 'ASSOCIADO_ALTERADO' && campos ? `: ${campos}` : alvo
  return {
    id: `api-${r.id}`,
    tipo: 'ALTERACAO',
    texto: `${r.autor.nome} ${VERBOS[r.acao]}${detalhe}`,
    quando: quandoLocal(r.ocorridoEm),
    // Documentos enviados e removidos também aparecem no filtro "Anexos".
    filtros: r.categoria === 'DOCUMENTOS' ? ['alteracoes', 'anexos'] : ['alteracoes'],
  }
}

/** Nota da API (GET /associados/{id}/notas) na forma de evento da linha do tempo ("Notas"). */
export function eventoDaNota(n: NotaAssociado): EventoLinha {
  return {
    id: `nota-${n.id}`,
    tipo: 'NOTA',
    texto: `${n.autor.nome} adicionou uma nota`,
    quando: quandoLocal(n.criadoEm),
    filtros: ['notas'],
    corpo: n.texto,
  }
}

/** Vínculo cadastral da API (GET /associados/{id}/vinculos-usina): início e, se houver, o fim. */
export function eventosDoVinculo(v: VinculoUsina): EventoLinha[] {
  const autor = v.criadoPor.nome
  const eventos: EventoLinha[] = [
    {
      id: `vinculo-${v.id}`,
      tipo: 'ALTERACAO',
      texto: `${autor} vinculou a UC ${v.uc.numero} à usina ${v.usina.nome} (vínculo cadastral)`,
      quando: `${v.inicio}T00:00`,
      filtros: ['alteracoes'],
    },
  ]
  if (v.fim) {
    eventos.unshift({
      id: `vinculo-${v.id}-fim`,
      tipo: 'ALTERACAO',
      texto: `${v.encerradoPor?.nome ?? autor} encerrou o vínculo da UC ${v.uc.numero} com a usina ${v.usina.nome}${v.motivoEncerramento ? ` · Motivo: ${v.motivoEncerramento}` : ''}`,
      quando: `${v.fim}T00:00`,
      filtros: ['alteracoes'],
    })
  }
  return eventos
}

/** "2026-10-19T08:50" → "19/10/2026 08:50". */
export function quandoLegivel(quando: string): string {
  const [data = '', hora = ''] = quando.split('T')
  const [ano, mes, dia] = data.split('-')
  return `${dia}/${mes}/${ano} ${hora.slice(0, 5)}`
}
