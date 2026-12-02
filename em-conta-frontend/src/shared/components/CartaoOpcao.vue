<script setup lang="ts">
import radio from '@/shared/assets/figma/radio-18.svg'
import radioMarcado from '@/shared/assets/figma/radio-18-marcado.svg'

/**
 * Opção de escolha única em cartão ("RadioCard" do protótipo, lido pelo MCP figma): linha inteira
 * clicável, rádio de 18 px, título de 15 px e descrição de 12 px. A selecionada ganha fundo verde-
 * claro e título verde. O <input type="radio"> fica por baixo, para teclado e leitor de tela.
 * `desabilitado` é a opção a 55% de opacidade de OV-C09 ("Sem busca ou filtro aplicado").
 */
const modelo = defineModel<string>({ required: true })
defineProps<{
  valor: string
  nome: string
  titulo: string
  descricao?: string
  desabilitado?: boolean
}>()
</script>

<template>
  <label class="cartao-opcao" :class="{ selecionado: modelo === valor, desabilitado }">
    <input
      v-model="modelo"
      type="radio"
      :name="nome"
      :value="valor"
      :disabled="desabilitado"
      class="visualmente-oculto"
    />
    <img :src="modelo === valor ? radioMarcado : radio" alt="" />
    <span class="textos">
      <span class="titulo">{{ titulo }}</span>
      <span v-if="descricao" class="descricao">{{ descricao }}</span>
    </span>
  </label>
</template>

<style scoped>
.cartao-opcao {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  font-size: inherit;
  font-weight: inherit;
  line-height: normal;
  cursor: pointer;
}

.cartao-opcao.desabilitado {
  opacity: 0.55;
  cursor: default;
}

.cartao-opcao.selecionado {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
}

.cartao-opcao:has(input:focus-visible) {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.cartao-opcao img {
  display: block;
  flex-shrink: 0;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.titulo {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
}

.selecionado .titulo {
  color: var(--cor-destaque-forte);
}

.descricao {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}
</style>
