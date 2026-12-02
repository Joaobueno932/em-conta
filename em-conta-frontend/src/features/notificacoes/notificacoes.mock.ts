import { computed, reactive } from 'vue'
import type { RouteLocationRaw } from 'vue-router'

import alerta18 from '@/shared/assets/figma/alerta-18-destaque-forte.svg'
import aperto18 from '@/shared/assets/figma/aperto-18-texto.svg'
import assinatura18 from '@/shared/assets/figma/assinatura-18-destaque-forte.svg'
import documento18 from '@/shared/assets/figma/documento-18-destaque-forte.svg'
import moeda18 from '@/shared/assets/figma/moeda-18-destaque-forte.svg'
import relogio18 from '@/shared/assets/figma/relogio-18-destaque-forte.svg'

/**
 * Notificações do sino (NT-01..NT-09 e a proposta REV-NT-01/04/10, lidas pelo MCP figma). Não há
 * endpoint de notificações: os itens são os dos quadros, num estado do navegador (não persiste).
 * Ler não resolve pendência nem altera registro; abrir marca como lida e leva ao registro;
 * "Pagamento confirmado" demonstra o registro indisponível (NT-08). Ver docs/lacunas-backend.md.
 */
export interface Notificacao {
  id: number
  titulo: string
  detalhe: string
  quando: string
  icone: string
  lida: boolean
  /** Sem destino: o registro não está mais disponível (NT-08). */
  para?: RouteLocationRaw
}

const INICIAIS: Notificacao[] = [
  {
    id: 1,
    titulo: 'Oportunidade atribuída a você',
    detalhe: 'OP-0412 · Funil de vendas',
    quando: 'há 5 min',
    icone: aperto18,
    lida: false,
    para: { name: 'oportunidades' },
  },
  {
    id: 2,
    titulo: 'Tarefa comercial atrasada',
    detalhe: '“Retornar ligação” · OP-0377',
    quando: 'há 1 h',
    icone: relogio18,
    lida: false,
    para: { name: 'oportunidades' },
  },
  {
    id: 3,
    titulo: 'Assinaturas do contrato concluídas',
    detalhe: 'CT-2026-0188 · Contratos',
    quando: 'há 2 h',
    icone: assinatura18,
    lida: false,
    para: { name: 'contratos' },
  },
  {
    id: 4,
    titulo: 'Documento recebido para conferência',
    detalhe: 'Pendência documental · Associados',
    quando: 'ontem',
    icone: documento18,
    lida: true,
    para: { name: 'pendencias' },
  },
  {
    id: 5,
    titulo: 'Falha na emissão de cobrança',
    detalhe: 'COB-10519 · Financeiro',
    quando: 'ontem',
    icone: alerta18,
    lida: true,
    para: { name: 'cobrancas' },
  },
  {
    id: 6,
    titulo: 'Pagamento confirmado',
    detalhe: 'COB-10512 · Financeiro',
    quando: '2 dias',
    icone: moeda18,
    lida: true,
  },
]

const estado = reactive({ itens: INICIAIS.map((n) => ({ ...n })) })

export const notificacoes = computed(() => estado.itens)
export const naoLidas = computed(() => estado.itens.filter((n) => !n.lida).length)

export function marcarLida(id: number) {
  const n = estado.itens.find((i) => i.id === id)
  if (n) n.lida = true
}

export function marcarTodasLidas() {
  estado.itens.forEach((n) => (n.lida = true))
}

/** Volta ao estado dos quadros (testes e demonstração). */
export function reiniciarNotificacoesDemo() {
  estado.itens = INICIAIS.map((n) => ({ ...n }))
}
