<script setup lang="ts">
import pessoa18 from '@/shared/assets/figma/cadastro-18-texto.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import renegociar18 from '@/shared/assets/figma/renegociar-18-texto.svg'
import reticencias19 from '@/shared/assets/figma/reticencias-19-texto2.svg'
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

import type { Cobranca } from './cobrancas-api'

/**
 * Menu "⋯" da linha de cobrança (OV-F04, lido pelo MCP figma): 250 px com ver detalhes, baixar a
 * fatura (só com documento final), renegociar débitos (cobrança vencida ou parcialmente paga) e ver
 * o associado.
 */
const props = defineProps<{ cobranca: Cobranca }>()
const aberto = defineModel<boolean>('aberto', { required: true })
const emit = defineEmits<{ baixar: [] }>()

function baixar() {
  aberto.value = false
  emit('baixar')
}
/** Boleto registrado: tudo menos em processamento, falha e cancelada. */
const comDocumento = () => !['PROCESSANDO', 'FALHA', 'CANCELADA'].includes(props.cobranca.situacao)
const renegociavel = () => ['VENCIDA', 'PARCIAL'].includes(props.cobranca.situacao)
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    :rotulo="`Ações da cobrança ${cobranca.codigo}`"
    tipo="menu"
    :largura="250"
    :espaco="0"
    fixo
  >
    <template #gatilho>
      <button
        type="button"
        class="menu-linha"
        aria-haspopup="menu"
        :aria-expanded="aberto"
        :aria-label="`Ações da cobrança ${cobranca.codigo}`"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias19" alt="" />
      </button>
    </template>
    <ItemMenu :icone="olho18" :para="{ name: 'cobranca', params: { id: cobranca.id } }">
      Ver detalhes
    </ItemMenu>
    <ItemMenu :icone="baixar18" :desabilitado="!comDocumento()" @click="baixar">
      Baixar fatura (PDF)
    </ItemMenu>
    <ItemMenu
      :icone="renegociar18"
      :desabilitado="!renegociavel()"
      :para="{ name: 'renegociacao', query: { associado: String(cobranca.associadoId) } }"
    >
      Renegociar débitos
    </ItemMenu>
    <ItemMenu
      :icone="pessoa18"
      :para="{ name: 'associados', query: { busca: cobranca.associado } }"
    >
      Ver associado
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
