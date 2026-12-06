import { reactive } from 'vue'

import { responder } from '@/features/associados/simulacao.mock'

/**
 * O que ainda não tem endpoint em Configurações: as preferências de notificação (CF-10, dependem da
 * definição de quais eventos geram aviso) e os perfis propostos do CF-XX, lidos pelo MCP figma.
 * Ficam no navegador e valem só nesta visita; ver docs/lacunas-backend.md. Empresa, parâmetros e
 * auditoria já vêm da API (configuracoes-api.ts).
 */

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

const estado = reactive({
  preferencias: structuredClone(PREFERENCIAS_INICIAIS),
})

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
  estado.preferencias = structuredClone(PREFERENCIAS_INICIAIS)
}
