import { agoraDemo, responder } from '@/features/associados/simulacao.mock'

import { DIA_DEMO } from './cobrancas.mock'

/**
 * Links de renegociação e de cobrança avulsa (LK-01 a LK-03, LD-01 e LD-02), sem endpoint
 * (docs/lacunas-backend.md). O link é criado pela Solução 360; a situação do link (ativo, expirado,
 * falha) é independente do pagamento. As cobranças de origem não mudam ao criar ou pagar o link —
 * a política de baixa ainda não foi definida — e os links não entram nos indicadores de Cobranças.
 */
export type SituacaoLink = 'ATIVO' | 'EXPIRADO' | 'FALHA'
export type Finalidade = 'RENEGOCIACAO' | 'AVULSA'
export type MeioLink = 'Pix' | 'Cartão de crédito'

export interface DebitoLink {
  codigo: string
  competencia: string
  vencimento: string
  valor: number
  pago: number
}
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
  documento: string
  finalidade: Finalidade
  meio: MeioLink
  criado: string
  vencimento: string | null
  situacao: SituacaoLink
  pagamento: { data: string; valor: number } | null
  debitos: DebitoLink[]
  juros: number
  /** Valor da cobrança avulsa (sem débitos de origem). */
  avulso?: number
  descricao: string
  url: string | null
  idExterno: string | null
  criadoPor: string
  historico: PassoLink[]
}

export const total = (l: Pick<Link, 'debitos' | 'juros' | 'avulso'>) =>
  Math.round(
    (l.debitos.reduce((s, d) => s + d.valor - d.pago, 0) + l.juros + (l.avulso ?? 0)) * 100,
  ) / 100

const historico = (criado: string, compartilhado: boolean, pagamento?: string): PassoLink[] => [
  {
    titulo: 'Renegociação criada no Em Conta',
    detalhe: `${criado} 09:40 · Pedro Costa`,
    estado: 'CONCLUIDO',
  },
  { titulo: 'Link retornado pela Solução 360', detalhe: `${criado} 09:41`, estado: 'CONCLUIDO' },
  ...(compartilhado
    ? [
        {
          titulo: 'Link compartilhado por WhatsApp',
          detalhe: `${criado} 09:45 · confirmado por Pedro Costa`,
          estado: 'CONCLUIDO' as const,
        },
      ]
    : []),
  pagamento
    ? { titulo: 'Pagamento confirmado', detalhe: `${pagamento} · integração`, estado: 'CONCLUIDO' }
    : {
        titulo: 'Confirmação de pagamento',
        detalhe: 'aguardando retorno da integração',
        estado: 'PENDENTE',
      },
]

