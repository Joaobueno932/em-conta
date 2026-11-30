<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'

/**
 * Botão do componente "Button" do protótipo (MCP figma, pranchas de Associados): 15 px Medium,
 * ícone de 19,2 px, respiro de 11 × 20 px, raio de 10 px. `primario` é o gradiente verde, `contorno`
 * o branco com borda, `perigo` o vermelho de "Cancelar solicitação" e `texto` o sem fundo nem borda
 * ("Cancelar" dos assistentes). `contorno-destaque` é o contorno com borda verde ("Exportar" de
 * Pendências). Com `para`, vira link.
 * O ícone é o SVG exportado do Figma (src/shared/assets/figma), no tamanho do próprio arquivo.
 */
withDefaults(
  defineProps<{
    variante?: 'primario' | 'contorno' | 'contorno-destaque' | 'perigo' | 'texto'
    icone?: string
    para?: RouteLocationRaw
    tipo?: 'button' | 'submit'
    desabilitado?: boolean
  }>(),
  { variante: 'contorno', tipo: 'button' },
)
</script>

<template>
  <RouterLink v-if="para" :to="para" class="botao-acao" :class="`botao-acao--${variante}`">
    <img v-if="icone" :src="icone" alt="" />
    <slot />
  </RouterLink>
  <button
    v-else
    :type="tipo"
    class="botao-acao"
    :class="`botao-acao--${variante}`"
    :disabled="desabilitado"
  >
    <img v-if="icone" :src="icone" alt="" />
    <slot />
  </button>
</template>

<style scoped>
.botao-acao {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 11px 20px;
  border: none;
  border-radius: 10px;
  font: inherit;
  font-size: 15px;
  font-weight: 500;
  line-height: normal;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
}

.botao-acao img {
  display: block;
  flex-shrink: 0;
}

.botao-acao--primario {
  background: var(--gradiente-primario);
  color: #fff;
}

.botao-acao--contorno {
  border: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
  color: var(--cor-texto);
}

.botao-acao--contorno-destaque {
  border: 1px solid var(--cor-destaque);
  background: var(--cor-superficie);
  color: var(--cor-texto);
}

.botao-acao--contorno:hover,
.botao-acao--contorno-destaque:hover {
  background: var(--cor-superficie-2);
}

.botao-acao--perigo {
  background: var(--cor-erro-icone);
  color: #fff;
}

.botao-acao--texto {
  background: none;
  color: var(--cor-texto);
}

.botao-acao--texto:hover {
  background: var(--cor-superficie-2);
}

.botao-acao--primario:hover,
.botao-acao--perigo:hover {
  filter: brightness(0.95);
}

.botao-acao:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

/* Primário desabilitado de OV-A04 ("Validar arquivo" sem arquivo escolhido). */
.botao-acao--primario:disabled {
  background: var(--cor-botao-desabilitado);
  opacity: 0.85;
}

/* Contorno desabilitado de OV-C06 ("Baixar documento assinado" antes da conclusão). */
.botao-acao--contorno:disabled {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-3);
  opacity: 0.85;
}
</style>
