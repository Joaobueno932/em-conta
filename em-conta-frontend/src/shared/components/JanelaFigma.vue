<script setup lang="ts">
import { nextTick, ref, useId, watch } from 'vue'

import fechar24 from '@/shared/assets/figma/fechar-24-texto2.svg'

/**
 * Janela das pranchas de Associados ("Modal/Header" + corpo + rodapé, lida pelo MCP figma), sobre o
 * <dialog> nativo: o restante da página fica inerte, Esc fecha e o foco volta ao controle que abriu.
 * `lateral` é o painel de 580 px encostado à direita, na altura da tela (revisão de pendências e
 * detalhe de alterações); sem ele, a janela centralizada de `largura` px ("Descartar correção?").
 * Cabeçalho: título de 20 px SemiBold, subtítulo de 13 px e o fechar de 24 px.
 */
const props = withDefaults(
  defineProps<{
    aberta: boolean
    titulo: string
    subtitulo?: string
    lateral?: boolean
    largura?: number
    /** Intervalo entre os blocos do corpo: 16 px nos painéis, 12 px nas janelas de exportação. */
    espaco?: number
    /** Distância do topo da tela; sem ela, a janela fica centralizada (as de Usinas ficam a 110 px). */
    topo?: number
  }>(),
  { largura: 460, espaco: 16 },
)
const emit = defineEmits<{ fechar: [] }>()

const idTitulo = useId()
const dialogo = ref<HTMLDialogElement | null>(null)
let origem: HTMLElement | null = null

watch(
  () => props.aberta,
  async (aberta) => {
    await nextTick()
    const el = dialogo.value
    if (!el) return
    if (aberta && !el.open) {
      origem = document.activeElement instanceof HTMLElement ? document.activeElement : null
      el.showModal?.()
      if (!el.open) el.setAttribute('open', '')
    } else if (!aberta && el.open) {
      el.close?.()
      el.removeAttribute('open')
      origem?.focus()
      origem = null
    }
  },
  { immediate: true },
)
</script>

<template>
  <dialog
    ref="dialogo"
    class="janela-figma"
    :class="{ lateral }"
    :style="
      lateral
        ? undefined
        : {
            width: `min(${largura}px, calc(100vw - 32px))`,
            ...(topo === undefined ? {} : { marginTop: `${topo}px`, marginBottom: 'auto' }),
          }
    "
    :aria-labelledby="idTitulo"
    @cancel.prevent="emit('fechar')"
  >
    <header class="cabecalho">
      <div class="textos">
        <h2 :id="idTitulo">{{ titulo }}</h2>
        <p v-if="subtitulo">{{ subtitulo }}</p>
      </div>
      <button type="button" class="fechar" aria-label="Fechar" @click="emit('fechar')">
        <img :src="fechar24" alt="" />
      </button>
    </header>
    <div class="corpo" :style="{ gap: `${espaco}px` }"><slot /></div>
    <footer v-if="$slots.rodape" class="rodape"><slot name="rodape" /></footer>
  </dialog>
</template>

<style scoped>
.janela-figma {
  flex-direction: column;
  max-width: none;
  max-height: calc(100dvh - 32px);
  padding: 0;
  overflow: hidden;
  border: none;
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-overlay);
  color: var(--cor-texto);
  line-height: normal;
}

.janela-figma[open] {
  display: flex;
}

.janela-figma.lateral {
  width: min(580px, 100vw);
  height: 100dvh;
  max-height: 100dvh;
  margin: 0 0 0 auto;
  border-radius: 0;
  box-shadow: var(--sombra-painel-lateral);
}

.janela-figma::backdrop {
  background: rgb(30 36 32 / 35%);
}

.cabecalho {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 12px;
  padding: 20px 20px 16px 24px;
  border-bottom: 1px solid var(--cor-borda);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  line-height: normal;
}

.textos p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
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

.corpo {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
  padding: 18px 24px;
  overflow-y: auto;
}

.rodape {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 10px;
  padding: 14px 24px 18px;
  border-top: 1px solid var(--cor-borda);
}
</style>
