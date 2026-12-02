<script setup lang="ts">
import { useId } from 'vue'

/**
 * Caixa da coluna lateral da página do associado ("Side Box" de AD-01, lido pelo MCP figma):
 * superfície com borda, raio de 14 px, sombra curta e 16 px de respiro; cabeçalho com o ícone de
 * 20,4 px, o título de 16 px SemiBold e a contagem de 14 px em cinza ("(12)"). Sem `contagem`, o
 * cabeçalho fica só com o título (Últimas faturas, Automações). Os itens vão no slot, a 10 px.
 */
withDefaults(defineProps<{ titulo: string; icone: string; contagem?: number | null }>(), {
  contagem: null,
})
const idTitulo = useId()
</script>

<template>
  <section class="caixa-lateral" :aria-labelledby="idTitulo">
    <header>
      <img :src="icone" alt="" />
      <h2 :id="idTitulo">{{ titulo }}</h2>
      <span v-if="contagem !== null" class="contagem">({{ contagem }})</span>
    </header>
    <slot />
  </section>
</template>

<style scoped>
.caixa-lateral {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

header {
  display: flex;
  gap: 10px;
  align-items: center;
  align-self: stretch;
  line-height: normal;
}

header img {
  display: block;
  flex-shrink: 0;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
  line-height: normal;
}

.contagem {
  color: var(--cor-texto-2);
  font-size: 14px;
}
</style>
