/**
 * O que ainda não tem endpoint em Configurações: os perfis propostos do CF-XX, lidos pelo MCP figma
 * (aguardam a matriz de permissões); ver docs/lacunas-backend.md. Empresa, parâmetros, auditoria e
 * as preferências de notificação já vêm da API (configuracoes-api.ts).
 */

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
