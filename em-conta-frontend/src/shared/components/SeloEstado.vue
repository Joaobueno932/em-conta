<script setup lang="ts">
/**
 * Selo arredondado com ícone (componente "Badge" do protótipo, lido pelo MCP figma): 12 px Medium,
 * ícone de 14,88 px, raio de 14 px. O tom define fundo e texto: `destaque` (verde), `info` (azul),
 * `alerta` (âmbar), `erro` (vermelho) e `neutro` (cinza).
 */
defineProps<{
  rotulo: string
  icone?: string
  tom: 'destaque' | 'info' | 'alerta' | 'erro' | 'neutro'
}>()
</script>

<template>
  <span class="selo-estado" :class="`selo-estado--${tom}`">
    <img v-if="icone" :src="icone" alt="" />
    {{ rotulo }}
  </span>
</template>

<style scoped>
.selo-estado {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px 4px 10px;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-estado img {
  display: block;
  flex-shrink: 0;
}

.selo-estado--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-estado--info {
  background: var(--cor-info-fundo);
  color: var(--cor-info);
}

.selo-estado--alerta {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.selo-estado--erro {
  background: var(--cor-erro-fundo);
  color: var(--cor-erro-icone);
}

.selo-estado--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}
</style>
