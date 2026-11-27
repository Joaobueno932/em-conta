<script setup lang="ts">
/**
 * Pares rótulo–valor das pranchas ("Resumo", condições e confirmação de Novo contrato, lidos pelo
 * MCP figma): linhas de 9 px de respiro separadas por borda, rótulo de 13 px cinza com largura fixa
 * e valor de 14 px Medium, que quebra linha quando não cabe. A última linha fica sem borda.
 */
withDefaults(defineProps<{ itens: { rotulo: string; valor: string }[]; largura?: number }>(), {
  largura: 220,
})
</script>

<template>
  <dl class="lista-dados">
    <div v-for="item in itens" :key="item.rotulo">
      <dt :style="{ flexBasis: `${largura}px` }">{{ item.rotulo }}</dt>
      <dd>{{ item.valor }}</dd>
    </div>
  </dl>
</template>

<style scoped>
/* As linhas são filhas diretas do cartão na prancha: a lista herda o intervalo dele (0 no Resumo,
   6 px nas condições, 14 px na confirmação). */
.lista-dados {
  display: flex;
  flex-direction: column;
  gap: inherit;
  margin: 0;
  line-height: normal;
}

.lista-dados > div {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
}

.lista-dados > div:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

dt {
  flex-shrink: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}
</style>
