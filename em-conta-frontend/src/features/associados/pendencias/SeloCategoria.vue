<script setup lang="ts">
import { CATEGORIAS } from './categoria'
import type { CategoriaPendencia } from './pendencias.mock'

/**
 * Selo de categoria da pendência (lido pelo MCP figma em PC-01): raio de 8 px, ícone de 14,4 px e
 * texto de 12 px Medium. Documentação e UC em cinza, Cadastro e Contato em verde, Duplicidade em
 * vermelho.
 */
defineProps<{ categoria: CategoriaPendencia }>()
</script>

<template>
  <span class="selo-categoria" :class="`selo-categoria--${CATEGORIAS[categoria].tom}`">
    <img :src="CATEGORIAS[categoria].icone" alt="" width="14.4" height="14.4" />
    {{ CATEGORIAS[categoria].rotulo }}
  </span>
</template>

<style scoped>
.selo-categoria {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-categoria img {
  display: block;
  flex-shrink: 0;
}

.selo-categoria--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-categoria--erro {
  background: var(--cor-erro-fundo);
  color: var(--cor-erro-icone);
}
</style>
