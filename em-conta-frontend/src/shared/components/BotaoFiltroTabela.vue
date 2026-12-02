<script setup lang="ts">
import { useId } from 'vue'

import filtro20 from '@/shared/assets/figma/filtro-20-texto.svg'
import filtro20Ativo from '@/shared/assets/figma/filtro-20-destaque-forte.svg'
import setaDica from '@/shared/assets/figma/seta-tooltip-10-escuro.svg'

/**
 * Botão de filtros das barras de tabela ("FilterButton" do protótipo, lido pelo MCP figma): ícone de
 * 20,4 px; com filtros ativos, o ícone fica verde e ganha o contador (11 px Bold sobre verde).
 * `dica` é o tooltip escuro acima do botão (OV-P02, OV-H03): raio de 6 px, 6 × 10 px de respiro,
 * 12 px Medium branco e a seta apontando para o botão; aparece no hover e no foco pelo teclado.
 */
defineProps<{ contagem?: number; aberto?: boolean; dica?: string }>()
const idDica = useId()
</script>

<template>
  <span class="botao-filtro-ancora">
    <button
      type="button"
      class="botao-filtro-tabela"
      :aria-expanded="aberto"
      aria-haspopup="dialog"
      :aria-label="contagem ? `Filtros (${contagem} aplicados)` : 'Filtros'"
      :aria-describedby="dica ? idDica : undefined"
      :title="contagem || dica ? undefined : 'Filtros'"
    >
      <img :src="contagem ? filtro20Ativo : filtro20" alt="" />
      <span v-if="contagem" class="contador" aria-hidden="true">{{ contagem }}</span>
    </button>
    <span v-if="dica" v-show="!aberto" :id="idDica" class="dica">
      {{ dica }}
      <span class="seta" aria-hidden="true"><img :src="setaDica" alt="" /></span>
    </span>
  </span>
</template>

<style scoped>
.botao-filtro-ancora {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
}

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

.dica {
  position: absolute;
  z-index: 20;
  bottom: calc(100% + 13px);
  left: 50%;
  display: none;
  padding: 6px 10px;
  border-radius: 6px;
  background: var(--cor-dica-fundo);
  color: #fff;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
  transform: translateX(-50%);
  pointer-events: none;
}

.botao-filtro-tabela:hover + .dica,
.botao-filtro-tabela:focus-visible + .dica {
  display: block;
}

/* A seta exportada aponta para cima; na prancha ela fica abaixo do corpo, virada para o botão. */
.seta {
  position: absolute;
  top: 100%;
  left: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 12px;
  height: 7px;
  transform: translateX(-50%) rotate(180deg);
}

.seta img {
  display: block;
}
</style>
