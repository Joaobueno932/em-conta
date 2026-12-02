import { reactive } from 'vue'

import { responder } from '@/features/associados/simulacao.mock'

/**
 * Dados das seções de Configurações sem endpoint (CF-06/07 Empresa, CF-10 Preferências, CF-11
 * Parâmetros, CF-12 Auditoria e os perfis propostos do CF-XX), lidos pelo MCP figma. Ficam no
 * navegador e valem só nesta visita; ver docs/lacunas-backend.md.
 */

export interface Empresa {
  razaoSocial: string
  cnpj: string
  nomeFantasia: string
  email: string
  telefone: string
  endereco: string
  cidadeUf: string
  cep: string
}

const EMPRESA_INICIAL: Empresa = {
  razaoSocial: 'Em Conta — Energia Renovável',
  cnpj: '**.***.***/0001-**',
  nomeFantasia: 'Em Conta',
  email: 'contato@emconta.com.br',
  telefone: '(67) 3***-0000',
  endereco: 'Rua ilustrativa, 100 · Centro',
  cidadeUf: 'Campo Grande / MS',
  cep: '79***-000',
}

export interface Preferencia {
  id: string
  titulo: string
  descricao: string
  ligada: boolean
  obrigatoria?: boolean
}
export interface GrupoPreferencias {
  titulo: string
  subtitulo: string
  itens: Preferencia[]
}

const aviso = 'Aviso pessoal no sistema'
const PREFERENCIAS_INICIAIS: GrupoPreferencias[] = [
  {
    titulo: 'Atendimento',
    subtitulo: 'Avisos pessoais',
    itens: [
      {
        id: 'conversa-atribuida',
        titulo: 'Nova conversa atribuída a mim',
        descricao: aviso,
        ligada: true,
      },
      {
        id: 'sem-resposta',
        titulo: 'Mensagem sem resposta há mais de 24 h',
        descricao: aviso,
        ligada: true,
      },
    ],
  },
  {
    titulo: 'Oportunidades e tarefas',
    subtitulo: 'Avisos pessoais',
    itens: [
      {
        id: 'oportunidade',
        titulo: 'Oportunidade atribuída a mim',
        descricao: aviso,
        ligada: true,
      },
      {
        id: 'tarefa-atrasada',
        titulo: 'Tarefa comercial atrasada',
        descricao: aviso,
        ligada: true,
      },
    ],
  },
  {
    titulo: 'Contratos e assinaturas',
    subtitulo: 'Avisos pessoais',
    itens: [
      { id: 'assinaturas', titulo: 'Assinaturas concluídas', descricao: aviso, ligada: true },
      {
        id: 'falha-assinatura',
        titulo: 'Falha no envio para assinatura',
        descricao: aviso,
        ligada: false,
      },
    ],
  },
  {
    titulo: 'Pendências documentais',
    subtitulo: 'Avisos pessoais',
    itens: [
      {
        id: 'documento',
        titulo: 'Documento recebido para conferência',
        descricao: aviso,
        ligada: true,
      },
    ],
  },
  {
    titulo: 'Financeiro',
    subtitulo: 'Avisos pessoais',
    itens: [
      {
        id: 'falha-cobranca',
        titulo: 'Falha na emissão de cobrança',
        descricao: aviso,
        ligada: true,
      },
      { id: 'pagamento', titulo: 'Pagamento confirmado', descricao: aviso, ligada: false },
    ],
  },
  {
    titulo: 'Alertas administrativos',
    subtitulo: 'Alertas operacionais do sistema — obrigatórios para o seu perfil',
    itens: [
      {
        id: 'integracao',
        titulo: 'Falha de integração',
        descricao: 'Alerta operacional · não pode ser desligado',
        ligada: true,
        obrigatoria: true,
      },
    ],
  },
]

export interface Parametro {
  id: string
  titulo: string
  subtitulo: string
  valor: number
  unidade: 'horas' | 'dias'
  alcance: string
  origem: string
  ultimaAlteracao: string
  nota: string
}

