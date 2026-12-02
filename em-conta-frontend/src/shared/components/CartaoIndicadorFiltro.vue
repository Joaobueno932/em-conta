<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Cartão de indicador que também é filtro (componente "Indicator Card" do protótipo, lido pelo MCP
 * figma): caixa de ícone de 54 px, rótulo de 14 px e valor de 28 px em negrito. O selecionado tem
 * fundo verde-claro e borda de 1,5 px; os demais, borda de 1 px e sombra leve. Com `para`, o cartão é
 * um link para a lista filtrada (o ativo leva `aria-current`); sem ele, só informa. A variante de
 * Pendências tem o ícone num círculo de 56 px (`circular`) e uma linha de detalhe de 12 px.
 */
defineProps<{
  rotulo: string
  valor: number | string
  icone: string
  tom: 'destaque' | 'info' | 'erro'
  selecionado: boolean
  para?: RouteLocationRaw
  detalhe?: string
  circular?: boolean
}>()
</script>

<template>
  <component
    :is="para ? RouterLink : 'div'"
    :to="para"
    class="indicador-filtro"
    :class="{ selecionado }"
    :aria-current="para && selecionado ? 'true' : undefined"
  >
    <span class="caixa-icone" :class="[`caixa-icone--${tom}`, { circular }]">
      <img :src="icone" alt="" />
    </span>
    <span class="textos">
      <span class="rotulo">{{ rotulo }}</span>
      <span class="valor">{{ valor }}</span>
      <span v-if="detalhe" class="detalhe">{{ detalhe }}</span>
    </span>
  </component>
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

.caixa-icone.circular {
  width: 56px;
  height: 56px;
  border-radius: 28px;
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

.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: normal;
}
</style>
