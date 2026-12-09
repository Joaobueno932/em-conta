<script setup lang="ts">
import { RouterLink } from 'vue-router'

import check22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import fechar17 from '@/shared/assets/figma/fechar-17-texto2.svg'
import informacao22 from '@/shared/assets/figma/informacao-22-info.svg'
import xCirculo22 from '@/shared/assets/figma/x-circulo-22-erro.svg'

import { avisosAtivos, fecharAviso, type TomAviso } from './use-avisos'

const ICONES: Record<TomAviso, string> = {
  sucesso: check22,
  info: informacao22,
  erro: xCirculo22,
}

/**
 * Toast do protótipo (componente "Toast" lido pelo MCP figma em CT-06, OV-C12 e OV-C13): 380 px, a
 * 84 px do topo e 32 px da direita; superfície com borda, raio de 10 px e a sombra dos toasts; barra
 * de 4 × 40 px, ícone de 21,6 px, título de 14 px SemiBold, texto de 13 px e o fechar de 16,8 px.
 * Verde para confirmações, azul para os avisos informativos e vermelho para falhas; a falha também
 * leva o ícone de X e o prefixo "Erro:" no título, para não depender só da cor. A região viva fica
 * sempre presente: o leitor de tela anuncia cada aviso novo sem tirar o foco.
 */
</script>

<template>
  <div class="avisos" role="status" aria-live="polite">
    <div v-for="aviso in avisosAtivos" :key="aviso.id" class="aviso" :class="`aviso--${aviso.tom}`">
      <span class="barra" aria-hidden="true" />
      <img :src="ICONES[aviso.tom]" alt="" />
      <component
        :is="aviso.para ? RouterLink : 'div'"
        :to="aviso.para"
        class="textos"
        @click="aviso.para && fecharAviso(aviso.id)"
      >
        <strong
          ><span v-if="aviso.tom === 'erro'" class="prefixo-erro">Erro: </span
          >{{ aviso.titulo }}</strong
        >
        <span v-if="aviso.texto">{{ aviso.texto }}</span>
      </component>
      <button
        type="button"
        class="fechar"
        aria-label="Fechar aviso"
        title="Fechar aviso"
        @click="fecharAviso(aviso.id)"
      >
        <img :src="fechar17" alt="" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.avisos {
  position: fixed;
  top: 84px;
  right: 32px;
  z-index: 50;
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: min(380px, calc(100vw - 32px));
  pointer-events: none;
}

.aviso {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  box-sizing: border-box;
  padding: 14px 14px 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  filter: drop-shadow(0 10px 14px rgb(13 38 20 / 12%));
  line-height: normal;
  pointer-events: auto;
}

.barra {
  flex-shrink: 0;
  width: 4px;
  height: 40px;
  border-radius: 2px;
  background: var(--cor-destaque);
}

.aviso--info .barra {
  background: var(--cor-info);
}

.aviso--erro {
  border-color: var(--cor-erro);
}

.aviso--erro .barra {
  background: var(--cor-erro-icone);
}

.aviso--erro .textos strong {
  color: var(--cor-erro);
}

.aviso img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

a.textos {
  text-decoration: none;
}

.textos strong {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 600;
}

button.fechar {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

@media (max-width: 40rem) {
  .avisos {
    top: 64px;
    right: 16px;
  }
}
</style>
