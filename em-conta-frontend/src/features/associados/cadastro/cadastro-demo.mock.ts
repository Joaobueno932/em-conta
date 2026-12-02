import { reactive } from 'vue'

import { ORIGENS } from '@/features/funil/funil.mock'

/**
 * Listas do formulário de associado (NA-01 a NA-05, ED-01 e os overlays de equipe, tags e campos
 * personalizados) que o backend ainda não tem (docs/lacunas-backend.md): equipe Em Conta com o
 * papel de cada pessoa, tags, origem do contato, usinas para o vínculo inicial e o catálogo de
 * campos personalizados. Nada daqui fala com a API; o catálogo e as tags criadas valem até
 * recarregar a página.
 */
export interface UsuarioEquipe {
  nome: string
  papel: string
}

// Modal — Selecionar Responsáveis / Compartilhar com (859:79792, 859:79965).
export const EQUIPE_CADASTRO: UsuarioEquipe[] = [
  { nome: 'Pedro Costa', papel: 'Financeiro' },
  { nome: 'Mariana Alves', papel: 'Atendente' },
  { nome: 'Julia Santos', papel: 'Administrador' },
  { nome: 'Ana Souza', papel: 'Financeiro' },
  { nome: 'Marcelo Pereira', papel: 'Atendente' },
  { nome: 'Rafael Costa', papel: 'Atendente' },
  { nome: 'João Silva', papel: 'Comercial' },
  { nome: 'Ana Lima', papel: 'Comercial' },
]

export const ORIGENS_CONTATO = ['Prospecção comercial', ...ORIGENS]
export const USINAS_CADASTRO = ['Serra Solar', 'Vale Verde', 'Sol Nascente', 'Boa Energia']
export const GENEROS = ['Feminino', 'Masculino', 'Outro', 'Prefiro não informar']
export const ESTADOS_CIVIS = [
  'Solteira(o)',
  'Casada(o)',
  'Divorciada(o)',
  'Viúva(o)',
  'União estável',
]
export const NACIONALIDADES = ['Brasileira', 'Estrangeira']

// Popover - Gerenciar Tags (859:79724): as tags já usadas na base.
const tags = reactive(['Alta Prioridade', 'Agronegócio', 'Escritório'])
export const tagsExistentes = (): readonly string[] => tags
export function criarTag(nome: string) {
  const limpo = nome.trim()
  if (limpo && !tags.some((t) => t.toLowerCase() === limpo.toLowerCase())) tags.push(limpo)
}

// Modal — Gerenciar campos personalizados (875:73520).
export type TipoCampo = 'Texto curto' | 'Data' | 'Sim/Não'
export interface CampoPersonalizado {
  id: number
  nome: string
  tipo: TipoCampo
  descricao: string
  obrigatorio: boolean
  ativo: boolean
}

let proximo = 1
const campo = (nome: string, tipo: TipoCampo, ativo = true): CampoPersonalizado => ({
  id: proximo++,
  nome,
  tipo,
  descricao: '',
  obrigatorio: false,
  ativo,
})
const catalogo = reactive<CampoPersonalizado[]>([
  campo('Segmento', 'Texto curto'),
  campo('Número do contrato', 'Texto curto'),
  campo('Data de vistoria', 'Data'),
  campo('Possui documentação?', 'Sim/Não', false),
])
export const TIPOS_CAMPO: TipoCampo[] = ['Texto curto', 'Data', 'Sim/Não']

export const camposPersonalizados = (): readonly CampoPersonalizado[] => catalogo

export function salvarCampo(dados: Omit<CampoPersonalizado, 'id' | 'ativo'>, id?: number) {
  const existente = catalogo.find((c) => c.id === id)
  if (existente) Object.assign(existente, dados)
  else catalogo.push({ ...dados, id: proximo++, ativo: true })
}

export function alternarCampo(id: number) {
  const c = catalogo.find((x) => x.id === id)
  if (c) c.ativo = !c.ativo
}

export function excluirCampo(id: number) {
  const i = catalogo.findIndex((c) => c.id === id)
  if (i >= 0) catalogo.splice(i, 1)
}

/** Para os testes: volta o catálogo e as tags ao estado das pranchas. */
export function reiniciarCadastroDemo() {
  tags.splice(0, tags.length, 'Alta Prioridade', 'Agronegócio', 'Escritório')
  proximo = 1
  catalogo.splice(
    0,
    catalogo.length,
    campo('Segmento', 'Texto curto'),
    campo('Número do contrato', 'Texto curto'),
    campo('Data de vistoria', 'Data'),
    campo('Possui documentação?', 'Sim/Não', false),
  )
}
