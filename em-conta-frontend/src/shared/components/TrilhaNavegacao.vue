<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Trilha (breadcrumb) das páginas de detalhe de Associados, lida pelo MCP figma: 13 px, links em
 * verde, barras em cinza-claro e o item atual em Medium. Usinas separa com "›" (UV-01).
 */
withDefaults(
  defineProps<{ itens: { rotulo: string; para?: RouteLocationRaw }[]; separador?: string }>(),
  { separador: '/' },
)
</script>

<template>
  <nav class="trilha-navegacao" aria-label="Trilha">
    <ol>
      <li v-for="(item, i) in itens" :key="i">
        <span v-if="i > 0" class="barra" aria-hidden="true">{{ separador }}</span>
        <RouterLink v-if="item.para" :to="item.para">{{ item.rotulo }}</RouterLink>
        <span v-else aria-current="page" class="atual">{{ item.rotulo }}</span>
      </li>
    </ol>
  </nav>
</template>

<style scoped>
ol {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 13px;
  line-height: normal;
}

li {
  display: flex;
  gap: 8px;
}

a {
  color: var(--cor-destaque);
  text-decoration: none;
}

a:hover {
  text-decoration: underline;
}

.barra {
  color: var(--cor-texto-3);
}

.atual {
  font-weight: 500;
}
</style>
