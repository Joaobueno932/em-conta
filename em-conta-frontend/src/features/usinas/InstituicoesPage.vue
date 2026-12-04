<script setup lang="ts">
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import IconeTraco from '@/shared/components/IconeTraco.vue'
import PaginacaoLista from '@/shared/components/PaginacaoLista.vue'

import {
  alterarSituacaoInstituicao,
  cadastrarInstituicao,
  chavesUsinas,
  listarInstituicoes,
  MENSAGEM_ERRO_INSTITUICAO,
  obterInstituicao,
  renomearInstituicao,
  type InstituicaoResumo,
  type SituacaoInstituicoes,
} from './usinas-api'

/**
 * Instituições (investidores) das fazendas e das usinas sem fazenda. Sem frame no Figma: segue o
 * padrão da lista de fazendas. Cadastro e renomeação na própria lista; inativar só é aceito sem
 * fazenda nem usina ligada (409 INSTITUICAO_EM_USO), e a inativa continua com o nome nas telas.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()

const termo = ref('')
const busca = ref('')
const situacao = ref<SituacaoInstituicoes>('ATIVAS')
const pagina = ref(0)

const lista = useQuery({
  queryKey: computed(() => [
    ...chavesUsinas.instituicoes,
    'pagina',
    busca.value,
    situacao.value,
    pagina.value,
  ]),
  queryFn: () =>
    listarInstituicoes(http, {
      busca: busca.value,
      situacao: situacao.value,
      pagina: pagina.value,
      tamanho: 20,
    }),
  placeholderData: keepPreviousData,
})
const podeCadastrar = computed(() => temPermissao(sessao.value, 'instituicoes:cadastrar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'instituicoes:editar'))
const podeAlterarSituacao = computed(() =>
  temPermissao(sessao.value, 'instituicoes:alterar-situacao'),
)

const mensagem = ref('')
async function atualizar(texto: string) {
  mensagem.value = texto
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: chavesUsinas.instituicoes }),
    queryClient.invalidateQueries({ queryKey: chavesUsinas.fazendas }),
    queryClient.invalidateQueries({ queryKey: chavesUsinas.listas }),
  ])
}

// Nova instituição.
const novoNome = ref('')
const cadastrar = useMutation({
  mutationFn: () => cadastrarInstituicao(http, novoNome.value.trim()),
  onSuccess: async (i) => {
    novoNome.value = ''
    await atualizar(`Instituição ${i.nome} (${i.codigo}) cadastrada.`)
  },
})
const erroCadastro = computed(() => {
  const erro = cadastrar.error.value
  return erro ? (camposDoErro(erro).nome ?? describeApiError(erro)) : ''
})

// Renomear: a versão vem do detalhe, lido na hora de salvar.
const editandoId = ref<number | null>(null)
const nomeEditado = ref('')
function editar(i: InstituicaoResumo) {
  editandoId.value = i.id
  nomeEditado.value = i.nome
  renomear.reset()
}
const renomear = useMutation({
  mutationFn: async (id: number) => {
    const atual = await obterInstituicao(http, id)
    return renomearInstituicao(http, id, nomeEditado.value.trim(), atual.versao)
  },
  onSuccess: async (i) => {
    editandoId.value = null
    await atualizar(`Instituição renomeada para ${i.nome}.`)
  },
})
const erroRenomear = computed(() => {
  const erro = renomear.error.value
  return erro ? (camposDoErro(erro).nome ?? describeApiError(erro)) : ''
})

// Inativar / reativar.
const situacaoMutacao = useMutation({
  mutationFn: async ({ id, ativa }: { id: number; ativa: boolean }) => {
    const atual = await obterInstituicao(http, id)
    return alterarSituacaoInstituicao(http, id, ativa, atual.versao)
  },
  onSuccess: (i) =>
    atualizar(i.ativa ? `Instituição ${i.nome} reativada.` : `Instituição ${i.nome} inativada.`),
})
const erroSituacao = computed(() => {
  const erro = situacaoMutacao.error.value
  if (!erro) return ''
  const codigo = codigoDoErro(erro)
  return (codigo && MENSAGEM_ERRO_INSTITUICAO[codigo]) || describeApiError(erro)
})
function alternar(i: InstituicaoResumo) {
  mensagem.value = ''
  situacaoMutacao.mutate({ id: i.id, ativa: !i.ativa })
}
</script>

<template>
  <main class="pagina-modulo">
    <CabecalhoPagina
      titulo="Instituições"
      subtitulo="Investidores das fazendas. As usinas herdam a instituição da fazenda; usina sem fazenda tem a própria."
    >
      <template #trilha>
        <nav aria-label="Trilha" class="trilha">
          <RouterLink :to="{ name: 'usinas' }">Usinas</RouterLink>
          <span aria-hidden="true">›</span>
          <span aria-current="page">Instituições</span>
        </nav>
      </template>
    </CabecalhoPagina>
    <AlertaMensagem v-if="mensagem" tipo="sucesso">{{ mensagem }}</AlertaMensagem>
    <AlertaMensagem v-if="erroSituacao" tipo="erro">{{ erroSituacao }}</AlertaMensagem>

    <form
      v-if="podeCadastrar"
      class="painel nova"
      novalidate
      @submit.prevent="novoNome.trim() && !cadastrar.isPending.value && cadastrar.mutate()"
    >
      <div class="campo">
        <label for="instituicao-nova">Nova instituição</label>
        <input
          id="instituicao-nova"
          v-model="novoNome"
          maxlength="150"
          autocomplete="off"
          :aria-invalid="erroCadastro ? 'true' : undefined"
          :aria-describedby="erroCadastro ? 'instituicao-nova-erro' : undefined"
        />
        <p v-if="erroCadastro" id="instituicao-nova-erro" class="ajuda ajuda--erro">
          {{ erroCadastro }}
        </p>
      </div>
      <button
        type="submit"
        class="botao-primario"
        :disabled="!novoNome.trim() || cadastrar.isPending.value"
      >
        <IconeTraco nome="mais-circulo" :tamanho="18" />
        {{ cadastrar.isPending.value ? 'Cadastrando…' : 'Cadastrar' }}
      </button>
    </form>

    <section class="painel lista">
      <form
        class="barra-lista"
        role="search"
        @submit.prevent="
          () => {
            busca = termo.trim()
            pagina = 0
          }
        "
      >
        <div class="busca-lista">
          <label for="busca-instituicoes" class="visualmente-oculto">Buscar instituições</label>
          <IconeTraco nome="busca" :tamanho="18" />
          <input
            id="busca-instituicoes"
            v-model="termo"
            type="search"
            maxlength="100"
            placeholder="Buscar por nome ou identificador (INS-0001)…"
          />
        </div>
        <button type="submit" class="botao-contorno">Buscar</button>
        <label for="situacao-instituicoes" class="visualmente-oculto">Situação</label>
        <select id="situacao-instituicoes" v-model="situacao" @change="pagina = 0">
          <option value="ATIVAS">Ativas</option>
          <option value="INATIVAS">Inativas</option>
          <option value="TODAS">Todas</option>
        </select>
      </form>
      <p v-if="lista.isPending.value" role="status">Carregando instituições…</p>
      <div v-else-if="lista.isError.value">
        <AlertaMensagem tipo="erro">{{ describeApiError(lista.error.value) }}</AlertaMensagem>
        <button type="button" class="botao-contorno" @click="lista.refetch()">
          Tentar novamente
        </button>
      </div>
      <template v-else-if="lista.data.value">
        <div v-if="lista.data.value.totalItens === 0" class="estado-vazio" role="status">
          <span class="estado-vazio__icone"><IconeTraco nome="busca" :tamanho="24" /></span>
          <strong>{{
            busca ? 'Nenhuma instituição encontrada.' : 'Nenhuma instituição nesta situação.'
          }}</strong>
        </div>
        <table v-else class="tabela-dados">
          <thead>
            <tr>
              <th scope="col">Instituição</th>
              <th scope="col">Identificador</th>
              <th scope="col">Situação</th>
              <th scope="col">Fazendas</th>
              <th scope="col">Usinas</th>
              <th v-if="podeEditar || podeAlterarSituacao" scope="col">
                <span class="visualmente-oculto">Ações</span>
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="i in lista.data.value.itens" :key="i.id">
              <td>
                <form
                  v-if="editandoId === i.id"
                  class="renomear"
                  novalidate
                  @submit.prevent="nomeEditado.trim() && renomear.mutate(i.id)"
                >
                  <label :for="`renomear-${i.id}`" class="visualmente-oculto">
                    Novo nome de {{ i.nome }}
                  </label>
                  <input
                    :id="`renomear-${i.id}`"
                    v-model="nomeEditado"
                    maxlength="150"
                    autocomplete="off"
                    :aria-invalid="erroRenomear ? 'true' : undefined"
                  />
                  <button type="submit" class="botao-primario" :disabled="renomear.isPending.value">
                    Salvar
                  </button>
                  <button type="button" class="botao-contorno" @click="editandoId = null">
                    Cancelar
                  </button>
                  <p v-if="erroRenomear" class="ajuda ajuda--erro">{{ erroRenomear }}</p>
                </form>
                <strong v-else>{{ i.nome }}</strong>
              </td>
              <td>{{ i.codigo }}</td>
              <td>{{ i.ativa ? 'Ativa' : 'Inativa' }}</td>
              <td>{{ i.fazendas }}</td>
              <td>{{ i.usinas }}</td>
              <td v-if="podeEditar || podeAlterarSituacao" class="acoes">
                <button
                  v-if="podeEditar && editandoId !== i.id"
                  type="button"
                  class="link"
                  @click="editar(i)"
                >
                  Renomear<span class="visualmente-oculto"> {{ i.nome }}</span>
                </button>
                <button
                  v-if="podeAlterarSituacao"
                  type="button"
                  class="link"
                  :disabled="situacaoMutacao.isPending.value"
                  @click="alternar(i)"
                >
                  {{ i.ativa ? 'Inativar' : 'Reativar'
                  }}<span class="visualmente-oculto"> {{ i.nome }}</span>
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <PaginacaoLista
          v-if="lista.data.value.totalPaginas > 1"
          :pagina="pagina"
          :total-paginas="lista.data.value.totalPaginas"
          :total-itens="lista.data.value.totalItens"
          :itens-na-pagina="lista.data.value.itens.length"
          :tamanho="20"
          rotulo="instituições"
          @ir="pagina = $event"
        />
      </template>
    </section>
  </main>
</template>

<style scoped>
.lista,
.nova {
  padding: 16px 18px;
}

.nova {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.nova .campo {
  flex: 1 0 0;
}

.trilha {
  margin-bottom: 4px;
}

.renomear {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.acoes {
  display: flex;
  gap: 16px;
  justify-content: flex-end;
}
</style>
