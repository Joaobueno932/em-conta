<script setup lang="ts" generic="T extends string">
import { useId } from 'vue'

import check14 from '@/shared/assets/figma/check-14-destaque-forte.svg'

/**
 * Grupo de chips dos popovers de filtro (OV-P01 e OV-H01, lidos pelo MCP figma): rótulo de 12 px
 * Medium, 12 px acima dos chips, como os demais blocos do popover; chips com raio de 6 px, 6 × 12
 * px de respiro e 13 px. O marcado ganha fundo verde-claro, borda verde e o check de 14,4 px.
 * Com um valor, escolha única (clicar no marcado o desmarca); com uma lista, vários marcados, como a
 * situação da assinatura em OV-C01. `desabilitado` apaga o grupo (filtro ainda sem dados no backend,
 * como a situação do cliente em OV-A01).
 */
const modelo = defineModel<T | '' | T[]>({ required: true })
defineProps<{ rotulo: string; opcoes: { valor: T; rotulo: string }[]; desabilitado?: boolean }>()
const idRotulo = useId()

const marcado = (valor: T) =>
  Array.isArray(modelo.value) ? modelo.value.includes(valor) : modelo.value === valor

function alternar(valor: T) {
  if (Array.isArray(modelo.value))
    modelo.value = marcado(valor)
      ? modelo.value.filter((v) => v !== valor)
      : [...modelo.value, valor]
  else modelo.value = modelo.value === valor ? '' : valor
}
</script>

<template>
  <div class="chips-filtro" role="group" :aria-labelledby="idRotulo">
    <span :id="idRotulo" class="rotulo">{{ rotulo }}</span>
    <div class="chips">
      <button
        v-for="o in opcoes"
        :key="o.valor"
        type="button"
        class="chip"
        :class="{ marcado: marcado(o.valor) }"
        :aria-pressed="marcado(o.valor)"
        :disabled="desabilitado"
        @click="alternar(o.valor)"
      >
        <img v-if="marcado(o.valor)" :src="check14" alt="" />
        {{ o.rotulo }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.chips-filtro {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rotulo {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  line-height: normal;
  cursor: pointer;
}

.chip.marcado {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.chip:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.chip img {
  display: block;
}
</style>
