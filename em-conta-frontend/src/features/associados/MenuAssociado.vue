<script setup lang="ts">
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import contratoNovo18 from '@/shared/assets/figma/contrato-novo-18-texto.svg'
import contratos18 from '@/shared/assets/figma/contratos-18-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import reticencias20 from '@/shared/assets/figma/reticencias-20-texto2.svg'
import revisar18 from '@/shared/assets/figma/revisar-18-texto.svg'

import type { AssociadoResumo } from './associados-api'

/**
 * Menu "⋯" da linha de associado (OV-A03, lido pelo MCP figma): 260 px com ver detalhes, editar o
 * cadastro (com a permissão de edição), novo contrato e os contratos do associado. Contratos ainda
 * são demonstrativos (contratos.mock.ts): o assistente abre com os associados dele e a lista de
 * contratos vem buscada pelo nome.
 */
defineProps<{ associado: AssociadoResumo; podeEditar: boolean }>()
const aberto = defineModel<boolean>('aberto', { required: true })
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    :rotulo="`Ações de ${associado.nome}`"
    tipo="menu"
    :largura="260"
    :espaco="0"
    fixo
  >
    <template #gatilho>
      <button
        type="button"
        class="menu-linha"
        aria-haspopup="menu"
        :aria-expanded="aberto"
        :aria-label="`Ações de ${associado.nome}`"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias20" alt="" />
      </button>
    </template>
    <ItemMenu :icone="olho18" :para="{ name: 'associado', params: { id: associado.id } }">
      Ver detalhes
    </ItemMenu>
    <ItemMenu
      v-if="podeEditar"
      :icone="revisar18"
      :para="{ name: 'associado-editar', params: { id: associado.id } }"
    >
      Editar cadastro
    </ItemMenu>
    <ItemMenu :icone="contratoNovo18" :para="{ name: 'contrato-novo' }">Novo contrato</ItemMenu>
    <ItemMenu :icone="contratos18" :para="{ name: 'contratos', query: { busca: associado.nome } }">
      Ver contratos
    </ItemMenu>
  </PainelFlutuante>
</template>

<style scoped>
.menu-linha {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.menu-linha img {
  display: block;
}
</style>
