<script setup lang="ts">
import { computed } from 'vue'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import checkCirculo20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'

import type { ComplementoAssociado } from './associado-demo.mock'

/**
 * Aba Pendências do associado (AD-04, lida pelo MCP figma): cartão "Pendências cadastrais" com o
 * título de 18 px e a contagem, a lista de documentos ("Checklist Item": relógio cinza e
 * "Pendente", ou o check verde e "Concluído"; 8 px de respiro, texto de 14 px) e o aviso de que
 * pendências não alteram situações. Documentos do complemento demonstrativo.
 */
const props = defineProps<{ complemento: ComplementoAssociado }>()

const pendentes = computed(() => props.complemento.pendencias.filter((p) => !p.concluida).length)
</script>

<template>
  <section class="cartao-aba" aria-labelledby="titulo-pendencias">
    <div class="titulo">
      <h2 id="titulo-pendencias">Pendências cadastrais</h2>
      <span class="complemento">
        {{ pendentes }} {{ pendentes === 1 ? 'documento pendente' : 'documentos pendentes' }}
      </span>
    </div>
    <ul v-if="complemento.pendencias.length" class="lista">
      <li
        v-for="p in complemento.pendencias"
        :key="p.documento"
        :class="{ pendente: !p.concluida }"
      >
        <img :src="p.concluida ? checkCirculo20 : relogio20" alt="" />
        <span class="documento">{{ p.documento }}</span>
        <span class="estado">{{ p.concluida ? 'Concluído' : 'Pendente' }}</span>
      </li>
    </ul>
    <p v-else class="vazio">Nenhum documento cadastral pendente.</p>
    <AvisoCaixa tom="info" class="aviso">
      Pendências cadastrais não alteram a situação do cliente nem dos contratos.
    </AvisoCaixa>
  </section>
</template>

<style scoped>
/* Card — Pendências cadastrais (AD-04): 18 / 16 / 20 px de respiro, 16 px entre os blocos. */
.cartao-aba {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
}

.titulo {
  display: flex;
  gap: 10px;
  align-items: center;
  line-height: normal;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 18px;
  font-weight: 600;
  line-height: normal;
}

.complemento {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.lista {
  margin: 0;
  padding: 0;
  list-style: none;
}

li {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 8px 0;
  line-height: normal;
}

li img {
  display: block;
  flex-shrink: 0;
}

.documento {
  flex: 1 0 0;
  min-width: 0;
  color: var(--cor-texto);
  font-size: 14px;
}

.estado {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.pendente .documento,
.pendente .estado {
  color: var(--cor-texto-2);
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

/* "Aviso" de AD-04: o informativo sem borda, 12 × 14 px de respiro e texto de 13 px. */
.aviso {
  border-color: transparent;
}
</style>
