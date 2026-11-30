<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'

import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { associadoCobranca } from './cobrancas.mock'
import { total, type Link } from './links.mock'

/**
 * "Compartilhar link de renegociação" (OV-F12): canal em cartões (WhatsApp, contato principal, e
 * e-mail quando cadastrado), a mensagem pronta e o aviso de que o envio só ocorre após a
 * confirmação. O envio é demonstrativo.
 */
const props = defineProps<{ link: Link }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ confirmar: [canal: string] }>()

const idCanal = useId()
const canal = ref('WhatsApp')
watch(aberta, (v) => v && (canal.value = 'WhatsApp'))
const cadastro = computed(() => associadoCobranca(props.link.associado))
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const mensagem = computed(() => {
  const l = props.link
  const vence = l.vencimento ? `, vence em ${l.vencimento.slice(0, 5)}` : ''
  const motivo =
    l.finalidade === 'RENEGOCIACAO' ? `regularizar os ${l.descricao.toLowerCase()}` : 'o pagamento'
  return `Olá, ${l.associado.split(' ')[0]}! Segue o link para ${motivo} (${moeda(total(l))}${vence}): ${l.url}`
})

function confirmar() {
  aberta.value = false
  emit('confirmar', canal.value)
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Compartilhar link de renegociação"
    :largura="540"
    :espaco="12"
    @fechar="aberta = false"
  >
    <div class="secao" role="radiogroup" :aria-labelledby="idCanal">
      <span :id="idCanal" class="rotulo">Canal</span>
      <CartaoOpcao
        v-model="canal"
        valor="WhatsApp"
        nome="canal-link"
        titulo="WhatsApp"
        :descricao="`${cadastro?.whatsapp ?? 'não cadastrado'} · contato principal`"
      />
      <CartaoOpcao
        v-model="canal"
        valor="e-mail"
        nome="canal-link"
        titulo="E-mail"
        :descricao="cadastro?.email ?? 'não cadastrado'"
        :desabilitado="!cadastro?.email"
      />
    </div>
    <div class="secao">
      <span class="rotulo">Mensagem</span>
      <p class="mensagem">{{ mensagem }}</p>
    </div>
    <AvisoCaixa tom="alerta" suave>
      O envio só ocorre após sua confirmação. Demonstração — nenhuma mensagem real é enviada.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="enviar19" @click="confirmar"
        >Confirmar envio</BotaoAcao
      >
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

.mensagem {
  margin: 0;
  padding: 12px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
  overflow-wrap: anywhere;
}

.espaco {
  flex: 1 0 0;
}
</style>
