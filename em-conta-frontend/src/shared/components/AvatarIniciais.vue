<script setup lang="ts">
import { computed } from 'vue'

/**
 * Avatar de iniciais da equipe ("Avatar" do protótipo, lido pelo MCP figma): círculo verde-claro com
 * as iniciais em verde-escuro Medium. `30` é o das listas de responsáveis de AD-01 (borda branca de
 * 2 px, texto de 10,2 px, encavalado 6 px no grupo); `25`, o do selo "Vendedor responsável" (8,5 px,
 * sem borda); `38`, o do formulário de associado (borda de 2 px, 12,92 px); `40`, o da lista de
 * usuários das janelas de equipe (13,6 px); `50`, o dos selecionados nessas janelas (17 px). O nome
 * completo fica no `title` e no rótulo acessível.
 */
const props = withDefaults(defineProps<{ nome: string; tamanho?: 25 | 30 | 38 | 40 | 50 }>(), {
  tamanho: 30,
})

const iniciais = computed(() => {
  const partes = props.nome.trim().split(/\s+/).filter(Boolean)
  const primeira = partes[0]?.[0] ?? ''
  const ultima = partes.length > 1 ? (partes[partes.length - 1]?.[0] ?? '') : ''
  return `${primeira}${ultima}`.toUpperCase()
})
</script>

<template>
  <span
    class="avatar-iniciais"
    :class="`avatar-iniciais--${tamanho}`"
    role="img"
    :aria-label="nome"
    :title="nome"
  >
    {{ iniciais }}
  </span>
</template>

<style scoped>
.avatar-iniciais {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  border-radius: 50%;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
  line-height: normal;
}

.avatar-iniciais--25 {
  width: 25px;
  height: 25px;
  font-size: 8.5px;
}

.avatar-iniciais--30 {
  width: 30px;
  height: 30px;
  border: 2px solid var(--cor-superficie);
  font-size: 10.2px;
}

.avatar-iniciais--38 {
  width: 38px;
  height: 38px;
  border: 2px solid var(--cor-superficie);
  font-size: 12.92px;
}

.avatar-iniciais--40 {
  width: 40px;
  height: 40px;
  font-size: 13.6px;
}

.avatar-iniciais--50 {
  width: 50px;
  height: 50px;
  font-size: 17px;
}
</style>
