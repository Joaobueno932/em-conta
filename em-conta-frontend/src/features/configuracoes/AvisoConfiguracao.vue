<script setup lang="ts">
import alerta17 from '@/shared/assets/figma/alerta-17-alerta.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'

/** "Aviso — info" e "Aviso — warn" das seções (241:53617, 241:55339): sem borda, 10/14 px, 13 px. */
defineProps<{ tom: 'info' | 'alerta' }>()
</script>

<template>
  <p class="aviso-config" :class="`aviso-config--${tom}`">
    <img :src="tom === 'info' ? informacao17 : alerta17" alt="" width="17" height="17" />
    <span><slot /></span>
  </p>
</template>

<style scoped>
.aviso-config {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
}

.aviso-config img {
  flex-shrink: 0;
}

.aviso-config--info {
  background: var(--cor-info-suave);
}

.aviso-config--alerta {
  background: var(--cor-alerta-suave);
}
</style>
