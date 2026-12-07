<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'

import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import type { Link } from './links-api'

/**
 * "Compartilhar link de renegociação" (OV-F12): canal em cartões (WhatsApp, contato principal, e
 * e-mail), a mensagem pronta com o Pix copia e cola. "Copiar mensagem" põe o texto na área de
 * transferência para o envio pelo canal escolhido; o envio automático ainda não existe.
 */
const props = defineProps<{ link: Link }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ confirmar: [canal: string] }>()

const idCanal = useId()
const canal = ref('WhatsApp')
watch(aberta, (v) => v && (canal.value = 'WhatsApp'))
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const mensagem = computed(() => {
  const l = props.link
  const vence = l.vencimento ? `, vence em ${l.vencimento.slice(0, 5)}` : ''
  const motivo =
    l.finalidade === 'RENEGOCIACAO' ? `regularizar os ${l.descricao.toLowerCase()}` : 'o pagamento'
  return `Olá, ${l.associado.split(' ')[0]}! Segue o Pix para ${motivo} (${moeda(l.valor)}${vence}): ${l.pixCopiaCola ?? ''}`
})

async function confirmar() {
  await navigator.clipboard?.writeText(mensagem.value).catch(() => undefined)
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
        descricao="Contato principal do cadastro"
      />
      <CartaoOpcao
        v-model="canal"
        valor="e-mail"
        nome="canal-link"
        titulo="E-mail"
        descricao="E-mail do cadastro"
      />
    </div>
    <div class="secao">
      <span class="rotulo">Mensagem</span>
      <p class="mensagem">{{ mensagem }}</p>
    </div>
    <AvisoCaixa tom="alerta" suave>
      A mensagem é copiada para você enviar pelo canal escolhido; nada é enviado automaticamente.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="enviar19" @click="confirmar"
        >Copiar mensagem</BotaoAcao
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