const PARAMETROS_INICIAIS: Parametro[] = [
  {
    id: 'lembrete-assinatura',
    titulo: 'Lembrete de assinatura pendente',
    subtitulo: 'Tempo sem assinatura até registrar e encaminhar lembrete',
    valor: 24,
    unidade: 'horas',
    alcance: 'Solicitações de assinatura enviadas após a alteração',
    origem: 'Especificação RN-CON-06',
    ultimaAlteracao: '12/03/2026 · Pedro Costa',
    nota: 'Vale para solicitações de assinatura enviadas após a alteração. Lembretes já agendados e contratos emitidos não mudam. Autoria e data serão registradas.',
  },
  {
    id: 'descadastramento',
    titulo: 'Atraso para iniciar descadastramento por inadimplência',
    subtitulo: 'Dias de atraso que encaminham a régua e o descadastramento',
    valor: 60,
    unidade: 'dias',
    alcance: 'Cobranças vencidas após a alteração; régua de comunicação pendente',
    origem: 'Especificação RN-SAI-01 / RN-SAI-04',
    ultimaAlteracao: '12/03/2026 · Pedro Costa',
    nota: 'Vale para atrasos após a alteração. Lembretes já agendados e contratos emitidos não mudam. Autoria e data serão registradas.',
  },
]

export interface RegistroAuditoria {
  id: number
  quando: string
  autor: string
  sistema?: boolean
  area: string
  acao: string
  registro: string
  origem: string
  justificativa: string
  antes?: string
  depois?: string
}

const AUDITORIA_INICIAL: RegistroAuditoria[] = [
  {
    id: 6,
    quando: '21/10/2026 10:12',
    autor: 'João Lucas',
    area: 'Documentos',
    acao: 'Disponibilizou versão v4',
    registro: 'Termo de Adesão — PF',
    origem: 'Documentos › Modelos',
    justificativa: 'Nova versão do termo com a cláusula de vigência revisada',
  },
  {
    id: 5,
    quando: '21/10/2026 09:40',
    autor: 'João Lucas',
    area: 'Usuários',
    acao: 'Convidou usuário',
    registro: 'Carla Souza',
    origem: 'Configurações › Usuários',
    justificativa: 'Entrada na equipe comercial',
  },
  {
    id: 4,
    quando: '20/10/2026 17:05',
    autor: 'Ana Lima (Gestão)',
    area: 'Empresa',
    acao: 'Alterou contato institucional',
    registro: 'Dados da empresa',
    origem: 'Configurações › Empresa',
    justificativa: 'Atualização do canal de contato',
    antes: 'contato@emconta.com',
    depois: 'contato@emconta.com.br',
  },
  {
    id: 3,
    quando: '19/10/2026 08:00',
    autor: 'Sistema',
    sistema: true,
    area: 'Integrações',
    acao: 'Falha de conexão registrada',
    registro: 'Solução 360',
    origem: 'Integrações › Solução 360',
    justificativa: 'Registro automático do sistema',
  },
  {
    id: 2,
    quando: '15/10/2026 11:22',
    autor: 'João Lucas',
    area: 'Usuários',
    acao: 'Desativou acesso',
    registro: 'Rafael Nunes',
    origem: 'Configurações › Usuários',
    justificativa: 'Desligamento da equipe',
  },
  {
    id: 1,
    quando: '12/03/2026 09:00',
    autor: 'Pedro Costa',
    area: 'Parâmetros',
    acao: 'Definiu lembrete de assinatura',
    registro: '24 horas',
    origem: 'Configurações › Parâmetros do sistema',
    justificativa: 'Definição inicial (RN-CON-06)',
  },
]

const estado = reactive({
  empresa: { ...EMPRESA_INICIAL },
  preferencias: structuredClone(PREFERENCIAS_INICIAIS),
  parametros: structuredClone(PARAMETROS_INICIAIS),
  auditoria: structuredClone(AUDITORIA_INICIAL),
})

const agora = () => {
  const d = new Date()
  const dd = (n: number) => String(n).padStart(2, '0')
  return `${dd(d.getDate())}/${dd(d.getMonth() + 1)}/${d.getFullYear()} ${dd(d.getHours())}:${dd(d.getMinutes())}`
}

