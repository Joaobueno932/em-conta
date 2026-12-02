<script setup lang="ts">
import alerta14 from '@/shared/assets/figma/alerta-14-alerta.svg'
import check14 from '@/shared/assets/figma/check-circulo-14-destaque-forte.svg'
import link14 from '@/shared/assets/figma/link-14-texto2.svg'

/**
 * Selo de vínculo da UC candidata ("VinculoBadge" de OV-U09, lido pelo MCP figma): pílula de raio
 * 14 px, ícone de 14,4 px e texto de 12 px Medium — sem vínculo (cinza), vinculada a outra usina
 * (âmbar) ou a esta usina (verde).
 */
export type EstadoVinculo = 'sem' | 'outra' | 'esta'
defineProps<{ estado: EstadoVinculo }>()

const SELOS = {
  sem: { icone: link14, rotulo: 'Sem vínculo' },
  outra: { icone: alerta14, rotulo: 'Vinculada a outra usina' },
  esta: { icone: check14, rotulo: 'Vinculada a esta usina' },
}
</script>

<template>
  <span class="selo-vinculo" :class="`selo-vinculo--${estado}`">
    <img :src="SELOS[estado].icone" alt="" />
    {{ SELOS[estado].rotulo }}
  </span>
</template>

<style scoped>
.selo-vinculo {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo-vinculo img {
  display: block;
}

.selo-vinculo--sem {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.selo-vinculo--outra {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.selo-vinculo--esta {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}
</style>
