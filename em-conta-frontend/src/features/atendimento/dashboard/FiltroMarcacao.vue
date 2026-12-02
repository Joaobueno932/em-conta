<script setup lang="ts">
import { computed, ref } from 'vue'

import seta17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

/**
 * Seletor "Instituição: Todas" / "Equipe: Todas" do Dashboard com o popover de marcação
 * (997:72532 e 1012:72621, lidos pelo MCP figma): caixas de 26 px, rótulo de 17 px e, no rodapé
 * com divisória, "Limpar filtro" sublinhado.
 */
const props = defineProps<{ rotulo: string; opcoes: string[] }>()
const marcadas = defineModel<string[]>({ required: true })
const aberto = ref(false)

const resumo = computed(() =>
  marcadas.value.length === 0 || marcadas.value.length === props.opcoes.length
    ? 'Todas'
    : marcadas.value.length === 1
      ? marcadas.value[0]
      : `${marcadas.value.length} selecionadas`,
)
</script>

<template>
  <PainelFlutuante v-model:aberto="aberto" :rotulo="rotulo" :largura="209" :espaco="10">
    <template #gatilho>
      <button
        type="button"
        class="seletor-dash"
        aria-haspopup="dialog"
        :aria-expanded="aberto"
        @click="aberto = !aberto"
      >
        {{ rotulo }}: {{ resumo }}
        <img :src="seta17" alt="" width="17" height="17" />
      </button>
    </template>
    <label v-for="o in opcoes" :key="o" class="marcacao">
      <input v-model="marcadas" type="checkbox" :value="o" />
      {{ o }}
    </label>
    <div class="rodape-popover">
      <button type="button" class="limpar" @click="marcadas = []">Limpar filtro</button>
    </div>
  </PainelFlutuante>
</template>

<style scoped>
/* Select (21:3721): 14/12 px de respiro, raio 10, texto de 14 px Medium. */
.seletor-dash {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px 8px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
}

.marcacao {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 17px;
  font-weight: 400;
  cursor: pointer;
}

.marcacao input {
  width: 26px;
  height: 26px;
  margin: 0;
  accent-color: var(--cor-destaque);
}

.rodape-popover {
  padding-top: 10px;
  border-top: 1px solid var(--cor-borda);
}

.limpar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
}
</style>
