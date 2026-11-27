<script setup lang="ts">
import fechar13 from '@/shared/assets/figma/fechar-13-destaque-forte.svg'

/**
 * "Filtros aplicados" das listagens (lido pelo MCP figma em PC-03, PC-10 e PC-11): rótulo cinza de
 * 13 px, um chip verde por filtro com o botão de remover e o link "Limpar filtros".
 */
defineProps<{ filtros: { chave: string; rotulo: string }[] }>()
const emit = defineEmits<{ remover: [chave: string]; limpar: [] }>()
</script>

<template>
  <div class="filtros-aplicados-linha">
    <span class="rotulo">Filtros aplicados:</span>
    <span v-for="f in filtros" :key="f.chave" class="chip">
      {{ f.rotulo }}
      <button
        type="button"
        :aria-label="`Remover filtro ${f.rotulo}`"
        @click="emit('remover', f.chave)"
      >
        <img :src="fechar13" alt="" />
      </button>
    </span>
    <button type="button" class="limpar" @click="emit('limpar')">Limpar filtros</button>
  </div>
</template>

<style scoped>
.filtros-aplicados-linha {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  line-height: normal;
}

.rotulo {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 8px 4px 10px;
  border: 1px solid var(--cor-destaque-borda);
  border-radius: 14px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.chip button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.chip img {
  display: block;
}

.limpar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  cursor: pointer;
}
</style>
