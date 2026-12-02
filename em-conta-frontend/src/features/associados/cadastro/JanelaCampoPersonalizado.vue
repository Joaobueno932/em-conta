<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'

import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import LinhaInterruptor from '@/shared/components/LinhaInterruptor.vue'
import check19 from '@/shared/assets/figma/check-19-branco.svg'

import {
  salvarCampo,
  TIPOS_CAMPO,
  type CampoPersonalizado,
  type TipoCampo,
} from './cadastro-demo.mock'

/**
 * "Novo Campo Personalizado" e "Editar campo personalizado" (875:73431 e 875:81761, lidos pelo MCP
 * figma): janela de 645 px com o subtítulo de 13 px, nome do campo (obrigatório), tipo, descrição
 * opcional e a chave "Campo obrigatório". O catálogo é demonstrativo (cadastro-demo.mock.ts).
 */
const props = defineProps<{ aberta: boolean; campo?: CampoPersonalizado | null }>()
const emit = defineEmits<{ fechar: []; salvo: [nome: string] }>()

const dados = reactive({
  nome: '',
  tipo: 'Texto curto' as TipoCampo,
  descricao: '',
  obrigatorio: false,
})
const tentou = ref(false)

watch(
  () => props.aberta,
  (aberta) => {
    if (!aberta) return
    tentou.value = false
    Object.assign(dados, {
      nome: props.campo?.nome ?? '',
      tipo: props.campo?.tipo ?? 'Texto curto',
      descricao: props.campo?.descricao ?? '',
      obrigatorio: props.campo?.obrigatorio ?? false,
    })
  },
  { immediate: true },
)

const erroNome = computed(() =>
  tentou.value && !dados.nome.trim() ? 'Informe o nome do campo.' : null,
)

function salvar() {
  tentou.value = true
  if (!dados.nome.trim()) return
  salvarCampo({ ...dados, nome: dados.nome.trim() }, props.campo?.id)
  emit('salvo', dados.nome.trim())
}
</script>

<template>
  <JanelaFigma
    :aberta
    :titulo="campo ? 'Editar Campo Personalizado' : 'Novo Campo Personalizado'"
    subtitulo="Defina uma informação adicional que poderá ser utilizada no cadastro dos associados."
    :largura="645"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEntrada
      v-model="dados.nome"
      rotulo="Nome do campo"
      obrigatorio
      placeholder="Ex.: Número do Contrato"
      :erro="erroNome"
    />
    <CampoEscolhaFiltro
      v-model="dados.tipo"
      rotulo="Tipo do campo"
      :opcoes="TIPOS_CAMPO.map((t) => ({ valor: t, rotulo: t }))"
      formulario
    />
    <CampoEntrada
      v-model="dados.descricao"
      rotulo="Descrição do campo (Opcional)"
      placeholder="Explique para que serve esse campo..."
    />
    <LinhaInterruptor v-model="dados.obrigatorio" rotulo="Campo obrigatório" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="check19" @click="salvar">Salvar Campo</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.espaco {
  flex: 1 0 0;
}
</style>