type Semente = Omit<Link, 'id'>
const SEMENTES: Semente[] = [
  {
    codigo: 'LNK-0042',
    nome: 'Renegociação — João Pedro',
    associado: 'João Pedro Almeida',
    documento: 'CPF ***.***.214-**',
    finalidade: 'RENEGOCIACAO',
    meio: 'Pix',
    criado: '15/10/2026',
    vencimento: '22/10/2026',
    situacao: 'ATIVO',
    pagamento: null,
    debitos: [
      {
        codigo: 'COB-10513',
        competencia: '09/2026',
        vencimento: '10/10/2026',
        valor: 242.1,
        pago: 0,
      },
      {
        codigo: 'COB-10204',
        competencia: '08/2026',
        vencimento: '10/09/2026',
        valor: 238.4,
        pago: 0,
      },
    ],
    juros: 18.12,
    descricao: 'Débitos de 08 e 09/2026',
    url: 'pag.solucao360.com.br/l/7Hk2…Qa',
    idExterno: 'S360-LNK-5521',
    criadoPor: 'Pedro Costa',
    historico: historico('15/10/2026', true),
  },
  {
    codigo: 'LNK-0043',
    nome: 'Renegociação — Beatriz',
    associado: 'Beatriz Souza Martins',
    documento: 'CPF ***.***.789-**',
    finalidade: 'RENEGOCIACAO',
    meio: 'Pix',
    criado: '18/10/2026',
    vencimento: null,
    situacao: 'FALHA',
    pagamento: null,
    debitos: [
      {
        codigo: 'COB-10230',
        competencia: '08/2026',
        vencimento: '10/09/2026',
        valor: 248.6,
        pago: 0,
      },
      {
        codigo: 'COB-09980',
        competencia: '07/2026',
        vencimento: '10/08/2026',
        valor: 251.9,
        pago: 0,
      },
    ],
    juros: 12.3,
    descricao: 'Débitos de 07 e 08/2026',
    url: null,
    idExterno: null,
    criadoPor: 'Pedro Costa',
    historico: [
      {
        titulo: 'Renegociação criada no Em Conta',
        detalhe: '18/10/2026 11:20 · Pedro Costa',
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Criação do link recusada pela Solução 360',
        detalhe: '18/10/2026 11:21 · tempo esgotado',
        estado: 'FALHA',
      },
    ],
  },
  {
    codigo: 'LNK-0041',
    nome: 'Renegociação — Carlos Eduardo',
    associado: 'Carlos Eduardo Ribeiro',
    documento: 'CPF ***.***.905-**',
    finalidade: 'RENEGOCIACAO',
    meio: 'Cartão de crédito',
    criado: '08/10/2026',
    vencimento: '15/10/2026',
    situacao: 'ATIVO',
    pagamento: { data: '10/10/2026 16:02', valor: 372.18 },
    debitos: [
      {
        codigo: 'COB-10190',
        competencia: '08/2026',
        vencimento: '10/09/2026',
        valor: 181.3,
        pago: 0,
      },
      {
        codigo: 'COB-09940',
        competencia: '07/2026',
        vencimento: '10/08/2026',
        valor: 176.9,
        pago: 0,
      },
    ],
    juros: 13.98,
    descricao: 'Débitos de 07 e 08/2026',
    url: 'pag.solucao360.com.br/l/3Pz8…Lm',
    idExterno: 'S360-LNK-5498',
    criadoPor: 'Pedro Costa',
    historico: historico('08/10/2026', true, '10/10/2026 16:02'),
  },
  {
    codigo: 'LNK-0040',
    nome: 'Cobrança avulsa — Juliana',
    associado: 'Juliana Martins Rocha',
    documento: 'CPF ***.***.221-**',
    finalidade: 'AVULSA',
    meio: 'Pix',
    criado: '05/10/2026',
    vencimento: null,
    situacao: 'ATIVO',
    pagamento: null,
    debitos: [],
    juros: 0,
    avulso: 120,
    descricao: 'Cobrança avulsa',
    url: 'pag.solucao360.com.br/l/9Wd4…Tc',
    idExterno: 'S360-LNK-5476',
    criadoPor: 'Ana Lima',
    historico: historico('05/10/2026', false),
  },
  {
    codigo: 'LNK-0039',
    nome: 'Renegociação — Lucas Andrade',
    associado: 'Lucas Andrade Pires',
    documento: 'CPF ***.***.661-**',
    finalidade: 'RENEGOCIACAO',
    meio: 'Pix',
    criado: '20/09/2026',
    vencimento: '27/09/2026',
    situacao: 'EXPIRADO',
    pagamento: null,
    debitos: [
      {
        codigo: 'COB-09871',
        competencia: '07/2026',
        vencimento: '10/08/2026',
        valor: 312.4,
        pago: 0,
      },
      {
        codigo: 'COB-09610',
        competencia: '06/2026',
        vencimento: '10/07/2026',
        valor: 305.2,
        pago: 0,
      },
    ],
    juros: 22.7,
    descricao: 'Débitos de 06 e 07/2026',
    url: 'pag.solucao360.com.br/l/2Mn6…Vb',
    idExterno: 'S360-LNK-5390',
    criadoPor: 'Pedro Costa',
    historico: [
      ...historico('20/09/2026', true).slice(0, 3),
      {
        titulo: 'Link expirado sem pagamento',
        detalhe: '27/09/2026 · integração',
        estado: 'FALHA',
      },
    ],
  },
  {
    codigo: 'LNK-0038',
    nome: 'Renegociação — Patrícia',
    associado: 'Patrícia Gomes Lima',
    documento: 'CPF ***.***.633-**',
    finalidade: 'RENEGOCIACAO',
    meio: 'Cartão de crédito',
    criado: '12/09/2026',
    vencimento: '19/09/2026',
    situacao: 'ATIVO',
    pagamento: { data: '14/09/2026 10:27', valor: 289.4 },
    debitos: [
      {
        codigo: 'COB-09702',
        competencia: '07/2026',
        vencimento: '10/08/2026',
        valor: 279.6,
        pago: 0,
      },
    ],
    juros: 9.8,
    descricao: 'Débito de 07/2026',
    url: 'pag.solucao360.com.br/l/5Qe1…Hs',
    idExterno: 'S360-LNK-5362',
    criadoPor: 'Pedro Costa',
    historico: historico('12/09/2026', true, '14/09/2026 10:27'),
  },
]

let links: Link[] = []
let proximoId = 1
let proximoNumero = 44

export function reiniciarLinksDemo() {
  proximoId = 1
  proximoNumero = 44
  links = SEMENTES.map((s) => ({ ...s, id: proximoId++ }))
}
reiniciarLinksDemo()

const normalizar = (t: string) =>
  t
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()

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

export function resumoLinks(): ResumoLinks {
  const ativos = links.filter((l) => l.situacao === 'ATIVO')
  return {
    ativos: ativos.length,
    aguardando: ativos
      .filter((l) => l.finalidade === 'RENEGOCIACAO' && !l.pagamento)
      .reduce((s, l) => s + total(l), 0),
    pagos: links.reduce((s, l) => s + (l.pagamento?.valor ?? 0), 0),
  }
}

