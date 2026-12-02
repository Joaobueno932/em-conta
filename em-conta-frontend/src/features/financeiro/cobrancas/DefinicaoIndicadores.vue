<script setup lang="ts">
import { ref } from 'vue'

import info18 from '@/shared/assets/figma/informacao-18-info.svg'
import definicao14 from '@/shared/assets/figma/informacao-14-texto3.svg'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

/**
 * Ícone de definição dos indicadores de Cobranças e o popover "Como ler os indicadores" (OV-F03,
 * lido pelo MCP figma): 380 px, 16 × 18 px de respiro, título de 15 px SemiBold, termos de 13 px
 * SemiBold com a definição de 12 px e o aviso info sem borda sobre os links de renegociação.
 */
defineProps<{ indicador: string }>()
const aberto = ref(false)

const TERMOS = [
  ['Valor emitido', 'Soma das cobranças com vencimento no período selecionado.'],
  [
    'Valor recebido',
    'Baixas (pagamentos) confirmadas pela integração no período. A conciliação bancária é um estado distinto, acompanhada à parte.',
  ],
  ['Saldo em aberto', 'Emitido − recebido.'],
  ['dos quais vencido', 'Parte do saldo em aberto cujo vencimento já passou. Não somar ao saldo.'],
]
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    rotulo="Como ler os indicadores"
    :largura="380"
    alinhamento="esquerda"
    :espaco="12"
  >
    <template #gatilho>
      <button
        type="button"
        class="gatilho"
        aria-haspopup="dialog"
        :aria-expanded="aberto"
        :aria-label="`Definição de ${indicador}`"
        @click="aberto = !aberto"
      >
        <img :src="definicao14" alt="" width="14.4" height="14.4" />
      </button>
    </template>
    <p class="titulo">Como ler os indicadores</p>
    <dl>
      <div v-for="[termo, texto] in TERMOS" :key="termo">
        <dt>{{ termo }}</dt>
        <dd>{{ texto }}</dd>
      </div>
    </dl>
    <p class="aviso">
      <img :src="info18" alt="" width="18" height="18" />
      Links de renegociação não entram nos indicadores: o valor continua contado nas cobranças de
      origem.
    </p>
  </PainelFlutuante>
</template>

<style scoped>
.gatilho {
  display: inline-flex;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: none;
  cursor: pointer;
}

.gatilho img {
  display: block;
}

.titulo {
  margin: 0;
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 600;
  line-height: normal;
}

dl {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  line-height: normal;
}

dl div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

dt {
  color: var(--cor-texto);
  font-size: 13px;
  font-weight: 600;
}

dd {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
  white-space: normal;
}

.aviso {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 11px 14px;
  border-radius: 8px;
  background: var(--cor-info-suave);
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 400;
  line-height: normal;
  white-space: normal;
}

.aviso img {
  display: block;
  flex-shrink: 0;
}
</style>
