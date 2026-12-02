<script setup lang="ts">
import mais17 from '@/shared/assets/figma/mais-circulo-17-texto.svg'

/**
 * Botão de largura total das caixas laterais ("LinkButton" de AD-01, lido pelo MCP figma):
 * superfície com borda, raio de 8 px, 10 px de respiro vertical, o "+" de 16,8 px e o rótulo de
 * 14 px Medium ("Vincular geradora", "Criar chamado").
 */
defineProps<{ rotulo: string; desabilitado?: boolean }>()
defineEmits<{ click: [] }>()
</script>

<template>
  <button type="button" class="botao-adicionar" :disabled="desabilitado" @click="$emit('click')">
    <img :src="mais17" alt="" />
    {{ rotulo }}
  </button>
</template>

<style scoped>
.botao-adicionar {
  display: flex;
  gap: 8px;
  align-items: center;
  align-self: stretch;
  justify-content: center;
  padding: 10px 0;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
  cursor: pointer;
}

.botao-adicionar:hover:not(:disabled) {
  border-color: var(--cor-destaque-borda);
}

.botao-adicionar:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.botao-adicionar img {
  display: block;
}
</style>
