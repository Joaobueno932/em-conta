<script setup lang="ts">
import { useId } from 'vue'

/**
 * Cartão branco das pranchas de Associados (lido pelo MCP figma): raio de 14 px, sombra leve,
 * respiro de 18 px em cima, 16 embaixo e 20 nas laterais. O título (17 px SemiBold) e o complemento
 * cinza ("1 de 2 assinaram", "3 UCs") são opcionais; `espaco` é o intervalo entre os blocos internos.
 */
withDefaults(defineProps<{ titulo?: string; complemento?: string; espaco?: number }>(), {
  espaco: 0,
})
const idTitulo = useId()
</script>

<template>
  <section
    class="cartao-secao"
    :style="{ gap: `${espaco}px` }"
    :aria-labelledby="titulo ? idTitulo : undefined"
  >
    <div v-if="titulo" class="titulo-cartao">
      <h2 :id="idTitulo">{{ titulo }}</h2>
      <span v-if="complemento" class="complemento">{{ complemento }}</span>
    </div>
    <slot />
  </section>
</template>

<style scoped>
.cartao-secao {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
  line-height: normal;
}

.titulo-cartao {
  display: flex;
  align-items: center;
  gap: 10px;
  white-space: nowrap;
}

h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
  line-height: normal;
}

.complemento {
  color: var(--cor-texto-2);
  font-size: 13px;
}
</style>
