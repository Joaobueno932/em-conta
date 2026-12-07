<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'

import { listarAssociados } from '../associados-api'
import { listarEquipe } from '../cadastro/cadastro-api'
import { CATEGORIAS } from './categoria'
import { abrirPendencia, chavesPendencias, type CategoriaPendencia } from './pendencias-api'

/**
 * Abertura manual de pendência (M7, `pendencias:tratar`): associado, categoria, descrição e, se
 * quiser, o responsável, que é avisado no sino. As pendências automáticas não passam por aqui.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const http = useHttpClient()
const queryClient = useQueryClient()

const dados = reactive({ associado: '', categoria: '', descricao: '', responsavel: '' })
watch(aberta, (v) => {
  if (!v) return
  Object.assign(dados, { associado: '', categoria: '', descricao: '', responsavel: '' })
  salvar.reset()
})
const associados = useQuery({
  queryKey: ['pendencias', 'opcoes', 'associados'],
  queryFn: () =>
    listarAssociados(http, { busca: '', tipo: '', ordenacao: 'NOME', pagina: 0, tamanho: 100 }),
  enabled: aberta,
})
const equipe = useQuery({
  queryKey: ['pendencias', 'opcoes', 'equipe'],
  queryFn: () => listarEquipe(http),
  enabled: aberta,
})
const opcoesAssociado = computed(() => [
  { valor: '', rotulo: 'Escolha o associado' },
  ...(associados.data.value?.itens ?? []).map((a) => ({ valor: String(a.id), rotulo: a.nome })),
])
const opcoesCategoria = [
  { valor: '', rotulo: 'Escolha a categoria' },
  ...(Object.keys(CATEGORIAS) as CategoriaPendencia[]).map((c) => ({
    valor: c,
    rotulo: CATEGORIAS[c].rotulo,
  })),
]
const opcoesResponsavel = computed(() => [
  { valor: '', rotulo: 'Sem responsável' },
  ...(equipe.data.value ?? []).map((u) => ({ valor: String(u.id), rotulo: u.nome })),
])

const salvar = useMutation({
  mutationFn: () =>
    abrirPendencia(http, {
      associadoId: Number(dados.associado),
      categoria: dados.categoria as CategoriaPendencia,
      descricao: dados.descricao.trim(),
      responsavelId: dados.responsavel ? Number(dados.responsavel) : undefined,
    }),
  onSuccess: (r) => {
    void queryClient.invalidateQueries({ queryKey: chavesPendencias.todas })
    aberta.value = false
    avisar('Pendência aberta', `${r.pendencia.associado} · ${r.pendencia.descricao}`)
  },
})
const erros = computed(() => camposDoErro(salvar.error.value))
const pronto = computed(() => !!dados.associado && !!dados.categoria && !!dados.descricao.trim())
</script>

<template>
  <JanelaFigma :aberta="aberta" titulo="Abrir pendência" :largura="560" @fechar="aberta = false">
    <AvisoCaixa v-if="salvar.isError.value && !Object.keys(erros).length" tom="erro" suave>
      {{ describeApiError(salvar.error.value) }}
    </AvisoCaixa>
    <CampoEscolhaFiltro
      v-model="dados.associado"
      rotulo="Associado"
      :opcoes="opcoesAssociado"
      formulario
      obrigatorio
    />
    <CampoEscolhaFiltro
      v-model="dados.categoria"
      rotulo="Categoria"
      :opcoes="opcoesCategoria"
      formulario
      obrigatorio
    />
    <CampoEntrada
      v-model="dados.descricao"
      rotulo="Descrição"
      obrigatorio
      :maximo="300"
      :erro="erros.descricao"
    />
    <CampoEscolhaFiltro
      v-model="dados.responsavel"
      rotulo="Responsável"
      :opcoes="opcoesResponsavel"
      formulario
    />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :desabilitado="!pronto || salvar.isPending.value"
        @click="salvar.mutate()"
      >
        Abrir pendência
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.espaco {
  flex: 1 0 0;
}
</style>
