<script setup lang="ts">
import filtro20 from '@/shared/assets/figma/filtro-20-texto.svg'
import filtro20Ativo from '@/shared/assets/figma/filtro-20-destaque-forte.svg'

/**
 * Botão de filtros das barras de tabela ("FilterButton" do protótipo, lido pelo MCP figma): ícone de
 * 20,4 px; com filtros ativos, o ícone fica verde e ganha o contador (11 px Bold sobre verde).
 */
defineProps<{ contagem?: number; aberto?: boolean }>()
</script>

<template>
  <button
    type="button"
    class="botao-filtro-tabela"
    :aria-expanded="aberto"
    aria-haspopup="dialog"
    :aria-label="contagem ? `Filtros (${contagem} aplicados)` : 'Filtros'"
    :title="contagem ? undefined : 'Filtros'"
  >
    <img :src="contagem ? filtro20Ativo : filtro20" alt="" />
    <span v-if="contagem" class="contador" aria-hidden="true">{{ contagem }}</span>
  </button>
</template>

<style scoped>
.botao-filtro-tabela {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  line-height: normal;
  cursor: pointer;
}

.botao-filtro-tabela img {
  display: block;
}

.contador {
  padding: 1px 7px;
  border-radius: 10px;
  background: var(--cor-destaque);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}
</style>
