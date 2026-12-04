<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, useId, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'
import check19 from '@/shared/assets/figma/check-19-branco.svg'

import CampoCidadeUf from './CampoCidadeUf.vue'
import CampoFazenda, { type FazendaSelecionada } from './CampoFazenda.vue'
import CampoInstituicaoUsina from './CampoInstituicaoUsina.vue'
import {
  cadastrarUsina,
  chavesUsinas,
  listarEquipe,
  localizacao,
  MENSAGEM_ERRO_INSTITUICAO,
  separarTags,
  type DadosUsina,
} from './usinas-api'

/**
 * "Nova usina" (OV-U06 a OV-U08, lidos pelo MCP figma): janela de 620 px com os campos em pares,
 * nome obrigatório e o aviso do identificador. Sem nome, o aviso de erro e o campo destacado
 * (OV-U07); nome parecido com o de outra usina devolve o aviso âmbar com "Voltar e revisar" e
 * "Salvar mesmo assim" (OV-U08). Ao salvar, a janela fecha e o toast confirma (UL-05). A
 * instituição vem da fazenda (só leitura); sem fazenda, é obrigatória.
 */
const aberta = defineModel<boolean>('aberta', { required: true })

const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const idFormulario = useId()

const vazio = () => ({
  nome: '',
  responsavel: '',
  fazenda: null as FazendaSelecionada | null,
  instituicao: '',
  tags: '',
  cep: '',
  cidade: '',
  uf: '',
  endereco: '',
  observacoes: '',
})
const formulario = reactive(vazio())
const tentou = ref(false)

const equipe = useQuery({
  queryKey: ['equipe'],
  queryFn: () => listarEquipe(http),
  enabled: computed(() => aberta.value && temPermissao(sessao.value, 'equipe:consultar')),
})
const RESPONSAVEIS = computed(() => [
  { valor: '', rotulo: 'Selecione' },
  ...(equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome })),
])
const faltaInstituicao = computed(() => !formulario.fazenda && !formulario.instituicao)

function dados(): DadosUsina {
  const texto = (v: string) => (v.trim() ? v.trim() : undefined)
  return {
    nome: formulario.nome.trim(),
    fazendaId: formulario.fazenda?.id,
    instituicaoId:
      !formulario.fazenda && formulario.instituicao ? Number(formulario.instituicao) : undefined,
    responsavelId: formulario.responsavel ? Number(formulario.responsavel) : undefined,
    tags: separarTags(formulario.tags),
    cep: texto(formulario.cep),
    endereco: texto(formulario.endereco),
    cidade: texto(formulario.cidade),
    uf: texto(formulario.uf),
    observacoes: texto(formulario.observacoes),
  }
}

const salvar = useMutation({
  mutationFn: (confirmarNomeRepetido: boolean) =>
    cadastrarUsina(http, dados(), confirmarNomeRepetido),
  onSuccess: async (usina) => {
    queryClient.setQueryData(chavesUsinas.usina(usina.id), usina)
    await queryClient.invalidateQueries({ queryKey: chavesUsinas.listas })
    aberta.value = false
    avisar(
      'Usina cadastrada',
      `${usina.nome} (${usina.codigo}) foi criada. Nenhuma UC vinculada ainda.`,
      { name: 'usina', params: { id: usina.id } },
    )
  },
})

watch(aberta, (valor) => {
  if (!valor) return
  Object.assign(formulario, vazio())
  tentou.value = false
  salvar.reset()
})

const codigo = computed(() => codigoDoErro(salvar.error.value))
const erros = computed(() => camposDoErro(salvar.error.value))
const erroNome = computed(() =>
  tentou.value && !formulario.nome.trim()
    ? 'Informe o nome da usina.'
    : codigo.value === 'NOME_POSSIVEL_DUPLICIDADE'
      ? undefined
      : erros.value.nome,
)
const semelhantes = computed(() => {
  const erro = salvar.error.value
  if (!(erro instanceof ApiError) || codigo.value !== 'NOME_POSSIVEL_DUPLICIDADE') return []
  const lista = erro.problem?.existentes
  return Array.isArray(lista)
    ? (lista as { id: number; codigo: string; nome: string; cidade?: string; uf?: string }[])
    : []
})
const textoSemelhantes = computed(() =>
  semelhantes.value
    .map((u) => {
      const local = localizacao(u.cidade, u.uf)
      return `${u.nome} (${u.codigo}${local === '—' ? '' : ` · ${local}`})`
    })
    .join(', '),
)
const erroInstituicao = computed(() =>
  tentou.value && faltaInstituicao.value
    ? 'Sem fazenda, informe a instituição.'
    : erros.value.instituicaoId,
)
const erroGeral = computed(() => {
  const faltando =
    (tentou.value && !formulario.nome.trim() ? 1 : 0) +
    (tentou.value && faltaInstituicao.value ? 1 : 0)
  if (faltando)
    return `Corrija ${faltando} ${faltando === 1 ? 'campo obrigatório' : 'campos obrigatórios'} para salvar.`
  if (!salvar.isError.value || semelhantes.value.length) return ''
  if (codigo.value && MENSAGEM_ERRO_INSTITUICAO[codigo.value])
    return MENSAGEM_ERRO_INSTITUICAO[codigo.value]
  const quantos = Object.keys(erros.value).length
  if (quantos)
    return `Corrija ${quantos} ${quantos === 1 ? 'campo' : 'campos'} para salvar. Os dados digitados foram mantidos.`
  return describeApiError(salvar.error.value)
})

