<script setup lang="ts">
import { computed } from 'vue'

import check14 from '@/shared/assets/figma/check-circulo-14-destaque-forte.svg'
import link14 from '@/shared/assets/figma/link-14-destaque-forte.svg'
import relogio14 from '@/shared/assets/figma/relogio-14-texto2.svg'
import x14 from '@/shared/assets/figma/x-circulo-14-erro.svg'

import type { SituacaoLink } from './links.mock'

/**
 * Selos "Situação do link" e "Pagamento" (LK-01, lidos pelo MCP figma): 4 × 9/11 px, raio de 14 px,
 * ícone de 14,4 px e 12 px Medium. A situação do link não indica pagamento — são dois selos.
 */
const props = defineProps<{ situacao?: SituacaoLink; pago?: boolean }>()

const selo = computed(() => {
  if (props.situacao === 'ATIVO') return { tom: 'destaque', icone: link14, rotulo: 'Link ativo' }
  if (props.situacao === 'EXPIRADO')
    return { tom: 'neutro', icone: relogio14, rotulo: 'Link expirado' }
  if (props.situacao === 'FALHA') return { tom: 'erro', icone: x14, rotulo: 'Falha na criação' }
  return props.pago
    ? { tom: 'destaque', icone: check14, rotulo: 'Pago' }
    : { tom: 'neutro', icone: relogio14, rotulo: 'Não confirmado' }
})
</script>

<template>
  <span class="selo-link" :class="`selo-link--${selo.tom}`">
    <img :src="selo.icone" alt="" width="14.4" height="14.4" />
    {{ selo.rotulo }}
  </span>
</template>

<style scoped>
.selo-link {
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

.selo-link img {
  display: block;
  flex-shrink: 0;
}

.selo-link--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-link--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.selo-link--erro {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}
</style>
