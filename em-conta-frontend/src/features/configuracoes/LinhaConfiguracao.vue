<script setup lang="ts">
/** Linha de dado das seções (241:53635): rótulo de 13 px em 230 px, valor de 14 px Medium e nota. */
defineProps<{ rotulo: string; valor: string; nota?: string }>()
</script>

<template>
  <div class="linha-config">
    <span class="rotulo">{{ rotulo }}</span>
    <span class="valor">
      <span>{{ valor }}</span>
      <span v-if="nota" class="nota">{{ nota }}</span>
    </span>
  </div>
</template>

<style scoped>
.linha-config {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.linha-config:last-child {
  border-bottom: none;
}

.rotulo {
  flex-shrink: 0;
  width: 230px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.valor {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  font-size: 14px;
  font-weight: 500;
}

.nota {
  color: var(--cor-texto-3);
  font-size: 11px;
  font-weight: 400;
}
</style>
