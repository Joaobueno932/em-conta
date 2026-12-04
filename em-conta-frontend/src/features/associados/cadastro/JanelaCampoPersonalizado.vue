<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import LinhaInterruptor from '@/shared/components/LinhaInterruptor.vue'
import check19 from '@/shared/assets/figma/check-19-branco.svg'

import {
  chavesCadastro,
  criarCampo,
  editarCampo,
  opcoesDe,
  ROTULO_TIPO_CAMPO,
  type CampoPersonalizado,
  type TipoCampo,
} from './cadastro-api'

/**
 * "Novo Campo Personalizado" e "Editar campo personalizado" (875:73431 e 875:81761, lidos pelo MCP
 * figma): janela de 645 px com o subtítulo de 13 px, nome do campo (obrigatório), tipo, descrição
 * opcional e a chave "Campo obrigatório". Grava no catálogo da API; o tipo só muda enquanto nenhum
 * associado tem valor no campo.
 */
const props = defineProps<{ aberta: boolean; campo?: CampoPersonalizado | null }>()
const emit = defineEmits<{ fechar: []; salvo: [nome: string] }>()

const http = useHttpClient()
const queryClient = useQueryClient()

const dados = reactive({
  nome: '',
  tipo: 'TEXTO_CURTO' as TipoCampo,
  descricao: '',
  obrigatorio: false,
})
const tentou = ref(false)

const salvar = useMutation({
  mutationFn: () => {
    const corpo = {
      nome: dados.nome.trim(),
      tipo: dados.tipo,
      descricao: dados.descricao.trim() || undefined,
      obrigatorio: dados.obrigatorio,
    }
    return props.campo
      ? editarCampo(http, props.campo.id, { ...corpo, versao: props.campo.versao })
      : criarCampo(http, corpo)
  },
  onSuccess: async (campo) => {
    await queryClient.invalidateQueries({ queryKey: chavesCadastro.campos })
    emit('salvo', campo.nome)
  },
})

watch(
  () => props.aberta,
  (aberta) => {
    if (!aberta) return
    tentou.value = false
    salvar.reset()
    Object.assign(dados, {
      nome: props.campo?.nome ?? '',
      tipo: props.campo?.tipo ?? 'TEXTO_CURTO',
      descricao: props.campo?.descricao ?? '',
      obrigatorio: props.campo?.obrigatorio ?? false,
    })
  },
  { immediate: true },
)

const errosServidor = computed(() => camposDoErro(salvar.error.value))
const erroNome = computed(() =>
  tentou.value && !dados.nome.trim()
    ? 'Informe o nome do campo.'
    : (errosServidor.value.nome ?? null),
)
const erroGeral = computed(() => {
  if (!salvar.isError.value) return ''
  if (codigoDoErro(salvar.error.value) === 'CAMPO_COM_VALORES') {
    return 'O tipo não pode mudar: já há associados com valor neste campo.'
  }
  return errosServidor.value.nome ? '' : describeApiError(salvar.error.value)
})

function enviar() {
  tentou.value = true
  if (!dados.nome.trim() || salvar.isPending.value) return
  salvar.mutate()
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
    <AvisoCaixa v-if="erroGeral" tom="erro">{{ erroGeral }}</AvisoCaixa>
    <CampoEntrada
      v-model="dados.nome"
      rotulo="Nome do campo"
      obrigatorio
      :maximo="60"
      placeholder="Ex.: Número do Contrato"
      :erro="erroNome"
    />
    <CampoEscolhaFiltro
      v-model="dados.tipo"
      rotulo="Tipo do campo"
      :opcoes="opcoesDe(ROTULO_TIPO_CAMPO)"
      formulario
    />
    <CampoEntrada
      v-model="dados.descricao"
      rotulo="Descrição do campo (Opcional)"
      :maximo="200"
      placeholder="Explique para que serve esse campo..."
    />
    <LinhaInterruptor v-model="dados.obrigatorio" rotulo="Campo obrigatório" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="check19"
        :desabilitado="salvar.isPending.value"
        @click="enviar"
      >
        Salvar Campo
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.espaco {
  flex: 1 0 0;
}
</style>
