<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Abas sublinhadas dentro dos cartões de listagem ("Tab" do protótipo, lido pelo MCP figma): 15 px,
 * a ativa em verde SemiBold com o traço de 3 px embaixo, sobre a linha cinza do grupo. Cada aba é
 * um link; a ativa leva `aria-current`.
 */
defineProps<{
  rotulo: string
  abas: { rotulo: string; para: RouteLocationRaw; ativa: boolean }[]
}>()
</script>

<template>
  <nav class="abas-linha" :aria-label="rotulo">
    <RouterLink
      v-for="aba in abas"
      :key="aba.rotulo"
      :to="aba.para"
      class="aba"
      :class="{ ativa: aba.ativa }"
      :aria-current="aba.ativa ? 'page' : undefined"
    >
      {{ aba.rotulo }}
    </RouterLink>
  </nav>
</template>

<style scoped>
.abas-linha {
  display: flex;
  align-items: flex-start;
  gap: 4px;
  border-bottom: 1px solid var(--cor-borda);
}

.aba {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 6px 12px 0;
  color: var(--cor-texto);
  font-size: 15px;
  line-height: normal;
  text-decoration: none;
  white-space: nowrap;
}

/* O traço de 3 px ocupa o lugar mesmo na aba inativa, para as duas terem a mesma altura. */
.aba::after {
  content: '';
  align-self: stretch;
  height: 3px;
}

.aba.ativa {
  color: var(--cor-destaque);
  font-weight: 600;
}

.aba.ativa::after {
  background: var(--cor-destaque);
}
</style>
