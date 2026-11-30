<script setup lang="ts">
import { computed } from 'vue'

import alerta16 from '@/shared/assets/figma/alerta-16-alerta.svg'
import arquivo16 from '@/shared/assets/figma/arquivo-16-texto2.svg'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import check16 from '@/shared/assets/figma/check-circulo-16-destaque-forte.svg'
import copiar16 from '@/shared/assets/figma/copiar-16-info.svg'
import remover16 from '@/shared/assets/figma/remover-16-texto3.svg'
import seta16 from '@/shared/assets/figma/seta-direita-16-texto3.svg'
import x16 from '@/shared/assets/figma/x-circulo-16-erro.svg'

/**
 * Linha de arquivo das janelas de importação ("ImportFileItem", IM-01 a IM-07, lido pelo MCP
 * figma): 10 × 14 px de respiro, raio de 10 px, ícone de 19,2 px, nome em 13 px Medium, tipo e
 * tamanho em 11 px e o resultado à direita (12 px Medium, ícone de 15,6 px). Pendente fica sobre o
 * âmbar claro e falha sobre o vermelho claro. Com `remover`, mostra o "×"; com `abrir`, a seta e o
 * clique na linha.
 */
export type EstadoArquivo =
  | 'AGUARDANDO_ENVIO'
  | 'AGUARDANDO'
  | 'EXTRAINDO'
  | 'PROCESSADO'
  | 'PENDENTE'
  | 'DUPLICIDADE'
  | 'FALHA'

const props = defineProps<{
  nome: string
  meta: string
  estado: EstadoArquivo
  mensagem?: string
  remover?: boolean
  abrir?: boolean
}>()
const emit = defineEmits<{ remover: []; abrir: [] }>()

const RESULTADO: Record<EstadoArquivo, { icone?: string; tom: string; texto: string }> = {
  AGUARDANDO_ENVIO: { icone: arquivo16, tom: 'neutro', texto: 'Aguardando envio' },
  AGUARDANDO: { icone: arquivo16, tom: 'neutro', texto: 'Aguardando' },
  EXTRAINDO: { tom: 'info', texto: 'Extraindo dados…' },
  PROCESSADO: { icone: check16, tom: 'destaque', texto: '' },
  PENDENTE: { icone: alerta16, tom: 'alerta', texto: '' },
  DUPLICIDADE: { icone: copiar16, tom: 'info', texto: '' },
  FALHA: { icone: x16, tom: 'erro', texto: '' },
}
const resultado = computed(() => RESULTADO[props.estado])
const fundo = computed(() =>
  props.estado === 'PENDENTE' ? 'pendente' : props.estado === 'FALHA' ? 'falha' : '',
)
</script>

<template>
  <component
    :is="abrir ? 'button' : 'div'"
    :type="abrir ? 'button' : undefined"
    class="linha-arquivo"
    :class="[fundo, { clicavel: abrir }]"
    @click="abrir && emit('abrir')"
  >
    <img :src="arquivo19" alt="" width="19.2" height="19.2" />
    <span class="textos">
      <strong>{{ nome }}</strong>
      <span>{{ meta }}</span>
    </span>
    <span class="resultado" :class="`resultado--${resultado.tom}`">
      <img v-if="resultado.icone" :src="resultado.icone" alt="" width="15.6" height="15.6" />
      {{ mensagem || resultado.texto }}
    </span>
    <button
      v-if="remover"
      type="button"
      class="remover"
      :aria-label="`Remover ${nome}`"
      @click.stop="emit('remover')"
    >
      <img :src="remover16" alt="" width="15.6" height="15.6" />
    </button>
    <img v-else-if="abrir" :src="seta16" alt="" width="15.6" height="15.6" />
  </component>
</template>

<style scoped>
.linha-arquivo {
  box-sizing: border-box;
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 10px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  line-height: normal;
  text-align: left;
}

.linha-arquivo.pendente {
  background: var(--cor-alerta-suave);
}

.linha-arquivo.falha {
  background: var(--cor-erro-suave);
}

.linha-arquivo.clicavel {
  cursor: pointer;
}

.linha-arquivo img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.textos strong {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  text-overflow: ellipsis;
}

.textos span {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.resultado {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}

.resultado--neutro {
  color: var(--cor-texto-2);
}

.resultado--destaque {
  color: var(--cor-destaque-forte);
}

.resultado--info {
  color: var(--cor-info);
}

.resultado--alerta {
  color: var(--cor-alerta);
}

.resultado--erro {
  color: var(--cor-erro-icone);
}

.remover {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}
</style>
