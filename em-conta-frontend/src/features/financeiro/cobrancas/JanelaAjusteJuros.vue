<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import cadeado16 from '@/shared/assets/figma/cadeado-16-texto3.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/**
 * "Ajustar juros e multa" (OV-F10, lida pelo MCP figma): 520 px; o valor calculado em campo só de
 * leitura (cadeado de 15,6 px), o novo valor e a justificativa obrigatória, registrada no histórico.
 */
const props = defineProps<{ calculado: number }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ aplicar: [valor: number, justificativa: string] }>()

const valor = ref('')
const justificativa = ref('')
const tentou = ref(false)
watch(aberta, (v) => {
  if (!v) return
  valor.value = ''
  justificativa.value = ''
  tentou.value = false
})
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = computed(() => Number(valor.value.replace(/[^\d,]/g, '').replace(',', '.')))
const erros = computed(() => ({
  valor: valor.value.trim() && numero.value >= 0 ? null : 'Informe o novo valor.',
  justificativa: justificativa.value.trim() ? null : 'A justificativa é obrigatória.',
}))

function aplicar() {
  tentou.value = true
  if (erros.value.valor || erros.value.justificativa) return
  aberta.value = false
  emit('aplicar', numero.value, justificativa.value.trim())
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Ajustar juros e multa"
    :largura="520"
    :espaco="12"
    @fechar="aberta = false"
  >
    <AvisoCaixa tom="info" suave :icone="informacao18">
      Disponível apenas para perfil autorizado (financeiro/administrador).
    </AvisoCaixa>
    <div class="leitura">
      <span class="rotulo">Valor calculado pela configuração do cliente</span>
      <span class="caixa">
        <img :src="cadeado16" alt="" width="15.6" height="15.6" />
        {{ moeda(props.calculado) }}
      </span>
      <span class="ajuda">Base: débitos vencidos de origem</span>
    </div>
    <CampoEntrada
      v-model="valor"
      rotulo="Novo valor de juros e multa"
      obrigatorio
      placeholder="R$ 0,00"
      :erro="tentou ? erros.valor : null"
    />
    <CampoEntrada
      v-model="justificativa"
      rotulo="Justificativa"
      obrigatorio
      ajuda="Obrigatória — registrada no histórico com autor e data."
      :erro="tentou ? erros.justificativa : null"
    />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="check19" @click="aplicar">Aplicar ajuste</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* Read-only Field: rótulo de 13 px Medium, caixa superfície-2 de 10 × 12 px e ajuda de 11 px. */
.leitura {
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  font-size: 13px;
  font-weight: 500;
}

.caixa {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 14px;
}

.caixa img {
  display: block;
}

.ajuda {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.espaco {
  flex: 1 0 0;
}
</style>
