<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'

import fechar18 from '@/shared/assets/figma/fechar-18-texto2.svg'

/**
 * Popover e menu das pranchas de Associados (OV-P01 a OV-P03, OV-H01 e OV-H02, lidos pelo MCP
 * figma): superfície com borda, raio de 12 px e a sombra 0 12 32 dos overlays. `popover` tem 16 ×
 * 18 px de respiro e o cabeçalho de 15 px SemiBold com o fechar de 18 px (`fechavel`); `menu` tem
 * 6 px. Abre 8 px abaixo do gatilho, alinhado à direita (ou à esquerda); Esc e clique fora
 * fecham e o foco volta ao gatilho. `fixo` posiciona pela tela, para o menu das linhas não ser
 * cortado pela rolagem da tabela; rolar a página o fecha.
 */
const props = withDefaults(
  defineProps<{
    rotulo: string
    titulo?: string
    fechavel?: boolean
    largura: number
    tipo?: 'popover' | 'menu'
    alinhamento?: 'direita' | 'esquerda'
    espaco?: number
    fixo?: boolean
    /** Com `fixo`: abre 8 px acima do gatilho (gatilho perto do fim da tela, como no painel). */
    acima?: boolean
  }>(),
  { tipo: 'popover', alinhamento: 'direita', espaco: 12 },
)
const aberto = defineModel<boolean>('aberto', { required: true })

const raiz = ref<HTMLElement | null>(null)
const painel = ref<HTMLElement | null>(null)
const posicaoFixa = ref<Record<string, string>>({})

function medirPosicao() {
  const caixa = raiz.value?.getBoundingClientRect()
  if (!caixa) return
  posicaoFixa.value = {
    position: 'fixed',
    ...(props.acima
      ? { top: 'auto', bottom: `${document.documentElement.clientHeight - caixa.top + 8}px` }
      : { top: `${caixa.bottom + 8}px` }),
    ...(props.alinhamento === 'direita'
      ? { right: `${document.documentElement.clientWidth - caixa.right}px`, left: 'auto' }
      : { left: `${caixa.left}px`, right: 'auto' }),
  }
}

const aoRolar = () => fechar(false)

function fechar(devolverFoco = true) {
  aberto.value = false
  if (devolverFoco)
    void nextTick(() =>
      raiz.value?.querySelector<HTMLElement>('[aria-haspopup], button, a')?.focus(),
    )
}

function aoClicarFora(evento: PointerEvent) {
  if (raiz.value && !raiz.value.contains(evento.target as Node)) fechar(false)
}

watch(aberto, async (valor) => {
  if (valor) {
    document.addEventListener('pointerdown', aoClicarFora)
    if (props.fixo) {
      medirPosicao()
      window.addEventListener('scroll', aoRolar, { capture: true, once: true })
    }
    await nextTick()
    const primeiro = painel.value?.querySelector<HTMLElement>(
      props.tipo === 'menu' ? '[role="menuitem"]' : 'select, input, button:not(.fechar)',
    )
    ;(primeiro ?? painel.value)?.focus({ preventScroll: true })
  } else {
    document.removeEventListener('pointerdown', aoClicarFora)
    window.removeEventListener('scroll', aoRolar, { capture: true })
  }
})
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', aoClicarFora)
  window.removeEventListener('scroll', aoRolar, { capture: true })
})

defineExpose({ fechar })
</script>

<template>
  <div ref="raiz" class="painel-flutuante-ancora" @keydown.esc.stop="aberto && fechar()">
    <slot name="gatilho" />
    <div
      v-if="aberto"
      ref="painel"
      class="painel-flutuante"
      :class="[`painel-flutuante--${tipo}`, `painel-flutuante--${alinhamento}`]"
      :style="{ width: `${largura}px`, gap: `${espaco}px`, ...(fixo ? posicaoFixa : {}) }"
      :role="tipo === 'menu' ? 'menu' : 'dialog'"
      :aria-label="rotulo"
      tabindex="-1"
    >
      <header v-if="titulo" class="cabecalho">
        <h3>{{ titulo }}</h3>
        <button
          v-if="fechavel"
          type="button"
          class="fechar"
          :aria-label="`Fechar ${titulo.toLowerCase()}`"
          @click="fechar()"
        >
          <img :src="fechar18" alt="" />
        </button>
      </header>
      <slot :fechar="fechar" />
    </div>
  </div>
</template>

<style scoped>
.painel-flutuante-ancora {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
}

.painel-flutuante {
  position: absolute;
  z-index: 30;
  top: calc(100% + 8px);
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-overlay);
  color: var(--cor-texto);
  line-height: normal;
  text-align: left;
}

.painel-flutuante:focus {
  outline: none;
}

.painel-flutuante--direita {
  right: 0;
}

.painel-flutuante--esquerda {
  left: 0;
}

.painel-flutuante--popover {
  padding: 16px 18px;
}

.painel-flutuante--menu {
  padding: 6px;
}

.cabecalho {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  line-height: normal;
}

.fechar {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.fechar img {
  display: block;
}
</style>
