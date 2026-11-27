<script setup lang="ts">
import { useId } from 'vue'

import seta19 from '@/shared/assets/figma/seta-abaixo-19-texto2.svg'

/**
 * Campo de escolha dos popovers de filtro ("Form Field Box" de OV-P01 e OV-H01, lido pelo MCP
 * figma): rótulo de 12 px Medium; caixa com borda, raio de 8 px, 13 × 16 px de respiro, texto de
 * 15 px e a seta de 19,2 px à direita. `icone` vai à esquerda (calendário do período). É um
 * <select> nativo por baixo, para teclado e leitor de tela.
 */
const modelo = defineModel<string>({ required: true })
defineProps<{ rotulo: string; opcoes: { valor: string; rotulo: string }[]; icone?: string }>()
const id = useId()
</script>

<template>
  <div class="campo-escolha-filtro">
    <label :for="id">{{ rotulo }}</label>
    <span class="caixa">
      <img v-if="icone" :src="icone" alt="" />
      <select :id="id" v-model="modelo">
        <option v-for="o in opcoes" :key="o.valor" :value="o.valor">{{ o.rotulo }}</option>
      </select>
      <img :src="seta19" alt="" class="seta" />
    </span>
  </div>
</template>

<style scoped>
.campo-escolha-filtro {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

label {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.caixa {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  box-sizing: border-box;
  padding: 0 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.caixa:has(select:focus-visible) {
  border-color: var(--cor-destaque);
  box-shadow: 0 0 0 3px var(--cor-destaque-suave);
}

.caixa img {
  display: block;
  flex-shrink: 0;
  pointer-events: none;
}

select {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  padding: 13px 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
  appearance: none;
  cursor: pointer;
}

select:focus {
  outline: none;
}
</style>
