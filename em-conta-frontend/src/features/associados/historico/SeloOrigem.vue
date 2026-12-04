<script setup lang="ts">
import type { OrigemHistorico } from './historico-tipos'
import { ORIGENS_HISTORICO } from './rotulos'

/**
 * Selo de origem do registro (HA-01 e DT, lido pelo MCP figma): raio de 8 px, 4 × 10 px de
 * respiro, ícone de 13,92 px e 12 px Medium. Manual em verde, Automática em cinza, Integração em
 * azul e Importação em âmbar.
 */
defineProps<{ origem: OrigemHistorico }>()
</script>

<template>
  <span class="selo-origem" :class="`selo-origem--${ORIGENS_HISTORICO[origem].tom}`">
    <img :src="ORIGENS_HISTORICO[origem].icone" alt="" />
    {{ ORIGENS_HISTORICO[origem].rotulo }}
  </span>
</template>

<style scoped>
.selo-origem {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-origem img {
  display: block;
  flex-shrink: 0;
}

.selo-origem--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-origem--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.selo-origem--info {
  background: var(--cor-info-fundo);
  color: var(--cor-info);
}

.selo-origem--alerta {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}
</style>
