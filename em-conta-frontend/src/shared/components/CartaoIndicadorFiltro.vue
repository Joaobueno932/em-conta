<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Cartão de indicador que também é filtro (componente "Indicator Card" do protótipo, lido pelo MCP
 * figma): caixa de ícone de 54 px, rótulo de 14 px e valor de 28 px em negrito. O selecionado tem
 * fundo verde-claro e borda de 1,5 px; os demais, borda de 1 px e sombra leve. Cada cartão é um link
 * para a lista filtrada; o ativo leva `aria-current`.
 */
defineProps<{
  rotulo: string
  valor: number | string
  icone: string
  tom: 'destaque' | 'info' | 'erro'
  selecionado: boolean
  para: RouteLocationRaw
}>()
</script>

<template>
  <RouterLink
    :to="para"
    class="indicador-filtro"
    :class="{ selecionado }"
    :aria-current="selecionado ? 'true' : undefined"
  >
    <span class="caixa-icone" :class="`caixa-icone--${tom}`">
      <img :src="icone" alt="" />
    </span>
    <span class="textos">
      <span class="rotulo">{{ rotulo }}</span>
      <span class="valor">{{ valor }}</span>
    </span>
  </RouterLink>
</template>

<style scoped>
.indicador-filtro {
  display: flex;
  flex: 1 0 0;
  align-items: center;
  gap: 16px;
  min-width: 0;
  padding: 18px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  filter: drop-shadow(var(--sombra-indicador));
  color: var(--cor-texto);
  text-decoration: none;
  line-height: normal;
}

.indicador-filtro.selecionado {
  border: 1.5px solid var(--cor-destaque);
  background: var(--cor-indicador-ativo);
  filter: none;
}

.caixa-icone {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
}

.caixa-icone--info {
  background: var(--cor-info-fundo);
}

.caixa-icone--erro {
  background: var(--cor-erro-fundo);
}

.caixa-icone img {
  display: block;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.rotulo {
  font-size: 14px;
}

.valor {
  font-size: 28px;
  font-weight: 700;
}
</style>
