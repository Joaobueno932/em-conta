<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { useAlteracoesPendentes } from '@/shared/components/use-alteracoes-pendentes'
import { avisar } from '@/shared/components/use-avisos'

import { chaves, editarAssociado, obterAssociado } from './associados-api'
import { chavesCadastro, listarCampos } from './cadastro/cadastro-api'
import {
  complementoDoFormulario,
  dadosDoAssociado,
  dadosVazios,
  errosNosCampos,
  salvarUsinaDoCadastro,
  sincronizarContatos,
  validar,
  type DadosCadastro,
} from './cadastro/dados-cadastro'
import FormularioAssociado from './cadastro/FormularioAssociado.vue'
import { complementoDo, ROTULO_SITUACAO } from './detalhe/associado-demo.mock'

/**
 * Editar cadastro (ED-01, lido pelo MCP figma): o mesmo formulário de Novo associado, preenchido,
 * com tipo e documento travados. Nome, complemento cadastral, equipe, tags e campos personalizados
 * vão para PUT /associados/{id} (com a versão; o nome fantasia da API é mantido como está), os
 * contatos principal e do financeiro são criados, alterados ou removidos um a um e só a usina do
 * vínculo inicial fica no complemento demonstrativo. Ao salvar, volta para a página do associado
 * com o aviso de AD-06.
 */
const props = defineProps<{ id: string }>()
const id = computed(() => Number(props.id))

const http = useHttpClient()
const router = useRouter()
const queryClient = useQueryClient()
const campos = useQuery({ queryKey: chavesCadastro.campos, queryFn: () => listarCampos(http) })

const ficha = useQuery({
  queryKey: computed(() => chaves.ficha(id.value)),
  queryFn: () => obterAssociado(http, id.value),
})

const dados = ref<DadosCadastro>(dadosVazios())
const versao = ref<number | null>(null)
const original = ref('')
const errosLocais = ref<Record<string, string>>({})

/** Só na primeira carga ou em recarga pedida: buscas em segundo plano não apagam a digitação. */
function carregar() {
  const a = ficha.data.value
  if (!a || versao.value !== null) return
  dados.value = dadosDoAssociado(a)
  versao.value = a.versao
  original.value = JSON.stringify(dados.value)
}
watch(() => ficha.data.value, carregar, { immediate: true })

const salvo = ref(false)
const alterado = computed(
  () => !salvo.value && versao.value !== null && JSON.stringify(dados.value) !== original.value,
)
useAlteracoesPendentes(alterado)

// Quem já está na equipe: o formulário mostra o nome mesmo de quem saiu da equipe ativa.
const pessoas = computed(() => {
  const a = ficha.data.value
  return a ? [...(a.vendedor ? [a.vendedor] : []), ...a.responsaveis, ...a.compartilhadoCom] : []
})

const complemento = computed(() =>
  ficha.data.value ? complementoDo(ficha.data.value.id, ficha.data.value.nome) : null,
)
const situacao = computed(() => {
  const c = complemento.value
  return {
    cliente: c?.situacao ? ROTULO_SITUACAO[c.situacao] : '—',
    ativacao: c?.datas.ativacao || '—',
    captacao: c?.datas.captacao || '—',
    assinatura: c?.datas.assinatura || '—',
  }
})

const salvar = useMutation({
  mutationFn: async () => {
    const atual = ficha.data.value
    if (!atual) return
    // O PUT substitui tudo: vai sempre com o formulário inteiro (o nome fantasia é mantido).
    const associado = await editarAssociado(http, id.value, {
      versao: versao.value as number,
      nome: dados.value.nome.trim(),
      ...(atual.nomeFantasia ? { nomeFantasia: atual.nomeFantasia } : {}),
      ...complementoDoFormulario(dados.value, campos.data.value ?? []),
    })
    // Uma falha nos contatos depois daqui não pode virar conflito de versão na nova tentativa.
    versao.value = associado.versao
    queryClient.setQueryData(chaves.ficha(id.value), associado)
    await sincronizarContatos(http, associado, dados.value)
    salvarUsinaDoCadastro(associado.id, associado.nome, dados.value)
  },
  onSuccess: async () => {
    salvo.value = true
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: chaves.ficha(id.value) }),
      queryClient.invalidateQueries({ queryKey: chaves.historico(id.value) }),
      queryClient.invalidateQueries({ queryKey: chaves.listas }),
    ])
    await router.push({ name: 'associado', params: { id: id.value } })
    avisar(
      'Cadastro atualizado',
      'As alterações foram salvas e registradas no Histórico do associado.',
    )
  },
})

const conflito = computed(() => codigoDoErro(salvar.error.value) === 'CONFLITO_CONCORRENTE')
const erros = computed(() => ({
  ...errosNosCampos(camposDoErro(salvar.error.value), []),
  ...errosLocais.value,
}))
const erroGeral = computed(() => {
  if (conflito.value) {
    return 'Este cadastro foi alterado por outra pessoa depois que você abriu a página. Nada foi salvo e seus dados digitados foram mantidos.'
  }
  if (!salvar.isError.value || Object.keys(erros.value).length) return ''
  return describeApiError(salvar.error.value)
})

function enviar() {
  if (salvar.isPending.value) return
  errosLocais.value = validar(dados.value, true, campos.data.value ?? [])
  if (Object.keys(errosLocais.value).length) {
    salvar.reset()
    return
  }
  salvar.mutate()
}

async function recarregar() {
  await ficha.refetch()
  versao.value = null
  carregar()
  salvar.reset()
}
</script>

<template>
  <main class="pagina-conteudo pagina-cadastro">
    <CabecalhoPagina
      titulo="Editar cadastro"
      :subtitulo="
        ficha.data.value
          ? `${ficha.data.value.nome} · As alterações ficam registradas no histórico.`
          : undefined
      "
      variante="cadastro"
    >
      <template #trilha>
        <TrilhaNavegacao
          :itens="[
            { rotulo: 'Associados', para: { name: 'associados-visao-geral' } },
            { rotulo: 'Todos os associados', para: { name: 'associados' } },
            {
              rotulo: ficha.data.value?.nome ?? 'Associado',
              para: { name: 'associado', params: { id } },
            },
            { rotulo: 'Editar cadastro' },
          ]"
        />
      </template>
    </CabecalhoPagina>

    <p v-if="ficha.isPending.value" role="status">Carregando associado…</p>
    <AlertaMensagem v-else-if="ficha.isError.value && versao === null" tipo="erro">
      {{ describeApiError(ficha.error.value) }}
    </AlertaMensagem>
    <FormularioAssociado
      v-else-if="ficha.data.value"
      v-model="dados"
      edicao
      :erros
      :erro-geral="erroGeral"
      :salvando="salvar.isPending.value"
      :cancelar-para="{ name: 'associado', params: { id } }"
      :situacao
      :pessoas
      @salvar="enviar"
    >
      <template v-if="conflito" #aviso>
        <button type="button" class="recarregar" @click="recarregar">
          Recarregar a versão atual (descarta o que foi digitado)
        </button>
      </template>
    </FormularioAssociado>
  </main>
</template>

<style scoped>
/* Content de ED-01: 22 / 32 / 20 px e 16 px entre o cabeçalho e o cartão. */
.pagina-cadastro {
  gap: 16px;
  padding-bottom: 20px;
}

.recarregar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-erro);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  cursor: pointer;
}
</style>