function enviar(confirmar = false) {
  tentou.value = true
  if (!formulario.nome.trim() || faltaInstituicao.value || salvar.isPending.value) return
  salvar.mutate(confirmar)
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Nova usina"
    :largura="620"
    :espaco="12"
    :topo="110"
    @fechar="aberta = false"
  >
    <AvisoCaixa v-if="semelhantes.length" tom="alerta" suave>
      Já existe uma usina com nome semelhante: {{ textoSemelhantes }}. Confira para evitar
      duplicidade (RN-CLI-04).
      <template #acao>
        <RouterLink
          class="ver-existente"
          :to="{ name: 'usina', params: { id: semelhantes[0]!.id } }"
          target="_blank"
        >
          Ver usina existente
        </RouterLink>
      </template>
    </AvisoCaixa>
    <AvisoCaixa v-else-if="erroGeral" tom="erro" suave>{{ erroGeral }}</AvisoCaixa>

    <form :id="idFormulario" class="campos" novalidate @submit.prevent="enviar()">
      <div class="par">
        <CampoEntrada
          v-model="formulario.nome"
          rotulo="Nome da usina"
          obrigatorio
          :maximo="150"
          :erro="erroNome"
        />
        <CampoEscolhaFiltro
          v-model="formulario.responsavel"
          rotulo="Responsável interno"
          :opcoes="RESPONSAVEIS"
          formulario
        />
      </div>
      <div class="par">
        <CampoFazenda v-model="formulario.fazenda" :erro="erros.fazendaId" />
        <CampoInstituicaoUsina
          v-model="formulario.instituicao"
          :fazenda="formulario.fazenda"
          :erro="erroInstituicao"
        />
      </div>
      <CampoEntrada
        v-model="formulario.tags"
        rotulo="Tags"
        ajuda="Separe por vírgula."
        :maximo="900"
        :erro="erros.tags"
      />
      <div class="par">
        <CampoEntrada v-model="formulario.cep" rotulo="CEP" :maximo="9" :erro="erros.cep" />
        <CampoCidadeUf
          v-model:cidade="formulario.cidade"
          v-model:uf="formulario.uf"
          :erro-cidade="erros.cidade"
          :erro-uf="erros.uf"
        />
      </div>
      <CampoEntrada
        v-model="formulario.endereco"
        rotulo="Endereço"
        :maximo="255"
        :erro="erros.endereco"
      />
      <CampoEntrada
        v-model="formulario.observacoes"
        rotulo="Observações"
        :maximo="1000"
        :erro="erros.observacoes"
      />
    </form>

    <AvisoCaixa tom="info" suave>
      O identificador é gerado pelo sistema. Obrigatórios: o nome e, para usina sem fazenda, a
      instituição.
    </AvisoCaixa>

    <template #rodape>
      <span class="espaco" />
      <template v-if="semelhantes.length">
        <BotaoAcao @click="salvar.reset()">Voltar e revisar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="check19" @click="enviar(true)">
          Salvar mesmo assim
        </BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          tipo="submit"
          :form="idFormulario"
          :icone="check19"
          :desabilitado="salvar.isPending.value"
        >
          {{ salvar.isPending.value ? 'Salvando…' : 'Salvar usina' }}
        </BotaoAcao>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.campos {
  display: flex;
  flex-direction: column;
  gap: inherit;
}

.par {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  align-items: start;
}

.ver-existente {
  flex-shrink: 0;
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}

.espaco {
  flex: 1 0 0;
}
</style>
