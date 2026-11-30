<script setup lang="ts">
import { computed } from 'vue'

import alerta13 from '@/shared/assets/figma/alerta-13-alerta.svg'
import arquivoCheck13 from '@/shared/assets/figma/arquivo-check-13-texto2.svg'
import check13 from '@/shared/assets/figma/check-circulo-13-destaque-forte.svg'
import editar13 from '@/shared/assets/figma/editar-13-texto2.svg'
import relogio13 from '@/shared/assets/figma/relogio-13-alerta.svg'
import x13 from '@/shared/assets/figma/x-circulo-13-erro.svg'

import type { Conferencia, Processamento } from './faturas.mock'

/**
 * Selos de processamento e de conferência ("ProcessamentoBadge" e "ConferenciaBadge" do protótipo,
 * lidos pelo MCP figma): 3 × 8/10 px de respiro, raio de 12 px, ícone de 13,2 px e texto de 11 px
 * Medium. Ficam empilhados na tabela (4 px) e lado a lado no título do detalhe.
 */
const props = defineProps<{ processamento: Processamento; conferencia: Conferencia }>()

const PROCESSAMENTO: Record<Processamento, { rotulo: string; icone: string }> = {
  ARQUIVO: { rotulo: 'Arquivo processado', icone: arquivoCheck13 },
  MANUAL: { rotulo: 'Inserção manual', icone: editar13 },
  FALHA: { rotulo: 'Falha no arquivo', icone: x13 },
}
const CONFERENCIA: Record<Conferencia, { rotulo: string; icone: string; tom: string }> = {
  CONFERIDA: { rotulo: 'Conferida', icone: check13, tom: 'destaque' },
  PENDENTE: { rotulo: 'Conferência pendente', icone: relogio13, tom: 'alerta' },
  DIVERGENCIA: { rotulo: 'Divergência', icone: alerta13, tom: 'alerta' },
  UC_NAO_LOCALIZADA: { rotulo: 'UC não localizada', icone: x13, tom: 'erro' },
}
const p = computed(() => PROCESSAMENTO[props.processamento])
const c = computed(() => CONFERENCIA[props.conferencia])
</script>

<template>
  <span class="selo selo--neutro"><img :src="p.icone" alt="" />{{ p.rotulo }}</span>
  <span class="selo" :class="`selo--${c.tom}`"><img :src="c.icone" alt="" />{{ c.rotulo }}</span>
</template>

<style scoped>
.selo {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px 3px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 500;
  line-height: normal;
  white-space: nowrap;
}

.selo img {
  display: block;
}

.selo--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.selo--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo--alerta {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.selo--erro {
  background: var(--cor-erro-suave);
  color: var(--cor-erro-icone);
}
</style>
