<script setup lang="ts">
import fechar19 from '@/shared/assets/figma/fechar-19-branco.svg'

import BotaoAcao from './BotaoAcao.vue'
import JanelaFigma from './JanelaFigma.vue'

/**
 * "Descartar alterações?" (OV-A11, lido pelo MCP figma): janela de 460 px que pergunta antes de
 * sair de um formulário preenchido. Fechar ou "Continuar editando" mantêm o formulário; "Descartar"
 * (vermelho) segue a navegação. Usada com `useAlteracoesPendentes`, que espera a resposta. A edição
 * de usina (OV-U13) troca o texto.
 */
withDefaults(defineProps<{ aberta: boolean; texto?: string; topo?: number }>(), {
  texto: 'As informações preenchidas serão perdidas. Nenhum cadastro foi criado ou alterado.',
})
const emit = defineEmits<{ continuar: []; descartar: [] }>()
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Descartar alterações?"
    :largura="460"
    :topo
    @fechar="emit('continuar')"
  >
    <p class="texto">{{ texto }}</p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('continuar')">Continuar editando</BotaoAcao>
      <BotaoAcao variante="perigo" :icone="fechar19" @click="emit('descartar')">
        Descartar
      </BotaoAcao>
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
