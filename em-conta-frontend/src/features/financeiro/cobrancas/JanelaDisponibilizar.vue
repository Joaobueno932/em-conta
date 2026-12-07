<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/**
 * "Disponibilizar fatura ao associado" (OV-F07): nada é enviado sem esta confirmação. Os canais
 * começam marcados. A disponibilização fica registrada no histórico da cobrança; o envio da mensagem
 * pelos canais depende da integração de notificações (ainda não ligada à cobrança).
 */
defineProps<{ codigo: string; associado: string }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ confirmar: [canais: string[]] }>()

const canais = computed(() => [
  { valor: 'EMAIL', rotulo: 'E-mail' },
  { valor: 'WHATSAPP', rotulo: 'WhatsApp' },
])
const marcados = ref<string[]>([])
watch(aberta, (v) => {
  if (v) marcados.value = canais.value.map((c) => c.valor)
})

function confirmar() {
  aberta.value = false
  emit('confirmar', marcados.value)
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Disponibilizar fatura ao associado"
    :largura="540"
    :espaco="12"
    @fechar="aberta = false"
  >
    <p class="texto">
      Envie a fatura {{ codigo }} e os meios de pagamento para {{ associado }}. Nada é enviado sem
      esta confirmação.
    </p>
    <ChipsFiltro v-model="marcados" rotulo="Canais" :opcoes="canais" />
    <AvisoCaixa tom="alerta" suave>
      A disponibilização fica registrada no histórico. O envio da mensagem pelos canais ainda
      depende da integração de notificações.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="enviar19"
        :desabilitado="!marcados.length"
        @click="confirmar"
      >
        Confirmar envio
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.texto {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
