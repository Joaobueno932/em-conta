import type { RouteRecordNormalized } from 'vue-router'

/**
 * Leitura das permissões reais (códigos "modulo:acao" do backend, enum Permissao) para a tela de
 * Perfis e permissões: rótulo da área e da ação, agrupamento por área e as telas que cada permissão
 * libera, tiradas de `meta.permissao` das rotas (as mesmas que os guardas de src/app/guards.ts
 * conferem). A autorização continua sendo do servidor.
 */
const AREAS: Record<string, string> = {
  usuarios: 'Usuários',
  associados: 'Associados',
  ucs: 'Unidades consumidoras',
  usinas: 'Usinas',
  'vinculos-usina': 'Vínculos de usina',
  atendimento: 'Atendimento',
  setores: 'Atendimento · setores',
  etiquetas: 'Atendimento · etiquetas',
  triagem: 'Atendimento · triagem',
  'respostas-rapidas': 'Atendimento · respostas rápidas',
}

const ACOES: Record<string, string> = {
  consultar: 'Consultar',
  cadastrar: 'Cadastrar',
  editar: 'Editar',
  convidar: 'Convidar',
  'atribuir-perfis': 'Atribuir perfis',
  'alterar-situacao': 'Ativar e desativar',
  'consultar-historico': 'Consultar histórico',
  criar: 'Criar',
  encerrar: 'Encerrar',
  assumir: 'Assumir',
  responder: 'Responder',
  transferir: 'Transferir',
  'vincular-associado': 'Vincular associado',
  reprocessar: 'Reprocessar',
  classificar: 'Classificar',
  configurar: 'Configurar',
}

export function areaDaPermissao(codigo: string) {
  const area = codigo.split(':')[0] ?? codigo
  return AREAS[area] ?? area
}

export function acaoDaPermissao(codigo: string) {
  const acao = codigo.split(':')[1] ?? codigo
  return ACOES[acao] ?? acao
}

/** Permissões agrupadas por área, na ordem em que chegam. */
export function agruparPorArea(codigos: readonly string[]) {
  const grupos = new Map<string, string[]>()
  for (const c of codigos) {
    const area = areaDaPermissao(c)
    grupos.set(area, [...(grupos.get(area) ?? []), c])
  }
  return [...grupos].map(([area, permissoes]) => ({ area, permissoes }))
}

const TITULOS_ROTA: Record<string, string> = {
  usuarios: 'Usuários',
  usuario: 'Detalhe do usuário',
  'perfis-permissoes': 'Perfis e permissões',
  associados: 'Associados',
  'associados-visao-geral': 'Associados · visão geral',
  associado: 'Ficha do associado',
  usinas: 'Usinas',
  usina: 'Detalhe da usina',
  atendimento: 'Atendimento',
  'atendimento-historico': 'Histórico geral',
  'atendimento-dashboard': 'Dashboard de atendimento',
  'atendimento-massa': 'Mensagens em massa',
  'atendimento-respostas-rapidas': 'Respostas rápidas',
  'atendimento-setores-etiquetas': 'Setores e etiquetas',
  'atendimento-triagem': 'Triagem do WhatsApp',
}

/** Telas (rotas nomeadas) que exigem cada permissão. */
export function telasPorPermissao(rotas: readonly RouteRecordNormalized[]) {
  const mapa = new Map<string, string[]>()
  for (const r of rotas) {
    const p = r.meta.permissao
    if (!p || typeof r.name !== 'string') continue
    const titulo = TITULOS_ROTA[r.name] ?? r.name
    mapa.set(p, [...new Set([...(mapa.get(p) ?? []), titulo])])
  }
  return mapa
}
