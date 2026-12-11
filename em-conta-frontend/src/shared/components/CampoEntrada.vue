<script setup lang="ts">
import { computed, useId } from 'vue'

import alerta18 from '@/shared/assets/figma/alerta-18-erro-campo.svg'

/**
 * Campo de texto no visual do componente "Input" do protótipo (lido pelo MCP figma nos painéis de
 * revisão): rótulo de 14 px Medium com o asterisco vermelho, caixa de 15 px com raio de 8 px e ajuda
 * de 12 px. Com foco, borda verde de 1,5 px e o halo de 3 px; com erro, borda vermelha de 1,5 px, o
 * ícone de alerta na caixa e a mensagem no lugar da ajuda. `desabilitado` apaga o campo.
 * `linhas` troca o input por um <textarea> ("Descrição" de OV-D07); `icone` vai à esquerda da caixa
 * (o cadeado dos campos preenchidos pelo sistema em NA-01, a lupa e o "+" das tags).
 * `somenteLeitura` é o documento em ED-01: cinza como o desabilitado, mas legível e focável.
 */
const modelo = defineModel<string>({ required: true })
const props = defineProps<{
  rotulo: string
  obrigatorio?: boolean
  ajuda?: string
  erro?: string | null
  tipo?: 'text' | 'tel' | 'email' | 'date' | 'datetime-local'
  /** Limites de `date` e `datetime-local`, no formato do input ("2026-12-11" ou "2026-12-11T09:30"). */
  minimo?: string
  limite?: string
  autofoco?: boolean
  maximo?: number
  placeholder?: string
  desabilitado?: boolean
  linhas?: number
  icone?: string
  somenteLeitura?: boolean
}>()
const emit = defineEmits<{ blur: [] }>()
const id = useId()
const mensagem = computed(() => props.erro || props.ajuda)
</script>

<template>
  <div
    class="campo-entrada"
    :class="{ 'com-erro': erro, desabilitado: desabilitado || somenteLeitura }"
  >
    <label :for="id" class="rotulo">
      {{ rotulo }}
      <span v-if="obrigatorio" class="obrigatorio" aria-hidden="true">*</span>
    </label>
    <span class="caixa">
      <img v-if="icone" :src="icone" alt="" />
      <textarea
        v-if="linhas"
        :id="id"
        v-model="modelo"
        :rows="linhas"
        :required="obrigatorio"
        :aria-invalid="erro ? 'true' : undefined"
        :aria-describedby="mensagem ? `${id}-ajuda` : undefined"
        :maxlength="maximo"
        :placeholder
        :disabled="desabilitado"
        @blur="emit('blur')"
      />
      <input
        v-else
        :id="id"
        v-model="modelo"
        :type="tipo ?? 'text'"
        :required="obrigatorio"
        :aria-invalid="erro ? 'true' : undefined"
        :aria-describedby="mensagem ? `${id}-ajuda` : undefined"
        :autofocus="autofoco"
        :min="minimo"
        :max="limite"
        :maxlength="maximo"
        :placeholder
        :disabled="desabilitado"
        :readonly="somenteLeitura"
        autocomplete="off"
        @blur="emit('blur')"
      />
      <img v-if="erro" :src="alerta18" alt="" />
    </span>
    <p v-if="mensagem" :id="`${id}-ajuda`" class="ajuda-campo">{{ mensagem }}</p>
  </div>
</template>

<style scoped>
.campo-entrada {
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  display: flex;
  gap: 4px;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.obrigatorio {
  color: var(--cor-erro-icone);
}

.caixa {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
}

/* A borda de 1,5 px compensa meio pixel no respiro para a caixa não mudar de altura. */
.caixa:focus-within {
  padding: 10.5px 13.5px;
  border: 1.5px solid var(--cor-destaque);
  box-shadow: 0 0 0 3px rgb(127 207 149 / 70%);
}

.com-erro .caixa,
.com-erro .caixa:focus-within {
  padding: 10.5px 13.5px;
  border: 1.5px solid var(--cor-erro-icone);
  box-shadow: none;
}

input,
textarea {
  flex: 1 0 0;
  min-width: 0;
  padding: 0;
  border: none;
  outline: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
}

textarea {
  resize: vertical;
}

input::placeholder,
textarea::placeholder {
  color: var(--cor-texto-3);
}

.desabilitado .caixa {
  background: var(--cor-superficie-2);
}

.desabilitado input,
.desabilitado textarea {
  color: var(--cor-texto-2);
  cursor: not-allowed;
}

.caixa img {
  display: block;
  flex-shrink: 0;
}

.ajuda-campo {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.com-erro .ajuda-campo {
  color: var(--cor-erro-icone);
}
</style>
