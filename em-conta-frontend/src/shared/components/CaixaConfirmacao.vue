<script setup lang="ts">
import check18 from '@/shared/assets/figma/check-18-branco.svg'

/**
 * Caixa de marcação com rótulo ("Checkbox" do protótipo, lido pelo MCP figma): caixa de 26 px com
 * raio de 5 px, verde com o check quando marcada, e rótulo de 17 px. O <input> nativo fica por baixo.
 * `rotuloOculto` deixa só a caixa à vista (lista de usuários de "Selecionar Responsáveis"); o rótulo
 * continua para o leitor de tela.
 */
const marcado = defineModel<boolean>({ required: true })
defineProps<{ rotulo: string; rotuloOculto?: boolean }>()
</script>

<template>
  <label class="caixa-confirmacao">
    <input v-model="marcado" type="checkbox" class="visualmente-oculto" />
    <span class="caixa" :class="{ marcada: marcado }" aria-hidden="true">
      <img v-if="marcado" :src="check18" alt="" />
    </span>
    <span :class="{ 'visualmente-oculto': rotuloOculto }">{{ rotulo }}</span>
  </label>
</template>

<style scoped>
.caixa-confirmacao {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  color: var(--cor-texto);
  font-size: 17px;
  font-weight: 400;
  line-height: normal;
  cursor: pointer;
}

.caixa {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 26px;
  height: 26px;
  border: 1px solid var(--cor-texto-3);
  border-radius: 5px;
  background: var(--cor-superficie);
}

.caixa.marcada {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque);
}

.caixa img {
  display: block;
}

.caixa-confirmacao:has(input:focus-visible) .caixa {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}
</style>
