<script setup lang="ts">
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import link18 from '@/shared/assets/figma/link-18-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import reticencias19 from '@/shared/assets/figma/reticencias-19-texto2.svg'
import revisar18 from '@/shared/assets/figma/revisar-18-texto.svg'

import type { UsinaResumo } from './usinas-api'

/**
 * Menu "⋯" da linha de usina (OV-U05, lido pelo MCP figma): 254 px com ver detalhes, editar as
 * informações (aba Informações em edição) e vincular UC (aba de UCs com a janela de vínculo). Cada
 * ação só aparece com a permissão correspondente.
 */
defineProps<{ usina: UsinaResumo; podeEditar: boolean; podeVincular: boolean }>()
const aberto = defineModel<boolean>('aberto', { required: true })
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    :rotulo="`Ações de ${usina.nome}`"
    tipo="menu"
    :largura="254"
    :espaco="0"
    fixo
  >
    <template #gatilho>
      <button
        type="button"
        class="menu-linha"
        aria-haspopup="menu"
        :aria-expanded="aberto"
        :aria-label="`Ações de ${usina.nome}`"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias19" alt="" />
      </button>
    </template>
    <ItemMenu :icone="olho18" :para="{ name: 'usina', params: { id: usina.id } }">
      Ver detalhes
    </ItemMenu>
    <ItemMenu
      v-if="podeEditar"
      :icone="revisar18"
      :para="{
        name: 'usina',
        params: { id: usina.id },
        query: { aba: 'informacoes', editar: '1' },
      }"
    >
      Editar informações
    </ItemMenu>
    <ItemMenu
      v-if="podeVincular"
      :icone="link18"
      :para="{ name: 'usina', params: { id: usina.id }, query: { aba: 'ucs', vincular: '1' } }"
    >
      Vincular unidade consumidora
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
