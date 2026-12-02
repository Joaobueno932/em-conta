<script setup lang="ts">
import arquivo20 from '@/shared/assets/figma/arquivo-20-texto2.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-destaque.svg'
import ponto8 from '@/shared/assets/figma/ponto-8-destaque.svg'

/**
 * Fatura da caixa "Últimas faturas" ("InvoiceItem" de AD-01, lido pelo MCP figma): superfície com
 * borda, raio de 8 px, 10 × 12 px de respiro; documento de 20,4 px, referência de 14 px Medium,
 * situação de 12 px com o ponto verde de 8 px e o "baixar" de 19,2 px à direita.
 */
defineProps<{ referencia: string; situacao: string }>()
defineEmits<{ baixar: [] }>()
</script>

<template>
  <div class="item-fatura">
    <img :src="arquivo20" alt="" />
    <span class="textos">
      <span class="referencia">{{ referencia }}</span>
      <span class="situacao"><img :src="ponto8" alt="" />{{ situacao }}</span>
    </span>
    <button
      type="button"
      class="baixar"
      :aria-label="`Baixar fatura (${referencia})`"
      @click="$emit('baixar')"
    >
      <img :src="baixar19" alt="" />
    </button>
  </div>
</template>

<style scoped>
.item-fatura {
  display: flex;
  gap: 12px;
  align-items: center;
  align-self: stretch;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  line-height: normal;
}

img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.referencia {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.situacao {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.baixar {
  display: flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}
</style>
