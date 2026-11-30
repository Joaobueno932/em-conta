<script setup lang="ts">
import { useId } from 'vue'

import seta19 from '@/shared/assets/figma/seta-abaixo-19-texto2.svg'

import { UFS } from './usinas-api'

/**
 * "Cidade / UF" do cadastro de usina (OV-U06 e UI-02, lidos pelo MCP figma): o "Form Field" de
 * escolha — rótulo de 15 px, caixa com 13 × 16 px de respiro e a seta de 19,2 px. O protótipo mostra
 * "Rio Brilhante / MS" num campo só; a API guarda cidade (texto livre) e UF, então a caixa tem a
 * cidade digitável seguida da UF escolhida. `entrada` usa o visual do "Input" (rótulo de 14 px
 * Medium, caixa de 11 × 14 px), como na edição das informações (UI-02).
 */
const cidade = defineModel<string>('cidade', { required: true })
const uf = defineModel<string>('uf', { required: true })
defineProps<{ erroCidade?: string; erroUf?: string; entrada?: boolean }>()
const id = useId()
</script>

<template>
  <div class="campo-cidade-uf" :class="{ entrada }">
    <label :for="`${id}-cidade`">Cidade / UF</label>
    <span class="caixa" :class="{ 'com-erro': erroCidade || erroUf }">
      <input
        :id="`${id}-cidade`"
        v-model="cidade"
        type="text"
        maxlength="120"
        aria-label="Cidade"
        placeholder="Cidade"
        autocomplete="address-level2"
        :aria-invalid="erroCidade ? 'true' : undefined"
      />
      <span class="barra" aria-hidden="true">/</span>
      <select v-model="uf" aria-label="UF" :aria-invalid="erroUf ? 'true' : undefined">
        <option value="">UF</option>
        <option v-for="u in UFS" :key="u" :value="u">{{ u }}</option>
      </select>
      <span class="espaco" />
      <img :src="seta19" alt="" />
    </span>
    <p v-if="erroCidade || erroUf" class="erro">{{ erroCidade || erroUf }}</p>
  </div>
</template>

<style scoped>
.campo-cidade-uf {
  display: flex;
  flex-direction: column;
  gap: 8px;
  line-height: normal;
}

label {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 400;
}

.caixa {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

.entrada {
  gap: 6px;
}

.entrada label {
  font-size: 14px;
  font-weight: 500;
}

.entrada .caixa {
  padding: 0 14px;
}

.entrada input,
.entrada select {
  padding: 11px 0;
}

.caixa:focus-within {
  border-color: var(--cor-destaque);
  box-shadow: 0 0 0 3px var(--cor-destaque-suave);
}

.caixa.com-erro {
  border-color: var(--cor-erro-icone);
}

input,
select {
  margin: 0;
  padding: 13px 0;
  border: none;
  outline: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
}

/* A cidade ocupa o tamanho do texto, para a UF vir logo depois, como em "Rio Brilhante / MS". */
input {
  field-sizing: content;
  min-width: 4ch;
  max-width: 70%;
}

input::placeholder {
  color: var(--cor-texto-3);
}

select {
  appearance: none;
  cursor: pointer;
}

.barra {
  color: var(--cor-texto);
  font-size: 15px;
}

.espaco {
  flex: 1 0 0;
}

.caixa img {
  display: block;
  flex-shrink: 0;
  pointer-events: none;
}

.erro {
  margin: 0;
  color: var(--cor-erro-icone);
  font-size: 12px;
}
</style>
