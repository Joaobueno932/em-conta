<script setup lang="ts">
import { useId } from 'vue'

import seta19 from '@/shared/assets/figma/seta-abaixo-19-texto2.svg'

/**
 * Campo de escolha dos popovers de filtro ("Form Field Box" de OV-P01 e OV-H01, lido pelo MCP
 * figma): rótulo de 12 px Medium; caixa com borda, raio de 8 px, 13 × 16 px de respiro, texto de
 * 15 px e a seta de 19,2 px à direita. `icone` vai à esquerda (calendário do período). É um
 * <select> nativo por baixo, para teclado e leitor de tela. `formulario` é o "Form Field" das
 * janelas (OV-C07): rótulo de 15 px Regular, 8 px acima da caixa. `desabilitado` apaga o campo
 * (o responsável de OV-A01, que o backend ainda não tem). `data` troca a escolha por um campo de
 * data no mesmo visual, com o calendário à esquerda e sem a seta ("Data prevista" de OV-D06).
 * `entrada` é a "Origem do contato" de NA-01: rótulo de 14 px Medium do Input, 6 px acima da caixa.
 * `placeholder` é a primeira opção, vazia, em cinza ("Selecione uma opção").
 */
const modelo = defineModel<string>({ required: true })
withDefaults(
  defineProps<{
    rotulo: string
    opcoes?: { valor: string; rotulo: string }[]
    icone?: string
    formulario?: boolean
    entrada?: boolean
    placeholder?: string
    obrigatorio?: boolean
    desabilitado?: boolean
    data?: boolean
  }>(),
  { opcoes: () => [] },
)
const id = useId()
</script>

<template>
  <div class="campo-escolha-filtro" :class="{ formulario, entrada, desabilitado }">
    <label :for="id">{{ rotulo }}<template v-if="obrigatorio"> *</template></label>
    <span class="caixa">
      <img v-if="icone" :src="icone" alt="" />
      <input
        v-if="data"
        :id="id"
        v-model="modelo"
        type="date"
        :required="obrigatorio"
        :disabled="desabilitado"
      />
      <select
        v-else
        :id="id"
        v-model="modelo"
        :required="obrigatorio"
        :disabled="desabilitado"
        :class="{ 'sem-escolha': placeholder && !modelo }"
      >
        <option v-if="placeholder" value="">{{ placeholder }}</option>
        <option v-for="o in opcoes" :key="o.valor" :value="o.valor">{{ o.rotulo }}</option>
      </select>
      <img v-if="!data" :src="seta19" alt="" class="seta" />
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

.formulario {
  gap: 8px;
}

.formulario label {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 400;
}

.entrada {
  gap: 6px;
}

.entrada label {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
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

.caixa:has(select:focus-visible),
.caixa:has(input:focus-visible) {
  border-color: var(--cor-destaque);
  box-shadow: 0 0 0 3px var(--cor-destaque-suave);
}

.caixa img {
  display: block;
  flex-shrink: 0;
  pointer-events: none;
}

select,
input {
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

.desabilitado .caixa {
  opacity: 0.55;
}

.desabilitado select {
  cursor: not-allowed;
}

select.sem-escolha {
  color: var(--cor-texto-3);
}

select option {
  color: var(--cor-texto);
}

select:focus,
input:focus {
  outline: none;
}

input::-webkit-calendar-picker-indicator {
  cursor: pointer;
  opacity: 0;
}
</style>
