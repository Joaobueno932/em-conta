<script setup lang="ts">
import { ref, useId, watch } from 'vue'

import baixar19 from '@/shared/assets/figma/baixar-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/**
 * "Baixar PDFs em lote" (OV-F06): a janela de exportação sem o formato — escopo em cartões (as
 * cobranças selecionadas, quando houver, ou os resultados atuais), o aviso de que cobranças sem
 * documento final ficam fora do .zip e "Baixar .zip". O download é demonstrativo.
 */
const props = defineProps<{
  selecionadas: { total: number; comDocumento: number }
  resultados: { total: number; comDocumento: number }
}>()
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ baixar: [] }>()

const idEscopo = useId()
const escopo = ref('selecionadas')
watch(aberta, (v) => {
  if (v) escopo.value = props.selecionadas.total ? 'selecionadas' : 'resultados'
})
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`
const descricao = (e: { total: number; comDocumento: number }) =>
  `${plural(e.total, 'cobrança', 'cobranças')} · ${e.comDocumento} com documento final`

function baixar() {
  aberta.value = false
  emit('baixar')
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Baixar PDFs em lote"
    :largura="540"
    :espaco="12"
    @fechar="aberta = false"
  >
    <div class="secao" role="radiogroup" :aria-labelledby="idEscopo">
      <span :id="idEscopo" class="rotulo">Escopo</span>
      <CartaoOpcao
        v-model="escopo"
        valor="selecionadas"
        nome="escopo-pdfs"
        titulo="Cobranças selecionadas"
        :descricao="descricao(selecionadas)"
        :desabilitado="!selecionadas.total"
      />
      <CartaoOpcao
        v-model="escopo"
        valor="resultados"
        nome="escopo-pdfs"
        titulo="Resultados atuais"
        :descricao="descricao(resultados)"
      />
    </div>
    <AvisoCaixa tom="alerta" suave>
      Cobranças em processamento ou com falha não têm documento final e ficam fora do arquivo
      (.zip).
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="baixar19" @click="baixar">Baixar .zip</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.secao {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rotulo {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
