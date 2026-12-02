<script setup lang="ts">
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/** ST-18 "Falar com o suporte (demonstrativo)": o canal oficial ainda está em definição. */
const aberta = defineModel<boolean>('aberta', { required: true })
</script>

<template>
  <JanelaFigma :aberta titulo="Falar com o suporte" :largura="520" @fechar="aberta = false">
    <p class="texto">
      O canal oficial de suporte (telefone, e-mail, horário e prazo de resposta) ainda está em
      definição. Nesta demonstração, nenhuma solicitação é enviada.
    </p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao variante="primario" @click="aberta = false">Fechar</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.texto {
  margin: 0;
  font-size: 14px;
}

.espaco {
  flex: 1 0 0;
}
</style>
