import { responder } from '@/features/associados/simulacao.mock'

/**
 * "Mensagens em massa" (MM-01/MM-02 e modais 832:66393, 839:75168, 838:66800, lidos pelo MCP figma).
 * Não há endpoint de envio em massa nem de histórico de envios: destinatários, envio e histórico são
 * ilustrativos (ver docs/lacunas-backend.md). Os destinatários seguem os filtros da tela (situação,
 * fila e atendente) sobre os contatos de demonstração.
 */

export interface Contato {
  id: number
  nome: string
  telefone: string
  situacao: 'EM_ATENDIMENTO' | 'AGUARDANDO'
  fila: string
  atendente?: string
}

const NOMES = [
  'Fernando Almeida',
  'Ana Souza',
  'Marcelo Pereira',
  'Rafael Costa',
  'Carla Mendes',
  'Bruno Santos',
  'Elisângela',
  'Arnaldo Junior',
  'Casa de Bolos Barão',
  'Prefeitura de Maracaju',
  'Luciana Lima',
  'Paulo Oliveira',
  'Mariana Rocha',
  'Gustavo Nunes',
  'Patrícia Gomes',
  'Ricardo Alves',
  'Juliana Prado',
  'Eduardo Ramos',
  'Beatriz Campos',
  'Thiago Moreira',
  'Sandra Vieira',
  'Felipe Duarte',
  'Renata Freitas',
  'Diego Martins',
  'Cooperativa Rio Verde',
  'Helena Barros',
  'Vinícius Teixeira',
  'Aline Cardoso',
  'Otávio Lopes',
  'Marta Ribeiro',
]
const ATENDENTES = ['João Lucas', 'Pedro Lima', 'Mariana Costa']
export const FILAS = ['Financeiro', 'Comercial', 'Suporte']

// Financeiro tem 24 contatos (MM-01); Prefeitura de Maracaju começa fora da seleção (832:66393).
export const CONTATOS: Contato[] = NOMES.map((nome, i) => ({
  id: i + 1,
  nome,
  telefone: '67 91234-5678',
  situacao: i % 3 === 0 ? 'AGUARDANDO' : 'EM_ATENDIMENTO',
  fila: i < 25 ? 'Financeiro' : FILAS[(i % 2) + 1]!,
  ...(i % 3 === 0 ? {} : { atendente: ATENDENTES[i % ATENDENTES.length] }),
}))
export const ATENDENTES_MASSA = ATENDENTES
export const FORA_DA_SELECAO = [10]

export const MENSAGEM_PADRAO =
  'Olá! Nosso atendimento está com um volume maior de mensagens hoje. Vamos responder assim que possível. Agradecemos a compreensão.'
export const LIMITE_MENSAGEM = 1000

export interface Envio {
  id: number
  mensagem: string
  destinatarios: number[]
  envio: string
  atendentes: string
  fila: string
}

let envios: Envio[] = [
  {
    id: 4,
    mensagem: MENSAGEM_PADRAO,
    destinatarios: CONTATOS.slice(0, 24).map((c) => c.id),
    envio: '23/11/2026 - 08:00',
    atendentes: 'Todos',
    fila: 'Financeiro',
  },
  {
    id: 3,
    mensagem:
      'Informamos que nossa equipe estará em treinamento amanhã, podendo haver atraso nas respostas. Agradecemos pela paciência.',
    destinatarios: CONTATOS.slice(0, 15).map((c) => c.id),
    envio: '24/11/2026 - 09:30',
    atendentes: 'Todos',
    fila: 'Comercial',
  },
  {
    id: 2,
    mensagem:
      'Estamos atualizando nosso sistema para melhorar sua experiência. Durante este período, algumas funcionalidades podem estar indisponíveis.',
    destinatarios: CONTATOS.slice(0, 30).map((c) => c.id),
    envio: '25/11/2026 - 14:00',
    atendentes: 'Todos',
    fila: 'Financeiro',
  },
]

export function filtrarContatos(filtro: {
  situacoes: Contato['situacao'][]
  fila: string
  atendente: string
}) {
  return CONTATOS.filter(
    (c) =>
      filtro.situacoes.includes(c.situacao) &&
      (!filtro.fila || c.fila === filtro.fila) &&
      (!filtro.atendente || c.atendente === filtro.atendente),
  )
}

export function listarEnvios() {
  return responder(() => [...envios])
}

const doisDigitos = (n: number) => String(n).padStart(2, '0')

export function enviarEmMassa(dados: Omit<Envio, 'id' | 'envio'>) {
  const agora = new Date()
  const envio: Envio = {
    ...dados,
    id: Math.max(0, ...envios.map((e) => e.id)) + 1,
    envio:
      `${doisDigitos(agora.getDate())}/${doisDigitos(agora.getMonth() + 1)}/${agora.getFullYear()}` +
      ` - ${doisDigitos(agora.getHours())}:${doisDigitos(agora.getMinutes())}`,
  }
  return responder(() => {
    envios = [envio, ...envios]
    return envio
  })
}
