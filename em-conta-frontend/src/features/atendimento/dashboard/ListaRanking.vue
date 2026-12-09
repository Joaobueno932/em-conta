<script setup lang="ts">
import { computed } from 'vue'

import { iniciais } from '../atendimento-api'
import { porcento } from './dashboard-formatos'

/**
 * "Ranking por valor/quantidade de contratos" (DA-01 e DA-04): posição (ou avatar de 28 px, no
 * Comercial), nome de 110 px, barra de 10 px, valor e participação. A maior barra ocupa 78% da
 * trilha, como no quadro.
 */
const props = defineProps<{
  titulo: string
  subtitulo: string
  itens: { nome: string; valor: number }[]
  formatar: (valor: number) => string
  larguraValor: number
  avatar?: boolean
}>()

const maior = computed(() => Math.max(1, ...props.itens.map((i) => i.valor)))
const total = computed(() => props.itens.reduce((s, i) => s + i.valor, 0))
</script>

<template>
  <section class="ranking" :aria-label="titulo">
    <h3>{{ titulo }}</h3>
    <p class="subtitulo">{{ subtitulo }}</p>
    <ol>
      <li v-for="(item, i) in itens" :key="item.nome">
        <span v-if="avatar" class="avatar" aria-hidden="true">{{ iniciais(item.nome) }}</span>
        <span v-else class="posicao">{{ i + 1 }}</span>
        <span class="nome">{{ item.nome }}</span>
        <span class="trilha" aria-hidden="true">
          <span class="preenchido" :style="{ width: `${(item.valor / maior) * 78}%` }" />
        </span>
        <span class="valor" :style="{ width: `${larguraValor}px` }">{{
          formatar(item.valor)
        }}</span>
        <span class="parte">{{ porcento(item.valor, total) }}</span>
      </li>
    </ol>
  </section>
</template>

<style scoped>
.ranking {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 12px rgb(20 64 31 / 5%);
}

h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.subtitulo {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

ol {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}

li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 3px 0;
}

.posicao {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.avatar {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 28px;
  height: 28px;
  border-radius: 14px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 9.5px;
  font-weight: 500;
}

.nome {
  flex-shrink: 0;
  width: 110px;
  font-size: 13px;
}

.trilha {
  display: flex;
  flex: 1 0 0;
  height: 10px;
  border-radius: 6px;
  background: var(--cor-superficie-2);
}

.preenchido {
  height: 10px;
  border-radius: 6px;
  background: linear-gradient(90deg, #1c8a3a, #34b85a);
}

.valor {
  flex-shrink: 0;
  font-size: 13px;
  font-weight: 600;
  text-align: right;
  white-space: nowrap;
}

.parte {
  flex-shrink: 0;
  width: 44px;
  color: var(--cor-texto-2);
  font-size: 12px;
  text-align: right;
}
</style>
