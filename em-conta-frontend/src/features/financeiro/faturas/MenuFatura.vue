<script setup lang="ts">
import atualizar18 from '@/shared/assets/figma/atualizar-18-texto.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-texto.svg'
import fatura18 from '@/shared/assets/figma/fatura-18-texto.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import reticencias19 from '@/shared/assets/figma/reticencias-19-texto2.svg'
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

import type { Fatura } from './faturas-api'

/**
 * Menu "⋯" da linha de fatura (OF-03, lido pelo MCP figma): 254 px com ver detalhes, gerar a
 * cobrança (fatura vigente conferida; abre "Gerar cobrança" com a UC e a competência), reprocessar (abre a conferência da
 * importação) e baixar o original (só com arquivo).
 */
const props = defineProps<{ fatura: Fatura }>()
const aberto = defineModel<boolean>('aberto', { required: true })
const emit = defineEmits<{ acao: [acao: 'gerar' | 'reprocessar' | 'baixar'] }>()

function escolher(acao: 'gerar' | 'reprocessar' | 'baixar') {
  aberto.value = false
  emit('acao', acao)
}
const detalhes = () =>
  props.fatura.tipo === 'IMPORTACAO'
    ? {
        name: 'fatura-importacao',
        params: {
          associadoId: props.fatura.associadoId!,
          ucId: props.fatura.ucId!,
          importacaoId: props.fatura.id,
        },
      }
    : props.fatura.tipo === 'ARQUIVO_LOTE'
      ? { name: 'fatura-lote', params: { id: props.fatura.loteId! } }
      : { name: 'fatura', params: { id: props.fatura.id } }
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    :rotulo="`Ações da fatura ${fatura.codigo}`"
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
        :aria-label="`Ações da fatura ${fatura.codigo}`"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias19" alt="" />
      </button>
    </template>
    <ItemMenu :icone="olho18" :para="detalhes()">Ver detalhes</ItemMenu>
    <ItemMenu
      :icone="fatura18"
      :desabilitado="fatura.tipo !== 'FATURA' || fatura.semCobranca !== 'APTA'"
      :para="
        fatura.tipo === 'FATURA' && fatura.semCobranca === 'APTA'
          ? {
              name: 'cobranca-nova',
              query: { uc: String(fatura.ucId), competencia: fatura.competencia },
            }
          : undefined
      "
    >
      Gerar cobrança Em Conta
    </ItemMenu>
    <ItemMenu
      :icone="atualizar18"
      :desabilitado="fatura.tipo !== 'IMPORTACAO'"
      @click="escolher('reprocessar')"
    >
      Reprocessar
    </ItemMenu>
    <ItemMenu
      :icone="baixar18"
      :desabilitado="!fatura.importacaoId || !fatura.ucId"
      @click="escolher('baixar')"
    >
      Baixar original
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
