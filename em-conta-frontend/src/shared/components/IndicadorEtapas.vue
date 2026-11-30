<script setup lang="ts">
import checkEtapa from '@/shared/assets/figma/check-etapa-17-branco.svg'
import checkEtapaGrande from '@/shared/assets/figma/check-etapa-19-branco.svg'

/**
 * Indicador de etapas dos assistentes ("Etapas" de Novo contrato, lido pelo MCP figma): círculos de
 * 27,36 px ligados por conectores de 2 px. Concluída: verde com o check; atual: verde com o número;
 * futura: cinza com o número. O conector que sai de uma etapa concluída fica verde. `grande` é a
 * versão de Gerar cobrança (GC-01): círculos de 30,4 px, check de 19,2 px, 12,8 px e 12 px entre
 * as etapas.
 */
defineProps<{ etapas: string[]; atual: number; grande?: boolean }>()
</script>

<template>
  <nav class="indicador-etapas" :class="{ grande }" aria-label="Etapas">
    <ol>
      <template v-for="(rotulo, i) in etapas" :key="rotulo">
        <li
          class="etapa"
          :class="{ concluida: i + 1 < atual, atual: i + 1 === atual }"
          :aria-current="i + 1 === atual ? 'step' : undefined"
        >
          <span class="circulo">
            <img v-if="i + 1 < atual" :src="grande ? checkEtapaGrande : checkEtapa" alt="" />
            <template v-else>{{ i + 1 }}</template>
          </span>
          {{ rotulo }}
          <span v-if="i + 1 < atual" class="visualmente-oculto">(concluída)</span>
        </li>
        <li
          v-if="i < etapas.length - 1"
          class="conector"
          :class="{ feito: i + 1 < atual }"
          aria-hidden="true"
        />
      </template>
    </ol>
  </nav>
</template>

<style scoped>
.indicador-etapas {
  padding: 14px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
}

ol {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.etapa {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 10.08px;
  font-size: 11.52px;
  font-weight: 600;
  line-height: normal;
  white-space: nowrap;
}

.circulo {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 27.36px;
  height: 27.36px;
  border-radius: 13.68px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.etapa.concluida .circulo,
.etapa.atual .circulo {
  background: var(--cor-destaque);
  color: #fff;
}

.circulo img {
  display: block;
}

.conector {
  flex: 1 0 0;
  min-width: 1px;
  height: 2px;
  background: var(--cor-borda);
}

.conector.feito {
  background: var(--cor-destaque);
}

.grande ol {
  gap: 12px;
}

.grande .etapa {
  gap: 11.2px;
  font-size: 12.8px;
}

.grande .circulo {
  width: 30.4px;
  height: 30.4px;
  border-radius: 15.2px;
}
</style>
