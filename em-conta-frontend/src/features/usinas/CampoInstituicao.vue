<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useHttpClient } from '@/app/injection'

import {
  chavesUsinas,
  type InstituicaoReferencia,
  listarInstituicoes,
  nomeInstituicao,
} from './usinas-api'

/**
 * Instituição (investidor) de fazenda ou de usina sem fazenda. Oferece as instituições ativas; a
 * atual, se inativa, continua na lista para não ser trocada sem querer. `herdada` mostra a
 * instituição que vem da fazenda, só para leitura.
 */
const props = withDefaults(
  defineProps<{
    id: string
    obrigatorio?: boolean
    erro?: string | null
    atual?: InstituicaoReferencia | null
    herdada?: InstituicaoReferencia | null
    somenteLeitura?: boolean
    ajuda?: string
  }>(),
  { obrigatorio: false, somenteLeitura: false },
)

const valor = defineModel<number | null>({ required: true })

const http = useHttpClient()
const ativas = useQuery({
  queryKey: [...chavesUsinas.instituicoes, 'ativas'],
  queryFn: () => listarInstituicoes(http, { situacao: 'ATIVAS', tamanho: 100 }),
  enabled: computed(() => !props.somenteLeitura),
})

const opcoes = computed(() => {
  const lista = (ativas.data.value?.itens ?? []).map((i) => ({ id: i.id, nome: i.nome }))
  const atual = props.atual
  if (atual && !lista.some((i) => i.id === atual.id))
    lista.unshift({ id: atual.id, nome: nomeInstituicao(atual) })
  return lista
})

const descricao = computed(
  () =>
    [props.erro ? `${props.id}-erro` : '', props.ajuda ? `${props.id}-ajuda` : '']
      .filter(Boolean)
      .join(' ') || undefined,
)
</script>

<template>
  <div class="campo">
    <label :for="id">
      Instituição / investidor<span
        v-if="obrigatorio && !somenteLeitura"
        class="obrigatorio"
        aria-hidden="true"
      >
        *</span
      >
    </label>
    <input
      v-if="somenteLeitura"
      :id="id"
      :value="nomeInstituicao(herdada)"
      readonly
      :aria-describedby="descricao"
    />
    <select
      v-else
      :id="id"
      v-model="valor"
      :required="obrigatorio"
      :aria-required="obrigatorio || undefined"
      :aria-invalid="erro ? 'true' : undefined"
      :aria-describedby="descricao"
    >
      <option :value="null">{{ obrigatorio ? 'Selecione…' : 'Sem instituição' }}</option>
      <option v-for="i in opcoes" :key="i.id" :value="i.id">{{ i.nome }}</option>
    </select>
    <p v-if="ajuda" :id="`${id}-ajuda`" class="ajuda">{{ ajuda }}</p>
    <p v-if="erro" :id="`${id}-erro`" class="ajuda ajuda--erro">{{ erro }}</p>
  </div>
</template>
