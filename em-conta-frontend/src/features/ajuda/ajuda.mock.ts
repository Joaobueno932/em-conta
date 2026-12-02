import { normalizar, responder } from '@/features/associados/simulacao.mock'
import docs20 from '@/shared/assets/figma/docs-20-destaque-forte.svg'
import fone20 from '@/shared/assets/figma/fone-20-texto.svg'
import funil20 from '@/shared/assets/figma/funil-20-destaque-forte.svg'
import moeda20 from '@/shared/assets/figma/moeda-20-destaque-forte.svg'
import pessoas20 from '@/shared/assets/figma/pessoas-20-destaque-forte.svg'
import usina20 from '@/shared/assets/figma/usina-20-destaque-forte.svg'
import usuario20 from '@/shared/assets/figma/usuario-20-destaque-forte.svg'

/**
 * Central de ajuda (HP-01..HP-06, lida pelo MCP figma). O conteúdo é demonstrativo (Notas): só os
 * artigos com título nos quadros existem aqui, e só "Quando a oportunidade vira associado?" (HP-05)
 * tem texto. As contagens das categorias são as dos quadros. Ver docs/lacunas-backend.md.
 */
export interface Categoria {
  id: string
  nome: string
  descricao: string
  resumo: string
  artigos: number
  icone: string
}

export interface Artigo {
  id: string
  titulo: string
  categoria: string
  minutos: number
  introducao?: string
  passos?: string[]
  importante?: string
  links?: { rotulo: string; para: string }[]
}

export const CATEGORIAS: Categoria[] = [
  {
    id: 'atendimento',
    nome: 'Atendimento',
    descricao: 'Conversas, filas e histórico',
    resumo: 'Conversas, filas e histórico do atendimento.',
    artigos: 4,
    icone: fone20,
  },
  {
    id: 'funil',
    nome: 'Funil de vendas',
    descricao: 'Oportunidades, qualificação e conversão',
    resumo: 'Oportunidades, qualificação e conversão em associados.',
    artigos: 5,
    icone: funil20,
  },
  {
    id: 'associados',
    nome: 'Associados',
    descricao: 'Cadastro, UCs, contratos e pendências',
    resumo: 'Cadastro, UCs, contratos e pendências.',
    artigos: 6,
    icone: pessoas20,
  },
  {
    id: 'usinas',
    nome: 'Usinas',
    descricao: 'Cadastro e vínculos de UCs',
    resumo: 'Cadastro e vínculos de UCs.',
    artigos: 3,
    icone: usina20,
  },
  {
    id: 'financeiro',
    nome: 'Financeiro',
    descricao: 'Cobranças, links e renegociação',
    resumo: 'Cobranças, links e renegociação.',
    artigos: 6,
    icone: moeda20,
  },
  {
    id: 'documentos',
    nome: 'Documentos',
    descricao: 'Modelos de contratos no Docs',
    resumo: 'Modelos de contratos no Docs.',
    artigos: 3,
    icone: docs20,
  },
  {
    id: 'conta',
    nome: 'Conta e acesso',
    descricao: 'Perfil, senha, notificações e tema',
    resumo: 'Perfil, senha, notificações e tema.',
    artigos: 4,
    icone: usuario20,
  },
]

export const ARTIGOS: Artigo[] = [
  {
    id: 'oportunidade-vira-associado',
    titulo: 'Quando a oportunidade vira associado?',
    categoria: 'funil',
    minutos: 2,
    introducao:
      'Antes da assinatura, o potencial cliente existe apenas como oportunidade no Funil de vendas. Ele não aparece em Associados.',
    passos: [
      'Atribua um responsável e inicie a negociação.',
      'Gere o contrato a partir de um modelo disponível em Documentos.',
      'Acompanhe as assinaturas: assinatura parcial não converte.',
      'Quando todas as assinaturas exigidas forem concluídas, a oportunidade é concluída como Associados e o cadastro é criado automaticamente.',
    ],
    importante:
      'Associado não é o mesmo que Ativo: a situação Ativo começa com a primeira fatura Em Conta acima de R$ 0,00.',
    links: [
      { rotulo: 'Abrir Funil de vendas →', para: 'funil' },
      { rotulo: 'Abrir Associados →', para: 'associados' },
    ],
  },
  {
    id: 'atribuir-negociacao',
    titulo: 'Como atribuir e iniciar uma negociação',
    categoria: 'funil',
    minutos: 2,
  },
  {
    id: 'insuficientes-nao-encaixa',
    titulo: 'Dados insuficientes x não se encaixa',
    categoria: 'funil',
    minutos: 2,
  },
  { id: 'funil-coorte', titulo: 'Como ler o funil da coorte', categoria: 'funil', minutos: 3 },
  {
    id: 'movimentar-cards',
    titulo: 'Movimentar cards e requisitos de cada etapa',
    categoria: 'funil',
    minutos: 2,
  },
  {
    id: 'associado-ativo',
    titulo: 'Quando o associado passa a ser Ativo?',
    categoria: 'associados',
    minutos: 1,
  },
  {
    id: 'historico-associado',
    titulo: 'Como consultar o histórico de alterações do associado',
    categoria: 'associados',
    minutos: 2,
  },
  {
    id: 'pendencias-situacao',
    titulo: 'Pendências cadastrais não mudam a situação do associado',
    categoria: 'associados',
    minutos: 1,
  },
  {
    id: 'vinculo-rateio',
    titulo: 'Vínculo com usina comprova rateio?',
    categoria: 'usinas',
    minutos: 1,
  },
  {
    id: 'link-renegociacao',
    titulo: 'Criar link de renegociação significa receber?',
    categoria: 'financeiro',
    minutos: 2,
  },
]

export const PERGUNTAS_FREQUENTES = [
  'oportunidade-vira-associado',
  'associado-ativo',
  'vinculo-rateio',
  'link-renegociacao',
]

export const nomeCategoria = (id: string) => CATEGORIAS.find((c) => c.id === id)?.nome ?? id

export function buscarArtigos(termo: string) {
  return responder(() => {
    const t = normalizar(termo.trim())
    return ARTIGOS.filter((a) => normalizar(a.titulo).includes(t))
  })
}

export function obterArtigo(id: string) {
  return responder(() => ARTIGOS.find((a) => a.id === id) ?? null)
}

export function carregarAjuda() {
  return responder(() => ({ categorias: CATEGORIAS, artigos: ARTIGOS }))
}
