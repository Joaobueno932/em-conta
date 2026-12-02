<script setup lang="ts">
import desligado44 from '@/shared/assets/figma/interruptor-44-desligado.svg'
import ligado44 from '@/shared/assets/figma/interruptor-44-ligado.svg'

/**
 * Linha com interruptor ("ToggleRow" do protótipo, lido pelo MCP figma em OV-D09 e NA-01): rótulo
 * de 14 px Regular à esquerda e a chave de 44 × 26 px à direita, 8 px de respiro vertical. A linha
 * inteira é o botão `role="switch"`.
 */
const ligado = defineModel<boolean>({ required: true })
defineProps<{ rotulo: string; desabilitado?: boolean }>()
</script>

<template>
  <button
    type="button"
    role="switch"
    class="linha-interruptor"
    :aria-checked="ligado"
    :disabled="desabilitado"
    @click="ligado = !ligado"
  >
    <span class="rotulo">{{ rotulo }}</span>
    <img :src="ligado ? ligado44 : desligado44" alt="" width="44" height="26" />
  </button>
</template>

<style scoped>
.linha-interruptor {
  display: flex;
  gap: 12px;
  align-items: center;
  align-self: stretch;
  width: 100%;
  padding: 8px 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  line-height: normal;
  text-align: left;
  cursor: pointer;
}

.linha-interruptor:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.rotulo {
  flex: 1 0 0;
  min-width: 0;
}

img {
  display: block;
  flex-shrink: 0;
}
</style>
