<script setup lang="ts">
import busca18 from '@/shared/assets/figma/busca-18-texto2.svg'

/**
 * Busca dentro das janelas de vínculo ("Busca" de OV-D02 a OV-D05, lida pelo MCP figma): caixa com
 * borda e raio de 8 px, 10 × 14 px de respiro, lupa de 18 px e texto de 13 px. Filtra enquanto se
 * digita; o rótulo acessível é o próprio texto de ajuda.
 */
const modelo = defineModel<string>({ required: true })
defineProps<{ placeholder: string }>()
</script>

<template>
  <label class="campo-busca-janela">
    <img :src="busca18" alt="" />
    <input v-model="modelo" type="search" :placeholder :aria-label="placeholder" />
  </label>
</template>

<style scoped>
.campo-busca-janela {
  display: flex;
  gap: 10px;
  align-items: center;
  align-self: stretch;
  padding: 10px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.campo-busca-janela:focus-within {
  border-color: var(--cor-destaque);
  box-shadow: 0 0 0 3px var(--cor-destaque-suave);
}

img {
  display: block;
  flex-shrink: 0;
}

input {
  flex: 1 0 0;
  min-width: 0;
  padding: 0;
  border: none;
  outline: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 400;
  line-height: normal;
}

input::placeholder {
  color: var(--cor-texto-3);
}
</style>
