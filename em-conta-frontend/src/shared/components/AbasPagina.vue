<script setup lang="ts" generic="T extends string">
/**
 * Abas de seção das páginas de detalhe ("Tab" do protótipo, lido pelo MCP figma em AD-01 e AD-20):
 * 6 px de respiro em cima e 12 nas laterais, texto de 15 px e o traço de 3 px 8 px abaixo; a ativa
 * em verde SemiBold. As abas ficam a 2 px umas das outras sobre a linha cinza do grupo. Setas
 * esquerda e direita trocam de aba, como no padrão de tablist.
 */
const ativa = defineModel<T>({ required: true })
const props = defineProps<{ abas: { id: T; rotulo: string }[]; rotulo: string }>()

function mover(evento: KeyboardEvent, passo: number) {
  const i = props.abas.findIndex((a) => a.id === ativa.value)
  const proxima = props.abas[(i + passo + props.abas.length) % props.abas.length]
  if (!proxima) return
  ativa.value = proxima.id
  const lista = (evento.currentTarget as HTMLElement).parentElement
  void Promise.resolve().then(() =>
    lista?.querySelector<HTMLElement>(`[data-aba="${proxima.id}"]`)?.focus(),
  )
}
</script>

<template>
  <div class="abas-pagina" role="tablist" :aria-label="rotulo">
    <button
      v-for="aba in abas"
      :id="`aba-${aba.id}`"
      :key="aba.id"
      type="button"
      role="tab"
      class="aba"
      :data-aba="aba.id"
      :aria-selected="ativa === aba.id"
      :aria-controls="`painel-${aba.id}`"
      :tabindex="ativa === aba.id ? 0 : -1"
      @click="ativa = aba.id"
      @keydown.right.prevent="mover($event, 1)"
      @keydown.left.prevent="mover($event, -1)"
    >
      {{ aba.rotulo }}
    </button>
  </div>
</template>

<style scoped>
.abas-pagina {
  display: flex;
  gap: 2px;
  border-bottom: 1px solid var(--cor-borda);
}

.aba {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  padding: 6px 12px 0;
  border: none;
  border-radius: 0;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
  white-space: nowrap;
  cursor: pointer;
}

.aba::after {
  content: '';
  align-self: stretch;
  height: 3px;
}

.aba:hover {
  color: var(--cor-destaque-forte);
}

.aba[aria-selected='true'] {
  color: var(--cor-destaque);
  font-weight: 600;
}

.aba[aria-selected='true']::after {
  background: var(--cor-destaque);
}
</style>
