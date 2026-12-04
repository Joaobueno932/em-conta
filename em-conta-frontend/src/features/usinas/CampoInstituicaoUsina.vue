<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useHttpClient } from '@/app/injection'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'

import type { FazendaSelecionada } from './CampoFazenda.vue'
import {
  chavesUsinas,
  type InstituicaoReferencia,
  listarInstituicoes,
  nomeInstituicao,
} from './usinas-api'

/**
 * "Instituição / investidor" do cadastro de usina. Com fazenda escolhida, mostra a instituição dela
 * só para leitura (a usina a herda); sem fazenda, é a escolha obrigatória entre as instituições
 * ativas. A atual, se inativa, continua entre as opções para não ser trocada sem querer. O valor é o
 * id em texto ('' = nenhuma), como nos demais campos de escolha.
 */
const modelo = defineModel<string>({ required: true })
const props = defineProps<{
  fazenda: FazendaSelecionada | null
  atual?: InstituicaoReferencia | null
  erro?: string | null
}>()

const http = useHttpClient()
const ativas = useQuery({
  queryKey: [...chavesUsinas.instituicoes, 'ativas'],
  queryFn: () => listarInstituicoes(http, { situacao: 'ATIVAS', tamanho: 100 }),
  enabled: computed(() => !props.fazenda),
})

const opcoes = computed(() => {
  const lista = (ativas.data.value?.itens ?? []).map((i) => ({
    valor: String(i.id),
    rotulo: i.nome,
  }))
  const atual = props.atual
  if (atual && !lista.some((o) => o.valor === String(atual.id)))
    lista.unshift({ valor: String(atual.id), rotulo: nomeInstituicao(atual) })
  return lista
})
</script>

<template>
  <CampoEntrada
    v-if="fazenda"
    :model-value="nomeInstituicao(fazenda.instituicao)"
    rotulo="Instituição / investidor"
    somente-leitura
    ajuda="Definida pela fazenda."
  />
  <div v-else class="campo-instituicao">
    <CampoEscolhaFiltro
      v-model="modelo"
      rotulo="Instituição / investidor"
      :opcoes
      placeholder="Selecione"
      obrigatorio
      entrada
    />
    <p v-if="erro" class="erro">{{ erro }}</p>
  </div>
</template>

<style scoped>
.campo-instituicao {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.erro {
  margin: 0;
  color: var(--cor-erro-icone);
  font-size: 12px;
}
</style>
