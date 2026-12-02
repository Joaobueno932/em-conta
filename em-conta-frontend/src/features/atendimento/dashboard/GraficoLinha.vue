<script setup lang="ts">
import { computed, useId } from 'vue'

/**
 * Gráfico de linha do Dashboard ("Atendimentos por hora", DA-01..03): eixo Y com 5 marcas de 12 px,
 * área verde suave sob a linha, pontos em cada hora e as horas embaixo. Os dados vêm de quem usa;
 * o desenho é feito aqui (o quadro traz o traçado como imagem).
 */
const props = withDefaults(
  defineProps<{
    valores: number[]
    horas: string[]
    marcas: number[]
    altura?: number
    rotulo: string
    /** Mostra só uma hora a cada `passo` no eixo X. */
    passo?: number
  }>(),
  { altura: 104, passo: 1 },
)

const id = useId()
const LARGURA = 1000
const maximo = computed(() => props.marcas[props.marcas.length - 1] || 1)
const pontos = computed(() =>
  props.valores.map((v, i) => ({
    x: (i / Math.max(1, props.valores.length - 1)) * LARGURA,
    y: props.altura - (v / maximo.value) * (props.altura - 6) - 3,
  })),
)
const linha = computed(() => pontos.value.map((p) => `${p.x},${p.y}`).join(' '))
const area = computed(() => `0,${props.altura} ${linha.value} ${LARGURA},${props.altura}`)
const descricao = computed(() => props.valores.map((v, i) => `${props.horas[i]}: ${v}`).join('; '))
</script>

<template>
  <figure class="grafico" :style="{ '--altura': `${altura}px` }">
    <div class="eixo-y" aria-hidden="true">
      <span v-for="m in [...marcas].reverse()" :key="m">{{ m }}</span>
    </div>
    <div class="plotagem">
      <svg
        :viewBox="`0 0 ${LARGURA} ${altura}`"
        preserveAspectRatio="none"
        role="img"
        :aria-label="`${rotulo}. ${descricao}`"
      >
        <defs>
          <linearGradient :id="`area-${id}`" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#1f9d45" stop-opacity="0.18" />
            <stop offset="100%" stop-color="#1f9d45" stop-opacity="0" />
          </linearGradient>
        </defs>
        <line
          v-for="(m, i) in marcas"
          :key="m"
          x1="0"
          :x2="LARGURA"
          :y1="(i / (marcas.length - 1)) * altura"
          :y2="(i / (marcas.length - 1)) * altura"
          class="grade"
        />
        <polygon :points="area" :fill="`url(#area-${id})`" />
        <polyline :points="linha" class="traco" />
      </svg>
      <span
        v-for="(p, i) in pontos"
        :key="i"
        class="ponto"
        :style="{ left: `${(p.x / LARGURA) * 100}%`, top: `${p.y}px` }"
      />
      <div class="eixo-x" aria-hidden="true">
        <span
          v-for="(h, i) in horas"
          :key="h"
          :style="{ left: `${(i / Math.max(1, horas.length - 1)) * 100}%` }"
          >{{ i % passo === 0 ? h : '' }}</span
        >
      </div>
    </div>
  </figure>
</template>

<style scoped>
.grafico {
  display: flex;
  gap: 10px;
  width: 100%;
  margin: 0;
  padding-bottom: 26px;
}

.eixo-y {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  align-items: flex-end;
  height: var(--altura);
  margin-top: -7px;
  margin-bottom: 7px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.plotagem {
  position: relative;
  flex: 1 0 0;
  height: var(--altura);
}

svg {
  display: block;
  width: 100%;
  height: 100%;
  overflow: visible;
}

.grade {
  stroke: var(--cor-borda);
  stroke-width: 1;
  vector-effect: non-scaling-stroke;
}

.traco {
  fill: none;
  stroke: #1f9d45;
  stroke-width: 2;
  vector-effect: non-scaling-stroke;
}

.ponto {
  position: absolute;
  width: 8px;
  height: 8px;
  margin: -4px 0 0 -4px;
  border: 2px solid var(--cor-superficie);
  border-radius: 50%;
  background: #1f9d45;
  box-sizing: border-box;
}

.eixo-x {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.eixo-x span {
  position: absolute;
  transform: translateX(-50%);
  white-space: nowrap;
}
</style>
