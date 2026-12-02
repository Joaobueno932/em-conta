<script setup lang="ts">
/**
 * Selo retangular com borda (componente "UC Badge" do protótipo, lido pelo MCP figma): 12 px Medium,
 * raio de 6 px. `destaque` é o "Faturando", `info` o "Contratada", `neutro` o "Em contratação" e
 * `alerta` o "Vínculo cadastral" (AD-02, UU-01).
 */
defineProps<{ rotulo: string; tom: 'destaque' | 'info' | 'neutro' | 'alerta' }>()
</script>

<template>
  <span class="selo-contorno" :class="`selo-contorno--${tom}`">{{ rotulo }}</span>
</template>

<style scoped>
.selo-contorno {
  display: inline-flex;
  flex-shrink: 0;
  padding: 3px 10px;
  border: 1px solid;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-contorno--destaque {
  border-color: var(--cor-destaque-forte);
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-contorno--info {
  border-color: var(--cor-info);
  background: var(--cor-info-fundo);
  color: var(--cor-info);
}

.selo-contorno--neutro {
  border-color: var(--cor-texto);
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
}

.selo-contorno--alerta {
  border-color: var(--cor-alerta);
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}
</style>
