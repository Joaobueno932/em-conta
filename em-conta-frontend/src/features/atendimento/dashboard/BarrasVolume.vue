<script setup lang="ts">
import { computed } from 'vue'

import type { Barra } from './dashboard-formatos'

/**
 * "Volume por fila/etiqueta" (CardVolumePorFila, DA-01..03): barras de 12 px (rótulo de 84 px, valor
 * de 36 px) e, à direita, o total com divisória. A maior barra ocupa 74% da trilha, como no quadro;
 * as demais, na proporção. `segmentos` mostra "Em espera / Em andamento" no título.
 */
const props = defineProps<{
  titulo: string
  barras: Barra[]
  sufixoTotal: string
  segmentos?: { valor: string; rotulo: string }[]
}>()
const segmento = defineModel<string>('segmento', { default: '' })

const maior = computed(() => Math.max(1, ...props.barras.map((b) => b.valor)))
const total = computed(() => props.barras.reduce((s, b) => s + b.valor, 0))
</script>

<template>
  <section class="volume" :aria-label="titulo">
    <div class="barras">
      <div class="titulo">
        <h3>{{ titulo }}</h3>
        <span class="espaco" />
        <div v-if="segmentos" class="segmentos" role="group" :aria-label="`${titulo}: visão`">
          <button
            v-for="s in segmentos"
            :key="s.valor"
            type="button"
            :aria-pressed="segmento === s.valor"
            @click="segmento = s.valor"
          >
            {{ s.rotulo }}
          </button>
        </div>
      </div>
      <div v-for="b in barras" :key="b.rotulo" class="barra">
        <span class="rotulo">{{ b.rotulo }}</span>
        <span class="trilha" aria-hidden="true">
          <span class="preenchido" :style="{ width: `${(b.valor / maior) * 74}%` }" />
        </span>
        <span class="valor">{{ b.valor }}</span>
      </div>
    </div>
    <div class="total">
      <span class="rotulo-total">Total</span>
      <strong>{{ total }}</strong>
      <span class="sufixo">{{ sufixoTotal }}</span>
    </div>
  </section>
</template>

<style scoped>
.volume {
  display: flex;
  gap: 22px;
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 12px rgb(20 64 31 / 5%);
}

.barras {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.titulo {
  display: flex;
  align-items: center;
  gap: 12px;
}

h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.espaco {
  flex: 1 0 0;
}

.segmentos {
  display: flex;
  gap: 8px;
}

.segmentos button {
  padding: 7px 12px 7px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 400;
}

.segmentos button[aria-pressed='true'] {
  border-color: transparent;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.barra {
  display: flex;
  align-items: center;
  gap: 16px;
}

.rotulo {
  flex-shrink: 0;
  width: 84px;
  font-size: 13px;
}

.trilha {
  display: flex;
  flex: 1 0 0;
  height: 12px;
  border-radius: 6px;
  background: var(--cor-superficie-2);
}

.preenchido {
  height: 12px;
  border-radius: 6px;
  background: linear-gradient(90deg, #1c8a3a, #34b85a);
}

.valor {
  flex-shrink: 0;
  width: 36px;
  font-size: 14px;
  font-weight: 600;
}

.total {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
  padding-left: 20px;
  border-left: 1px solid var(--cor-borda);
}

.rotulo-total {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.total strong {
  font-size: 24px;
  font-weight: 600;
}

.sufixo {
  max-width: 80px;
  color: var(--cor-texto-2);
  font-size: 13px;
}
</style>