export function listarLinks(f: FiltroLinks) {
  return responder(() => {
    const termo = normalizar(f.busca.trim())
    const lista = links.filter(
      (l) =>
        (!termo || normalizar(`${l.nome} ${l.codigo} ${l.associado}`).includes(termo)) &&
        (!f.situacao.length || f.situacao.includes(l.situacao)) &&
        (!f.pagamento.length || f.pagamento.includes(l.pagamento ? 'PAGO' : 'NAO_CONFIRMADO')) &&
        (!f.finalidade.length || f.finalidade.includes(l.finalidade)),
    )
    const inicio = f.pagina * f.tamanho
    return {
      itens: lista.slice(inicio, inicio + f.tamanho),
      totalItens: lista.length,
      totalPaginas: Math.ceil(lista.length / f.tamanho),
      total: links.length,
      resumo: resumoLinks(),
    }
  })
}

export const totalLinksDemo = () => links.length

export function obterLink(id: number): Promise<Link | null> {
  return responder(() => links.find((l) => l.id === id) ?? null)
}

/** Renegociação ativa do associado (RN-10 avisa antes de criar outra). */
export const linkAtivoDe = (associado: string) =>
  links.find((l) => l.associado === associado && l.situacao === 'ATIVO' && !l.pagamento)

/** Prazo em dias úteis a partir do dia da demonstração (sábados e domingos não contam). */
export function vencimentoEmDiasUteis(dias: number) {
  const [d, m, a] = DIA_DEMO.split('/').map(Number)
  const data = new Date(a!, m! - 1, d!)
  for (let n = 0; n < dias;) {
    data.setDate(data.getDate() + 1)
    if (data.getDay() % 6) n++
  }
  return data.toLocaleDateString('pt-BR')
}

export interface NovoLink {
  associado: string
  documento: string
  finalidade: Finalidade
  meio: MeioLink
  debitos: DebitoLink[]
  juros: number
  avulso?: number
  descricao: string
  vencimento: string
}

/** RN-09 e OV-F13: o link criado e retornado pela Solução 360 (demonstração). */
export function criarLink(n: NovoLink): Link {
  const codigo = `LNK-${String(proximoNumero++).padStart(4, '0')}`
  const hora = agoraDemo().slice(11, 16)
  const primeiro = n.associado
    .split(' ')
    .slice(0, n.associado.startsWith('Lucas') ? 2 : 1)
    .join(' ')
  const novo: Link = {
    id: proximoId++,
    codigo,
    nome: `${n.finalidade === 'RENEGOCIACAO' ? 'Renegociação' : 'Cobrança avulsa'} — ${primeiro}`,
    associado: n.associado,
    documento: n.documento,
    finalidade: n.finalidade,
    meio: n.meio,
    criado: DIA_DEMO,
    vencimento: n.vencimento,
    situacao: 'ATIVO',
    pagamento: null,
    debitos: n.debitos,
    juros: n.juros,
    avulso: n.avulso,
    descricao: n.descricao,
    url: `pag.solucao360.com.br/l/${codigo.slice(-2)}Xr…Kd`,
    idExterno: `S360-LNK-${5530 + proximoId}`,
    criadoPor: 'João Lucas',
    historico: [
      {
        titulo: `${n.finalidade === 'RENEGOCIACAO' ? 'Renegociação' : 'Cobrança avulsa'} criada no Em Conta`,
        detalhe: `${DIA_DEMO} ${hora} · João Lucas`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Link retornado pela Solução 360',
        detalhe: `${DIA_DEMO} ${hora}`,
        estado: 'CONCLUIDO',
      },
      {
        titulo: 'Confirmação de pagamento',
        detalhe: 'aguardando retorno da integração',
        estado: 'PENDENTE',
      },
    ],
  }
  links = [novo, ...links]
  return novo
}

/** OV-F12 "Compartilhar": registra o envio no histórico (nenhuma mensagem real sai). */
export function registrarCompartilhamento(id: number, canal: string) {
  const hora = agoraDemo().slice(11, 16)
  links = links.map((l) =>
    l.id === id
      ? {
          ...l,
          historico: [
            ...l.historico.filter((p) => p.estado !== 'PENDENTE'),
            {
              titulo: `Link compartilhado por ${canal}`,
              detalhe: `${DIA_DEMO} ${hora} · confirmado por João Lucas`,
              estado: 'CONCLUIDO' as const,
            },
            ...l.historico.filter((p) => p.estado === 'PENDENTE'),
          ],
        }
      : l,
  )
}

export const chavesLinks = {
  todas: ['links-demo'] as const,
  lista: (f: FiltroLinks) => ['links-demo', 'lista', f] as const,
  detalhe: (id: number) => ['links-demo', 'detalhe', id] as const,
}
