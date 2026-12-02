<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Subabas em pílula ("SegmentTab" do protótipo, lido pelo MCP figma nas pranchas de Faturas): 7 ×
 * 14/12 px de respiro, raio de 18 px e 8 px entre as abas. A ativa fica verde-clara com o texto em
 * 14 px Medium; as demais, brancas com borda. A contagem é uma etiqueta de 12 px Medium.
 */
defineProps<{
  rotulo: string
  abas: { rotulo: string; contagem?: number | string; para: RouteLocationRaw; ativa: boolean }[]
}>()
</script>

<template>
  <nav class="abas-segmento" :aria-label="rotulo">
    <RouterLink
      v-for="a in abas"
      :key="a.rotulo"
      :to="a.para"
      class="aba"
      :class="{ ativa: a.ativa }"
      :aria-current="a.ativa ? 'page' : undefined"
    >
      {{ a.rotulo }}
      <span v-if="a.contagem !== undefined" class="contagem">{{ a.contagem }}</span>
    </RouterLink>
  </nav>
</template>

<style scoped>
.abas-segmento {
  display: flex;
  gap: 8px;
}

.aba {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 11px 6px 13px;
  border: 1px solid var(--cor-borda);
  border-radius: 18px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
  text-decoration: none;
  white-space: nowrap;
}

.aba.ativa {
  padding: 7px 12px 7px 14px;
  border: none;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.contagem {
  padding: 2px 7px;
  border-radius: 10px;
  background: var(--cor-superficie-2);
  font-size: 12px;
  font-weight: 500;
}

.ativa .contagem {
  background: var(--cor-destaque-borda);
}
</style>