function auditar(r: Omit<RegistroAuditoria, 'id' | 'quando'>) {
  const id = Math.max(0, ...estado.auditoria.map((a) => a.id)) + 1
  estado.auditoria.unshift({ ...r, id, quando: agora() })
}

export function obterEmpresa() {
  return responder(() => ({ ...estado.empresa }))
}

export function salvarEmpresa(dados: Empresa, autor: string) {
  return responder(() => {
    const antes = estado.empresa
    const alterados = (Object.keys(dados) as (keyof Empresa)[]).filter((k) => antes[k] !== dados[k])
    estado.empresa = { ...dados }
    if (alterados.length)
      auditar({
        autor,
        area: 'Empresa',
        acao: 'Alterou dados da empresa',
        registro: 'Dados da empresa',
        origem: 'Configurações › Empresa',
        justificativa: 'Edição dos dados da empresa',
        antes: alterados.map((k) => antes[k]).join(' · '),
        depois: alterados.map((k) => dados[k]).join(' · '),
      })
    return { ...estado.empresa }
  })
}

export function listarPreferencias() {
  return responder(() => estado.preferencias)
}

export function alterarPreferencia(id: string, ligada: boolean) {
  return responder(() => {
    const item = estado.preferencias.flatMap((g) => g.itens).find((i) => i.id === id)
    if (item && !item.obrigatoria) item.ligada = ligada
    return item
  })
}

export function listarParametros() {
  return responder(() => estado.parametros)
}

export function alterarParametro(id: string, valor: number, justificativa: string, autor: string) {
  return responder(() => {
    const p = estado.parametros.find((i) => i.id === id)
    if (!p) return undefined
    const antes = `${p.valor} ${p.unidade}`
    p.valor = valor
    p.ultimaAlteracao = `${agora().slice(0, 10)} · ${autor}`
    auditar({
      autor,
      area: 'Parâmetros',
      acao: `Alterou ${p.titulo.toLowerCase()}`,
      registro: `${valor} ${p.unidade}`,
      origem: 'Configurações › Parâmetros do sistema',
      justificativa,
      antes,
      depois: `${valor} ${p.unidade}`,
    })
    return p
  })
}

export function listarAuditoria() {
  return responder(() => estado.auditoria)
}

/** Perfis do CF-XX (proposta): descrições ilustrativas, ainda não validadas. */
export const PERFIS_PROPOSTOS = [
  {
    nome: 'Comercial',
    descricao: 'Acompanha oportunidades de venda e o relacionamento com potenciais associados.',
  },
  { nome: 'Atendimento', descricao: 'Acompanha o atendimento aos associados e suas solicitações.' },
  { nome: 'Operação', descricao: 'Acompanha as geradoras e as atividades operacionais.' },
  { nome: 'Financeiro', descricao: 'Acompanha cobranças, pagamentos e informações financeiras.' },
  { nome: 'Gestão', descricao: 'Acompanha indicadores e resultados para apoiar decisões.' },
  {
    nome: 'Administração',
    descricao: 'Gerencia configurações da plataforma e acessos dos usuários.',
  },
]

/** Matriz demonstrativa do Perfil Comercial (ST-06): referência em validação (RN-POR-03). */
export const MATRIZ_COMERCIAL = [
  { area: 'Funil de vendas', acesso: 'Consultar e editar oportunidades atribuídas' },
  { area: 'Associados', acesso: 'Consultar cadastro' },
  { area: 'Documentos', acesso: 'Consultar modelos (somente leitura)' },
  { area: 'Financeiro', acesso: 'Sem acesso' },
  { area: 'Configurações', acesso: 'Minha conta e preferências' },
]

/** Volta aos dados dos quadros (testes). */
export function reiniciarConfiguracoesDemo() {
  estado.empresa = { ...EMPRESA_INICIAL }
  estado.preferencias = structuredClone(PREFERENCIAS_INICIAIS)
  estado.parametros = structuredClone(PARAMETROS_INICIAIS)
  estado.auditoria = structuredClone(AUDITORIA_INICIAL)
}
