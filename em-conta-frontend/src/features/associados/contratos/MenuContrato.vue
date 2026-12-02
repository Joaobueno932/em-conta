<script setup lang="ts">
import { computed } from 'vue'

import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import baixar18 from '@/shared/assets/figma/baixar-18-texto.svg'
import copiar18 from '@/shared/assets/figma/copiar-18-texto.svg'
import copiar18Indisponivel from '@/shared/assets/figma/copiar-18-texto3.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import pessoas18 from '@/shared/assets/figma/pessoas-18-texto.svg'
import proibido18 from '@/shared/assets/figma/proibido-18-erro.svg'
import reticencias20 from '@/shared/assets/figma/reticencias-20-texto2.svg'

import type { ContratoResumo } from './contratos.mock'
import { aguardaAssinatura } from './situacao'

export type AcaoContrato = 'documento' | 'copiar' | 'signatarios' | 'baixar' | 'cancelar'

/**
 * Menu "⋯" da linha de contrato (OV-C02 a OV-C04, lidos pelo MCP figma): 270 px, os itens mudam
 * com a situação. Aguardando ou parcial: visualizar, copiar o link, signatários, detalhes e, após o
 * divisor, cancelar. Assinado: visualizar, signatários, baixar o assinado e detalhes. Recusado (e
 * cancelado, que não tem quadro): visualizar, signatários, detalhes e o link indisponível.
 */
const props = defineProps<{ contrato: ContratoResumo }>()
const aberto = defineModel<boolean>('aberto', { required: true })
const emit = defineEmits<{ acao: [acao: AcaoContrato] }>()

const aguardando = computed(() => aguardaAssinatura(props.contrato.situacao))
const assinado = computed(() => props.contrato.situacao === 'ASSINADO')

function escolher(acao: AcaoContrato) {
  aberto.value = false
  emit('acao', acao)
}
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    :rotulo="`Ações de ${contrato.documento} — ${contrato.associado}`"
    tipo="menu"
    :largura="270"
    :espaco="0"
    fixo
  >
    <template #gatilho>
      <button
        type="button"
        class="menu-linha"
        aria-haspopup="menu"
        :aria-expanded="aberto"
        :aria-label="`Ações de ${contrato.documento} — ${contrato.associado}`"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias20" alt="" />
      </button>
    </template>
    <ItemMenu :icone="olho18" @click="escolher('documento')">Visualizar documento</ItemMenu>
    <ItemMenu v-if="aguardando" :icone="copiar18" @click="escolher('copiar')">
      Copiar link de assinatura
    </ItemMenu>
    <ItemMenu :icone="pessoas18" @click="escolher('signatarios')">Consultar signatários</ItemMenu>
    <ItemMenu v-if="assinado" :icone="baixar18" @click="escolher('baixar')">
      Baixar documento assinado
    </ItemMenu>
    <ItemMenu :icone="informacao18" :para="{ name: 'contrato', params: { id: contrato.id } }">
      Ver detalhes
    </ItemMenu>
    <template v-if="aguardando">
      <span class="divisor" role="separator" />
      <ItemMenu :icone="proibido18" tom="perigo" @click="escolher('cancelar')">
        Cancelar solicitação
      </ItemMenu>
    </template>
    <ItemMenu v-else-if="!assinado" :icone="copiar18Indisponivel" desabilitado>
      Copiar link (indisponível)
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

.divisor {
  display: block;
  height: 1px;
  background: var(--cor-borda);
}
</style>
