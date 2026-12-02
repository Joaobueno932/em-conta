<script setup lang="ts">
import { useId } from 'vue'

/**
 * Campo de escolha com o visual do componente "Input" do protótipo (lido pelo MCP figma): rótulo de
 * 14 px Medium com o asterisco vermelho, caixa de 15 px com raio de 8 px e ajuda de 12 px abaixo.
 */
const modelo = defineModel<string>({ required: true })
defineProps<{
  rotulo: string
  opcoes: { valor: string; rotulo: string }[]
  obrigatorio?: boolean
  ajuda?: string
}>()
const id = useId()
</script>

<template>
  <div class="campo-selecao">
    <label :for="id" class="rotulo">
      {{ rotulo }}
      <span v-if="obrigatorio" class="obrigatorio" aria-hidden="true">*</span>
    </label>
    <select :id="id" v-model="modelo" :required="obrigatorio" :aria-describedby="`${id}-ajuda`">
      <option v-for="o in opcoes" :key="o.valor" :value="o.valor">{{ o.rotulo }}</option>
    </select>
    <p v-if="ajuda" :id="`${id}-ajuda`" class="ajuda-campo">{{ ajuda }}</p>
  </div>
</template>

<style scoped>
.campo-selecao {
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  display: flex;
  gap: 4px;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.obrigatorio {
  color: var(--cor-erro-icone);
}

select {
  appearance: none;
  box-sizing: border-box;
  width: 100%;
  /* 11 + 18,15 (linha de 15 px) + 11 + bordas: o <select> não segue a altura da linha. */
  height: 42.15px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
}

.ajuda-campo {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
