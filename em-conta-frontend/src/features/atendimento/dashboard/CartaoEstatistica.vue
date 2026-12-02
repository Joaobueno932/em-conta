<script setup lang="ts">
/** "Stat Card" do Dashboard (DA-01..04): ícone de 24, rótulo de 13 px, valor de 24 px e detalhe de 12 px. */
defineProps<{ icone: string; rotulo: string; valor: string | number; detalhe?: string }>()
</script>

<template>
  <div class="estatistica">
    <img :src="icone" alt="" width="24" height="24" />
    <p class="textos">
      <span class="rotulo">{{ rotulo }}</span>
      <strong>{{ valor }}</strong>
      <span v-if="detalhe" class="detalhe">{{ detalhe }}</span>
    </p>
  </div>
</template>

<style scoped>
.estatistica {
  display: flex;
  flex: 1 0 0;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.estatistica img {
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  margin: 0;
}

.rotulo {
  font-size: 13px;
}

strong {
  font-size: 24px;
  font-weight: 600;
  white-space: nowrap;
}

.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
