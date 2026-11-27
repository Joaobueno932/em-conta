<script setup lang="ts">
import { computed, useId } from 'vue'

import setaAbaixo from '@/shared/assets/figma/seta-abaixo-14-texto2.svg'
import setaDireita from '@/shared/assets/figma/seta-direita-17-texto2.svg'
import setaEsquerda from '@/shared/assets/figma/seta-esquerda-17-texto2.svg'

/**
 * Rodapé das tabelas de Associados (componente "Pagination" do protótipo, lido pelo MCP figma):
 * intervalo exibido à esquerda, "Linhas por página" e os números com a página atual em verde.
 * Até cinco páginas, todas aparecem; acima disso, a primeira, as vizinhas da atual, reticências e a
 * última ("1 2 3 … 16"). A página começa em 0.
 */
const props = defineProps<{
  pagina: number
  totalPaginas: number
  totalItens: number
  itensNaPagina: number
  tamanho: number
  tamanhos: readonly number[]
  rotulo: string
  /** Texto depois do intervalo (" · 3 UCs" no filtro de UCs de Pendências). */
  complemento?: string
}>()
const emit = defineEmits<{ ir: [pagina: number]; tamanho: [tamanho: number] }>()
const idTamanho = useId()

const intervalo = computed(() => {
  const inicio = props.pagina * props.tamanho + 1
  const fim = inicio + props.itensNaPagina - 1
  return `Mostrando ${inicio}–${fim} de ${props.totalItens} ${props.rotulo}${props.complemento ?? ''}`
})
const ultima = computed(() => Math.max(props.totalPaginas, 1) - 1)

type Item = { pagina: number } | { reticencias: string }
const itens = computed<Item[]>(() => {
  const n = ultima.value + 1
  if (n <= 5) return Array.from({ length: n }, (_, i) => ({ pagina: i }))
  const p = props.pagina
  const meio = p < 3 ? [0, 1, 2] : p > ultima.value - 3 ? [n - 3, n - 2, n - 1] : [p - 1, p, p + 1]
  const lista: Item[] = []
  if (meio[0] !== 0) lista.push({ pagina: 0 }, { reticencias: 'antes' })
  meio.forEach((pagina) => lista.push({ pagina }))
  if (meio[2] !== ultima.value) lista.push({ reticencias: 'depois' }, { pagina: ultima.value })
  return lista
})
</script>

<template>
  <nav class="paginacao-tabela" aria-label="Paginação">
    <span class="intervalo">{{ intervalo }}</span>
    <label :for="idTamanho" class="rotulo-tamanho">Linhas por página</label>
    <span class="seletor">
      <select
        :id="idTamanho"
        :value="tamanho"
        @change="emit('tamanho', Number(($event.target as HTMLSelectElement).value))"
      >
        <option v-for="t in tamanhos" :key="t" :value="t">{{ t }}</option>
      </select>
      <img :src="setaAbaixo" alt="" />
    </span>
    <span class="espaco" aria-hidden="true" />
    <button
      type="button"
      class="seta"
      aria-label="Página anterior"
      :disabled="pagina <= 0"
      @click="emit('ir', pagina - 1)"
    >
      <img :src="setaEsquerda" alt="" />
    </button>
    <template v-for="item in itens" :key="'pagina' in item ? item.pagina : item.reticencias">
      <button
        v-if="'pagina' in item"
        type="button"
        class="numero"
        :class="{ atual: item.pagina === pagina }"
        :aria-current="item.pagina === pagina ? 'page' : undefined"
        :aria-label="`Página ${item.pagina + 1}`"
        @click="emit('ir', item.pagina)"
      >
        {{ item.pagina + 1 }}
      </button>
      <span v-else class="numero reticencias" aria-hidden="true">…</span>
    </template>
    <button
      type="button"
      class="seta"
      aria-label="Próxima página"
      :disabled="pagina >= ultima"
      @click="emit('ir', pagina + 1)"
    >
      <img :src="setaDireita" alt="" />
    </button>
  </nav>
</template>

<style scoped>
.paginacao-tabela {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 14px;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
}

.intervalo {
  flex: 1 0 0;
  min-width: 0;
}

.rotulo-tamanho {
  font-size: 13px;
  font-weight: 400;
  white-space: nowrap;
}

.seletor {
  position: relative;
  display: inline-flex;
  align-items: center;
}

.seletor select {
  appearance: none;
  padding: 6px 30.4px 6px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
}

.seletor img {
  position: absolute;
  right: 8px;
  pointer-events: none;
}

.espaco {
  width: 12px;
}

.seta,
.numero {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  padding: 0;
  font: inherit;
  line-height: normal;
}

.seta {
  width: 32px;
  height: 32px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  background: var(--cor-superficie);
  cursor: pointer;
}

.seta:disabled {
  cursor: default;
}

.seta img {
  display: block;
}

.numero {
  width: 31.92px;
  height: 31.92px;
  border: none;
  border-radius: 6.72px;
  background: none;
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
  cursor: pointer;
}

.numero.atual {
  background: var(--cor-destaque);
  color: #fff;
}

.numero:not(.atual, .reticencias):hover {
  background: var(--cor-superficie-2);
}

.reticencias {
  cursor: default;
}
</style>
