<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Item dos menus de ações das linhas (OV-P03 e OV-C02 a OV-C04, lidos pelo MCP figma): 9 px × 12/16
 * px de respiro, raio de 6 px, ícone de 18 px e 14 px Regular. Em cinza no hover e no foco (o
 * primeiro item recebe o foco ao abrir, como no quadro). `perigo` é o vermelho de "Cancelar
 * solicitação"; `desabilitado`, o cinza-claro de "Copiar link (indisponível)". Com `para`, vira link.
 */
defineProps<{
  icone: string
  para?: RouteLocationRaw
  tom?: 'padrao' | 'perigo'
  desabilitado?: boolean
}>()
</script>

<template>
  <RouterLink
    v-if="para && !desabilitado"
    :to="para"
    role="menuitem"
    class="item-menu"
    :class="`item-menu--${tom ?? 'padrao'}`"
  >
    <img :src="icone" alt="" />
    <slot />
  </RouterLink>
  <button
    v-else
    type="button"
    role="menuitem"
    class="item-menu"
    :class="`item-menu--${tom ?? 'padrao'}`"
    :disabled="desabilitado"
    :aria-disabled="desabilitado"
  >
    <img :src="icone" alt="" />
    <slot />
  </button>
</template>

<style scoped>
.item-menu {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 16px 9px 12px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 400;
  line-height: normal;
  text-align: left;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
}

.item-menu:not(:disabled):hover,
.item-menu:not(:disabled):focus {
  outline: none;
  background: var(--cor-superficie-2);
}

.item-menu--perigo {
  color: var(--cor-erro-icone);
}

.item-menu:disabled {
  color: var(--cor-texto-3);
  cursor: default;
}

.item-menu img {
  display: block;
  flex-shrink: 0;
}
</style>
