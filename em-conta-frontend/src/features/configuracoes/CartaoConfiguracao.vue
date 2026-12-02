<script setup lang="ts">
/**
 * Cartão das seções de Configurações (CF-06..CF-13, MCP figma): 22/18 px de respiro, raio 14,
 * título de 17 px SemiBold com subtítulo de 12 px e as ações à direita; as linhas vêm no slot.
 */
defineProps<{ titulo: string; subtitulo?: string }>()
</script>

<template>
  <section class="cartao-config" :aria-label="titulo">
    <div class="titulo-config">
      <div>
        <h2>{{ titulo }}</h2>
        <p v-if="subtitulo">{{ subtitulo }}</p>
      </div>
      <span class="espaco" />
      <slot name="acoes" />
    </div>
    <slot />
  </section>
</template>

<style scoped>
.cartao-config {
  display: flex;
  flex-direction: column;
  padding: 18px 22px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}

.titulo-config {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-bottom: 10px;
}

h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
}

.titulo-config p {
  margin: 2px 0 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.espaco {
  flex: 1 0 0;
}
</style>
