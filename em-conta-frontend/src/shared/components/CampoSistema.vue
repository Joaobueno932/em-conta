<script setup lang="ts">
import { useId } from 'vue'

import cadeado16 from '@/shared/assets/figma/cadeado-16-texto3.svg'

/**
 * Campo preenchido pelo sistema ("Read-only Field" de NA-01, lido pelo MCP figma): rótulo de 13 px
 * Medium, caixa cinza com borda, raio de 8 px, 10 × 12 px de respiro, cadeado de 15,6 px e o valor
 * de 14 px em cinza; ajuda de 11 px abaixo. Não é editável.
 */
defineProps<{ rotulo: string; valor: string; ajuda?: string }>()
const id = useId()
</script>

<template>
  <div class="campo-sistema">
    <span :id="`${id}-rotulo`" class="rotulo">{{ rotulo }}</span>
    <span
      class="caixa"
      role="textbox"
      aria-readonly="true"
      :aria-labelledby="`${id}-rotulo`"
      :aria-describedby="ajuda ? `${id}-ajuda` : undefined"
    >
      <img :src="cadeado16" alt="" />
      {{ valor }}
    </span>
    <span v-if="ajuda" :id="`${id}-ajuda`" class="ajuda">{{ ajuda }}</span>
  </div>
</template>

<style scoped>
.campo-sistema {
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  color: var(--cor-texto);
  font-size: 13px;
  font-weight: 500;
}

.caixa {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 14px;
}

.caixa img {
  display: block;
  flex-shrink: 0;
}

.ajuda {
  color: var(--cor-texto-3);
  font-size: 11px;
}
</style>
