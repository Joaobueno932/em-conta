<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Item das caixas laterais (conversa, geradora, negócio, UC e automação de AD-01, lidos pelo MCP
 * figma): fundo cinza com borda, raio de 8 px, 9 × 10 px de respiro e 10 px entre as partes; ícone
 * opcional de 18 px, título de 13 px Medium e detalhe de 12 px em cinza. O slot `fim` recebe o
 * selo, o ícone de estado ou a ação de desvincular. Com `para`, o item inteiro vira link.
 */
defineProps<{ titulo: string; detalhe?: string; icone?: string; para?: RouteLocationRaw }>()
</script>

<template>
  <component :is="para ? RouterLink : 'div'" :to="para" class="item-caixa-lateral">
    <img v-if="icone" :src="icone" alt="" class="icone" />
    <span class="textos">
      <span class="titulo">{{ titulo }}</span>
      <span v-if="detalhe" class="detalhe">{{ detalhe }}</span>
    </span>
    <slot name="fim" />
  </component>
</template>

<style scoped>
.item-caixa-lateral {
  display: flex;
  gap: 10px;
  align-items: center;
  align-self: stretch;
  padding: 9px 10px;
  overflow: hidden;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-fundo);
  color: inherit;
  text-decoration: none;
}

a.item-caixa-lateral:hover {
  border-color: var(--cor-destaque-borda);
}

.icone {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
  line-height: normal;
  white-space: nowrap;
}

.titulo,
.detalhe {
  overflow: hidden;
  text-overflow: ellipsis;
}

.titulo {
  color: var(--cor-texto);
  font-size: 13px;
  font-weight: 500;
}

.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
