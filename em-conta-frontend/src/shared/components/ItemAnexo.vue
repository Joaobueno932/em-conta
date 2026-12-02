<script setup lang="ts">
import clipe19 from '@/shared/assets/figma/clipe-19-texto2.svg'

/**
 * Anexo da lista de arquivos ("Attachment Item" de AD-01, lido pelo MCP figma): clipe de 19,2 px,
 * nome de 13 px Medium cortado com reticências, tamanho de 12 px em cinza e "Remover" de 12 px em
 * vermelho; 10 × 12 px de respiro e a linha de baixo. Sem `removivel`, a ação some.
 */
defineProps<{ nome: string; tamanho: string; removivel?: boolean }>()
defineEmits<{ remover: [] }>()
</script>

<template>
  <div class="item-anexo">
    <img :src="clipe19" alt="" />
    <span class="nome" :title="nome">{{ nome }}</span>
    <span class="tamanho">{{ tamanho }}</span>
    <button
      v-if="removivel"
      type="button"
      class="remover"
      :aria-label="`Remover ${nome}`"
      @click="$emit('remover')"
    >
      Remover
    </button>
  </div>
</template>

<style scoped>
.item-anexo {
  display: flex;
  gap: 10px;
  align-items: center;
  align-self: stretch;
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  line-height: normal;
}

img {
  display: block;
  flex-shrink: 0;
}

.nome {
  flex: 1 0 0;
  min-width: 0;
  overflow: hidden;
  color: var(--cor-texto);
  font-size: 13px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tamanho {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}

.remover {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-erro);
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
}

.remover:hover {
  text-decoration: underline;
}
</style>
