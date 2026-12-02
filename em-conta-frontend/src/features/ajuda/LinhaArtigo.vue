<script setup lang="ts">
import { RouterLink } from 'vue-router'

import docs18 from '@/shared/assets/figma/docs-18-texto2.svg'
import seta16 from '@/shared/assets/figma/seta-direita-16-texto3.svg'

import { nomeCategoria, type Artigo } from './ajuda.mock'

/** "Help Article Row" (240:51392): ícone de 18 px, título de 14 px SemiBold, meta de 12 px e a seta. */
defineProps<{ artigo: Artigo }>()
</script>

<template>
  <RouterLink :to="{ name: 'ajuda-artigo', params: { id: artigo.id } }" class="linha-artigo">
    <img :src="docs18" alt="" width="18" height="18" />
    <span class="textos">
      <strong>{{ artigo.titulo }}</strong>
      <span>{{ nomeCategoria(artigo.categoria) }} · {{ artigo.minutos }} min</span>
    </span>
    <img :src="seta16" alt="" width="16" height="16" />
  </RouterLink>
</template>

<style scoped>
.linha-artigo {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 12px 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  text-decoration: none;
}

.linha-artigo:hover {
  border-color: var(--cor-destaque-borda);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

strong {
  font-size: 14px;
  font-weight: 600;
}

.textos span {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
