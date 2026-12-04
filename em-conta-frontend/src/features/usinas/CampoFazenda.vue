<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, onBeforeUnmount, ref, useId, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { ApiError } from '@/shared/api/http-client'
import fechar17 from '@/shared/assets/figma/remover-17-texto2.svg'

import { chavesUsinas, type InstituicaoReferencia, listarFazendas } from './usinas-api'

export interface FazendaSelecionada {
  id: number
  codigo: string
  nome: string
  /** Instituição da fazenda, que a usina herda. */
  instituicao?: InstituicaoReferencia | null
}

/**
 * "Fazenda (opcional)" do cadastro de usina (OV-U06 e UI-02): no protótipo é um "Input" simples
 * (rótulo de 14 px Medium, caixa de 11 × 14 px). Aqui ele busca as fazendas cadastradas enquanto se
 * digita e mostra as opções abaixo da caixa (combobox); a escolhida aparece como "FZD-0001 · Nome" e
 * pode ser removida. Digitar de novo desfaz a escolha.
 */
const selecionada = defineModel<FazendaSelecionada | null>({ required: true })
defineProps<{ erro?: string }>()

const http = useHttpClient()
const id = useId()
const texto = ref('')
const busca = ref('')
const aberta = ref(false)
const ativa = ref(-1)
let espera: ReturnType<typeof setTimeout> | undefined

const rotuloDe = (f: FazendaSelecionada) => `${f.codigo} · ${f.nome}`
// Digitar desfaz a escolha sem apagar o que foi digitado; as outras trocas reescrevem o texto.
let digitando = false
watch(
  selecionada,
  (f) => {
    if (!digitando) texto.value = f ? rotuloDe(f) : ''
    digitando = false
  },
  { immediate: true },
)

const resultados = useQuery({
  queryKey: computed(() => [...chavesUsinas.fazendas, 'campo', busca.value]),
  queryFn: () => listarFazendas(http, busca.value, 0, 8),
  enabled: aberta,
  placeholderData: keepPreviousData,
})
const opcoes = computed(() => resultados.data.value?.itens ?? [])
const semPermissao = computed(
  () => resultados.error.value instanceof ApiError && resultados.error.value.status === 403,
)

function aoDigitar() {
  if (selecionada.value) {
    digitando = true
    selecionada.value = null
  }
  aberta.value = true
  ativa.value = -1
  clearTimeout(espera)
  espera = setTimeout(() => (busca.value = texto.value.trim()), 250)
}

function escolher(f: FazendaSelecionada) {
  selecionada.value = { id: f.id, codigo: f.codigo, nome: f.nome, instituicao: f.instituicao }
  aberta.value = false
}

function mover(passo: number) {
  if (!aberta.value) aberta.value = true
  if (!opcoes.value.length) return
  ativa.value = (ativa.value + passo + opcoes.value.length) % opcoes.value.length
}

function confirmar() {
  const f = opcoes.value[ativa.value]
  if (aberta.value && f) escolher(f)
}

function fecharDepois() {
  // Deixa o clique numa opção terminar antes de fechar a lista.
  setTimeout(() => (aberta.value = false), 120)
}

onBeforeUnmount(() => clearTimeout(espera))
</script>

<template>
  <div class="campo-fazenda" :class="{ 'com-erro': erro }">
    <label :for="id" class="rotulo">Fazenda (opcional)</label>
    <span class="caixa">
      <input
        :id="id"
        v-model="texto"
        type="text"
        role="combobox"
        maxlength="100"
        autocomplete="off"
        aria-autocomplete="list"
        :aria-expanded="aberta"
        :aria-controls="`${id}-opcoes`"
        :aria-activedescendant="ativa >= 0 ? `${id}-opcao-${ativa}` : undefined"
        :aria-invalid="erro ? 'true' : undefined"
        @input="aoDigitar"
        @focus="aberta = !selecionada"
        @blur="fecharDepois"
        @keydown.down.prevent="mover(1)"
        @keydown.up.prevent="mover(-1)"
        @keydown.enter.prevent="confirmar"
        @keydown.esc="aberta = false"
      />
      <button
        v-if="selecionada"
        type="button"
        class="remover"
        :aria-label="`Remover fazenda ${selecionada.nome}`"
        @click="selecionada = null"
      >
        <img :src="fechar17" alt="" />
      </button>
    </span>
    <ul v-show="aberta" :id="`${id}-opcoes`" role="listbox" class="opcoes" aria-label="Fazendas">
      <li
        v-for="(f, i) in opcoes"
        :id="`${id}-opcao-${i}`"
        :key="f.id"
        role="option"
        :aria-selected="i === ativa"
        @mousedown.prevent="escolher(f)"
      >
        {{ f.codigo }} · {{ f.nome }}
        <span v-if="f.cidade || f.uf" class="local">{{
          [f.cidade, f.uf].filter(Boolean).join('/')
        }}</span>
      </li>
      <li v-if="resultados.isError.value" class="aviso" role="presentation">
        {{
          semPermissao
            ? 'Você não tem permissão para consultar fazendas.'
            : 'Não foi possível buscar as fazendas.'
        }}
      </li>
      <li v-else-if="resultados.data.value && !opcoes.length" class="aviso" role="presentation">
        {{ busca ? `Nenhuma fazenda encontrada para “${busca}”.` : 'Nenhuma fazenda cadastrada.' }}
      </li>
    </ul>
    <p v-if="erro" class="erro">{{ erro }}</p>
  </div>
</template>

<style scoped>
.campo-fazenda {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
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

.caixa:focus-within {
  padding: 10.5px 13.5px;
  border: 1.5px solid var(--cor-destaque);
  box-shadow: 0 0 0 3px rgb(127 207 149 / 70%);
}

.com-erro .caixa {
  border-color: var(--cor-erro-icone);
}

input {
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

.remover {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.remover img {
  display: block;
}

.opcoes {
  position: absolute;
  z-index: 30;
  top: calc(100% + 4px);
  right: 0;
  left: 0;
  max-height: 240px;
  margin: 0;
  padding: 6px;
  overflow-y: auto;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-overlay);
  list-style: none;
}

.opcoes li {
  padding: 9px 12px;
  border-radius: 6px;
  font-size: 14px;
  cursor: pointer;
}

.opcoes li[aria-selected='true'],
.opcoes li[role='option']:hover {
  background: var(--cor-superficie-2);
}

.opcoes .aviso {
  color: var(--cor-texto-2);
  cursor: default;
}

.local {
  margin-left: 8px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.erro {
  margin: 0;
  color: var(--cor-erro-icone);
  font-size: 12px;
}
</style>
