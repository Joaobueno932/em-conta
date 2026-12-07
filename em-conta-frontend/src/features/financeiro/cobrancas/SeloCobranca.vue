<script setup lang="ts">
import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import ampulheta14 from '@/shared/assets/figma/ampulheta-14-texto2.svg'
import check14 from '@/shared/assets/figma/check-circulo-14-destaque-forte.svg'
import moedas14 from '@/shared/assets/figma/moedas-14-alerta.svg'
import relogio14 from '@/shared/assets/figma/relogio-14-info.svg'
import x14 from '@/shared/assets/figma/x-circulo-14-erro.svg'

import { ROTULOS_SITUACAO, type SituacaoFinanceira } from './cobrancas-api'

/**
 * Selo "Situação financeira" (FN-01, lido pelo MCP figma): 4 × 9/11 px de respiro, raio de 14 px,
 * ícone de 14,4 px e 12 px Medium, no fundo suave do tom.
 */
defineProps<{ situacao: SituacaoFinanceira }>()

const SELOS: Record<SituacaoFinanceira, { icone: string; tom: string }> = {
  PAGA: { icone: check14, tom: 'destaque' },
  VENCIDA: { icone: alerta14, tom: 'erro' },
  PARCIAL: { icone: moedas14, tom: 'alerta' },
  AGUARDANDO: { icone: relogio14, tom: 'info' },
  PROCESSANDO: { icone: ampulheta14, tom: 'neutro' },
  FALHA: { icone: x14, tom: 'erro' },
  RENEGOCIADA: { icone: moedas14, tom: 'neutro' },
  CANCELADA: { icone: x14, tom: 'neutro' },
}
</script>

<template>
  <span class="selo-cobranca" :class="`selo-cobranca--${SELOS[situacao].tom}`">
    <img :src="SELOS[situacao].icone" alt="" width="14.4" height="14.4" />
    {{ ROTULOS_SITUACAO[situacao] }}
  </span>
</template>

<style scoped>
.selo-cobranca {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-cobranca img {
  display: block;
  flex-shrink: 0;
}

.selo-cobranca--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-cobranca--erro {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.selo-cobranca--alerta {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.selo-cobranca--info {
  background: var(--cor-info-suave);
  color: var(--cor-info);
}

.selo-cobranca--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}
</style>
