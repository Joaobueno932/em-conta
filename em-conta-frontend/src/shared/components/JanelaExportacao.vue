<script setup lang="ts">
import { ref, useId, watch } from 'vue'

import baixar19 from '@/shared/assets/figma/baixar-19-branco.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'

import AvisoCaixa from './AvisoCaixa.vue'
import BotaoAcao from './BotaoAcao.vue'
import CartaoOpcao from './CartaoOpcao.vue'
import JanelaFigma from './JanelaFigma.vue'

/**
 * Janela "Exportar …" e a "Exportação pronta" que a segue (OV-P04/OV-P05, OV-H04/OV-H05 e
 * OV-C09/OV-C10, lidas pelo MCP figma): 540 px e 12 px entre os blocos (Contratos: 520 px e 14 px);
 * rótulos de 12 px Medium; formato em dois cartões lado a lado (.xlsx marcado), o slot `secoes` para
 * escolhas próprias da tela e o escopo em cartões de largura total (um escopo pode vir desabilitado);
 * o aviso sem borda, quando houver, e, no rodapé à direita, Cancelar e Exportar. Exportar troca para
 * a janela de 480 px com a mensagem de `pronta`. Sem `pronta`, Exportar fecha a janela e emite
 * `exportar` (Usinas avisa por toast, OV-U14); lá os cartões de formato ficam a 14 px. O protótipo não
 * gera arquivo: o download é demonstrativo.
 */
const props = withDefaults(
  defineProps<{
    titulo: string
    escopos: { valor: string; titulo: string; descricao: string; desabilitado?: boolean }[]
    aviso?: string
    pronta?: (formato: 'csv' | 'xlsx') => string
    largura?: number
    espaco?: number
    espacoFormato?: number
    rotuloEscopo?: string
    topo?: number
  }>(),
  { largura: 540, espaco: 12, espacoFormato: 10, rotuloEscopo: 'Escopo' },
)
const emit = defineEmits<{ exportar: [formato: 'csv' | 'xlsx'] }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const escopo = defineModel<string>('escopo', { required: true })

const idFormato = useId()
const idEscopo = useId()
const formato = ref<'csv' | 'xlsx'>('xlsx')
const mensagem = ref('')

watch(aberta, (valor) => {
  if (valor) {
    formato.value = 'xlsx'
    mensagem.value = ''
  }
})

function exportar() {
  if (props.pronta) {
    mensagem.value = props.pronta(formato.value)
    return
  }
  aberta.value = false
  emit('exportar', formato.value)
}
</script>

<template>
  <JanelaFigma
    :aberta="aberta && !mensagem"
    :titulo
    :largura
    :espaco
    :topo
    @fechar="aberta = false"
  >
    <div class="secao" role="radiogroup" :aria-labelledby="idFormato">
      <span :id="idFormato" class="rotulo">Formato</span>
      <div class="lado-a-lado" :style="{ gap: `${espacoFormato}px` }">
        <CartaoOpcao
          v-model="formato"
          valor="csv"
          nome="formato-exportacao"
          titulo=".csv"
          descricao="Texto separado por vírgulas"
        />
        <CartaoOpcao
          v-model="formato"
          valor="xlsx"
          nome="formato-exportacao"
          titulo=".xlsx"
          descricao="Planilha do Excel"
        />
      </div>
    </div>
    <slot name="secoes" />
    <div class="secao" role="radiogroup" :aria-labelledby="idEscopo">
      <span :id="idEscopo" class="rotulo">{{ rotuloEscopo }}</span>
      <div class="empilhado">
        <CartaoOpcao
          v-for="e in escopos"
          :key="e.valor"
          v-model="escopo"
          :valor="e.valor"
          nome="escopo-exportacao"
          :titulo="e.titulo"
          :descricao="e.descricao"
          :desabilitado="e.desabilitado"
        />
      </div>
    </div>
    <AvisoCaixa v-if="aviso" tom="info" suave>{{ aviso }}</AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="baixar19" @click="exportar">Exportar</BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta && !!mensagem"
    titulo="Exportação pronta"
    :largura="480"
    :espaco="12"
    @fechar="aberta = false"
  >
    <AvisoCaixa tom="sucesso" suave>{{ mensagem }}</AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao variante="primario" :icone="check19" @click="aberta = false">Concluir</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.secao {
  display: flex;
  flex-direction: column;
  gap: inherit;
}

.rotulo {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.lado-a-lado {
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.empilhado {
  display: flex;
  flex-direction: column;
  gap: inherit;
}

.espaco {
  flex: 1 0 0;
}
</style>
