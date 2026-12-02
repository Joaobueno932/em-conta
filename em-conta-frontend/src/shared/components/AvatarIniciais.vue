<script setup lang="ts">
import { computed } from 'vue'

/**
 * Avatar de iniciais da equipe ("Avatar" de AD-01, lido pelo MCP figma): círculo verde-claro com as
 * iniciais em verde-escuro Medium. `30` é o das listas de responsáveis (borda branca de 2 px e texto
 * de 10,2 px, encavalado 6 px no grupo); `25` é o do selo "Vendedor responsável" (texto de 8,5 px,
 * sem borda). O nome completo fica no `title` e no rótulo acessível.
 */
const props = withDefaults(defineProps<{ nome: string; tamanho?: 25 | 30 }>(), { tamanho: 30 })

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
  border-radius: 50%;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
  line-height: normal;
}

.avatar-iniciais--30 {
  width: 30px;
  height: 30px;
  border: 2px solid var(--cor-superficie);
  font-size: 10.2px;
}

.avatar-iniciais--25 {
  width: 25px;
  height: 25px;
  font-size: 8.5px;
}
</style>
