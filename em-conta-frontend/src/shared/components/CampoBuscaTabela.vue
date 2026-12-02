<script setup lang="ts">
import { useId } from 'vue'

import busca from '@/shared/assets/figma/busca-19-texto2.svg'
import fechar from '@/shared/assets/figma/fechar-17-texto2.svg'

/**
 * Busca da barra das tabelas de Associados (lida pelo MCP figma): 470 px (600 em Pendências), lupa de 19,2 px, texto de
 * 14 px e raio de 10 px. Preenchida ou com foco, a borda fica verde e aparece "Limpar busca".
 * Envia ao pressionar Enter; limpar envia a busca vazia.
 */
const modelo = defineModel<string>({ required: true })
withDefaults(defineProps<{ rotulo: string; placeholder: string; largura?: number }>(), {
  largura: 470,
})
const emit = defineEmits<{ buscar: [termo: string] }>()
const id = useId()

function limpar() {
  modelo.value = ''
  emit('buscar', '')
}
</script>

<template>
  <form
    class="campo-busca-tabela"
    :class="{ preenchido: modelo }"
    role="search"
    :style="{ flexBasis: `${largura}px` }"
    @submit.prevent="emit('buscar', modelo.trim())"
  >
    <label :for="id" class="visualmente-oculto">{{ rotulo }}</label>
    <img :src="busca" alt="" />
    <input
      :id="id"
      v-model="modelo"
      type="search"
      maxlength="100"
      autocomplete="off"
      :placeholder="placeholder"
    />
    <button v-if="modelo" type="button" class="limpar" aria-label="Limpar busca" @click="limpar">
      <img :src="fechar" alt="" />
    </button>
  </form>
</template>

<style scoped>
.campo-busca-tabela {
  display: flex;
  flex: 0 1 470px;
  align-items: center;
  gap: 12px;
  box-sizing: border-box;
  min-width: 12rem;
  padding: 11px 14px 11px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.campo-busca-tabela.preenchido,
.campo-busca-tabela:focus-within {
  border-color: var(--cor-destaque);
}

.campo-busca-tabela img {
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
  font-size: 14px;
  line-height: normal;
}

input::placeholder {
  color: var(--cor-texto-3);
}

input::-webkit-search-cancel-button {
  display: none;
}

.limpar {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}
</style>
