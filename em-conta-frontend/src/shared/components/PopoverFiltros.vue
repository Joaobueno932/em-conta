<script setup lang="ts">
import BotaoAcao from './BotaoAcao.vue'
import BotaoFiltroTabela from './BotaoFiltroTabela.vue'
import PainelFlutuante from './PainelFlutuante.vue'

/**
 * Botão de filtros com o popover "Filtros" (OV-P01, OV-H01, lidos pelo MCP figma): seções no
 * corpo e, no rodapé com borda acima, "Limpar filtros" (13 px Medium sublinhado) e "Aplicar
 * filtros". Quem usa guarda o rascunho: `abrir` avisa para copiar os filtros atuais, `aplicar` e
 * `limpar` os gravam. `titulo` troca o "Filtros" do cabeçalho ("Filtros de UCs" de OV-D13).
 */
withDefaults(
  defineProps<{
    rotulo: string
    largura: number
    contagem: number
    dica?: string
    titulo?: string
  }>(),
  { titulo: 'Filtros' },
)
const aberto = defineModel<boolean>('aberto', { required: true })
const emit = defineEmits<{ abrir: []; aplicar: []; limpar: [] }>()

function alternar() {
  if (!aberto.value) emit('abrir')
  aberto.value = !aberto.value
}

function concluir(evento: 'aplicar' | 'limpar', fechar: () => void) {
  if (evento === 'aplicar') emit('aplicar')
  else emit('limpar')
  fechar()
}
</script>

<template>
  <PainelFlutuante v-model:aberto="aberto" :rotulo="rotulo" :titulo fechavel :largura>
    <template #gatilho>
      <BotaoFiltroTabela :contagem :aberto :dica @click="alternar" />
    </template>
    <template #default="{ fechar }">
      <slot />
      <footer class="rodape">
        <button type="button" class="limpar" @click="concluir('limpar', fechar)">
          Limpar filtros
        </button>
        <BotaoAcao variante="primario" @click="concluir('aplicar', fechar)">
          Aplicar filtros
        </BotaoAcao>
      </footer>
    </template>
  </PainelFlutuante>
</template>

<style scoped>
.rodape {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--cor-borda);
}

.limpar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto-2);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  cursor: pointer;
}
</style>
