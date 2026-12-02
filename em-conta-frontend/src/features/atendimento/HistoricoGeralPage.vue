<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import IconeTraco from '@/shared/components/IconeTraco.vue'

import {
  chavesAtendimento,
  formatarData,
  historico,
  iniciais,
  nomeContato,
  type FiltrosHistorico,
} from './atendimento-api'
import {
  chavesClassificacoes,
  listarCadastro,
  rotuloItem,
  separarPorSituacao,
} from './classificacoes-api'

/**
 * Histórico geral (HG-02), aberto por "Ver opções" na tela de Atendimento: atendimentos encerrados, com
 * busca (nome, telefone ou protocolo), setor, etiqueta e período de encerramento (dias do negócio),
 * combinados e filtrados no servidor. Setor e etiqueta incluem os itens desativados depois de usados e a
 * opção "Sem setor"/"Sem etiqueta", que acha também os atendimentos de antes desses cadastros.
 */
const http = useHttpClient()
const route = useRoute()
const router = useRouter()

const daUrl = (chave: string) => (typeof route.query[chave] === 'string' ? route.query[chave] : '')
const data = (valor: string) => (/^\d{4}-\d{2}-\d{2}$/.test(valor) ? valor : '')
const item = (valor: string) => (/^(\d{1,18}|SEM)$/.test(valor) ? valor : '')
const inicial: FiltrosHistorico = {
  busca: daUrl('busca'),
  de: data(daUrl('de')),
  ate: data(daUrl('ate')),
  setor: item(daUrl('setor')),
  etiqueta: item(daUrl('etiqueta')),
}
const termo = ref(inicial.busca)
const filtros = ref(inicial)
const de = ref(inicial.de)
const ate = ref(inicial.ate)
const setor = ref(inicial.setor)
const etiqueta = ref(inicial.etiqueta)

// Opções dos filtros: o cadastro inteiro (o histórico guarda os já usados), com os ativos primeiro e os
// inativos num grupo à parte, marcados "(inativo)".
const setores = useQuery({
  queryKey: chavesClassificacoes.lista('setores', 'TODOS'),
  queryFn: () => listarCadastro(http, 'setores'),
})
const etiquetas = useQuery({
  queryKey: chavesClassificacoes.lista('etiquetas', 'TODOS'),
  queryFn: () => listarCadastro(http, 'etiquetas'),
})
const opcoesSetor = computed(() => separarPorSituacao(setores.data.value?.itens))
const opcoesEtiqueta = computed(() => separarPorSituacao(etiquetas.data.value?.itens))
const paginaDaUrl = Number(daUrl('pagina'))
const pagina = ref(
  Number.isInteger(paginaDaUrl) && paginaDaUrl > 1 && paginaDaUrl <= 100_001 ? paginaDaUrl - 1 : 0,
)

// Filtros aplicados e página ficam na URL: recarregar ou voltar do detalhe mantém a consulta.
watch([filtros, pagina], () => {
  const query: Record<string, string> = {}
  if (filtros.value.busca) query.busca = filtros.value.busca
  if (filtros.value.de) query.de = filtros.value.de
  if (filtros.value.ate) query.ate = filtros.value.ate
  if (filtros.value.setor) query.setor = filtros.value.setor
  if (filtros.value.etiqueta) query.etiqueta = filtros.value.etiqueta
  if (pagina.value > 0) query.pagina = String(pagina.value + 1)
  void router.replace({ query })
})

const lista = useQuery({
  queryKey: computed(() => chavesAtendimento.historico(filtros.value, pagina.value)),
  queryFn: () => historico(http, filtros.value, pagina.value),
  placeholderData: keepPreviousData,
})

// Página além da última (link antigo, lista que encolheu): volta à última que existe, mantendo os filtros.
watch(
  lista.data,
  (dados) => {
    if (dados && pagina.value >= dados.totalPaginas) {
      pagina.value = Math.max(0, dados.totalPaginas - 1)
    }
  },
  { immediate: true },
)

// Período invertido não vai ao servidor (que também o recusa): o aviso fica junto do campo "Até".
const periodoInvalido = computed(() => Boolean(de.value && ate.value && de.value > ate.value))
const tentouPeriodoInvalido = ref(false)

function filtrar() {
  tentouPeriodoInvalido.value = periodoInvalido.value
  if (periodoInvalido.value) return
  filtros.value = {
    busca: termo.value.trim(),
    de: de.value,
    ate: ate.value,
    setor: setor.value,
    etiqueta: etiqueta.value,
  }
  pagina.value = 0
}

const comFiltros = computed(() => Object.values(filtros.value).some(Boolean))

function limpar() {
  termo.value = ''
  de.value = ''
  ate.value = ''
  setor.value = ''
  etiqueta.value = ''
  filtrar()
}

const faixa = computed(() => {
  const dados = lista.data.value
  if (!dados || dados.itens.length === 0) return ''
  const inicio = dados.pagina * dados.tamanho + 1
  return `${inicio} – ${inicio + dados.itens.length - 1} de ${dados.totalItens}`
})

/** Até 5 números de página em volta da atual. */
const paginas = computed(() => {
  const total = lista.data.value?.totalPaginas ?? 0
  const primeira = Math.max(0, Math.min(pagina.value - 2, total - 5))
  return Array.from({ length: Math.min(5, total) }, (_, k) => primeira + k)
})
</script>

<template>
  <main class="pagina pagina--area-util">
    <header class="cabecalho">
      <RouterLink
        :to="{ name: 'atendimento' }"
        class="botao-icone sem-borda"
        aria-label="Voltar ao atendimento"
        title="Voltar ao atendimento"
      >
        <IconeTraco nome="voltar" :tamanho="22" />
      </RouterLink>
      <div>
        <h1>Histórico geral</h1>
        <p class="subtitulo">Consulte o histórico de todos os atendimentos do Em Conta.</p>
      </div>
    </header>

    <section class="cartao">
      <form class="filtros" role="search" novalidate @submit.prevent="filtrar">
        <div class="campo">
          <label for="hist-busca">Buscar contato</label>
          <span class="busca-icone">
            <IconeTraco nome="busca" :tamanho="18" />
            <input
              id="hist-busca"
              v-model="termo"
              type="search"
              maxlength="100"
              placeholder="Nome, telefone ou ID do ticket"
            />
          </span>
        </div>
        <div class="campo">
          <label for="hist-setor">Setor</label>
          <select id="hist-setor" v-model="setor">
            <option value="">Todos</option>
            <option value="SEM">Sem setor</option>
            <option v-for="s in opcoesSetor.ativos" :key="s.id" :value="String(s.id)">
              {{ s.nome }}
            </option>
            <optgroup v-if="opcoesSetor.inativos.length" label="Inativos">
              <option v-for="s in opcoesSetor.inativos" :key="s.id" :value="String(s.id)">
                {{ rotuloItem(s) }}
              </option>
            </optgroup>
          </select>
        </div>
        <div class="campo">
          <label for="hist-etiqueta">Etiquetas</label>
          <select id="hist-etiqueta" v-model="etiqueta">
            <option value="">Todas</option>
            <option value="SEM">Sem etiqueta</option>
            <option v-for="e in opcoesEtiqueta.ativos" :key="e.id" :value="String(e.id)">
              {{ e.nome }}
            </option>
            <optgroup v-if="opcoesEtiqueta.inativos.length" label="Inativos">
              <option v-for="e in opcoesEtiqueta.inativos" :key="e.id" :value="String(e.id)">
                {{ rotuloItem(e) }}
              </option>
            </optgroup>
          </select>
        </div>
        <div class="campo">
          <label for="hist-de">De</label>
          <input id="hist-de" v-model="de" type="date" :max="ate || undefined" />
        </div>
        <div class="campo">
          <label for="hist-ate">Até</label>
          <input
            id="hist-ate"
            v-model="ate"
            type="date"
            :min="de || undefined"
            :aria-invalid="tentouPeriodoInvalido && periodoInvalido ? 'true' : undefined"
            :aria-describedby="
              tentouPeriodoInvalido && periodoInvalido ? 'hist-periodo-erro' : undefined
            "
          />
        </div>
        <div class="acoes botoes">
          <button type="submit">Filtrar</button>
          <button type="button" class="secundario" @click="limpar">Limpar</button>
        </div>
        <p
          v-if="tentouPeriodoInvalido && periodoInvalido"
          id="hist-periodo-erro"
          class="erro-periodo"
          role="alert"
        >
          A data final deve ser igual ou posterior à inicial.
        </p>
      </form>

      <p v-if="lista.isPending.value" role="status">Carregando histórico…</p>
      <template v-else-if="lista.isError.value">
        <AlertaMensagem tipo="erro">{{ describeApiError(lista.error.value) }}</AlertaMensagem>
        <button type="button" class="secundario" @click="lista.refetch()">Tentar de novo</button>
      </template>
      <template v-else-if="lista.data.value">
        <p v-if="lista.data.value.totalItens === 0" class="vazio" role="status">
          {{
            comFiltros
              ? 'Nenhum resultado correspondente. Revise a busca, o setor, as etiquetas ou o período.'
              : 'Nenhum atendimento encerrado ainda.'
          }}
        </p>
        <div v-else class="tabela-rolavel" :aria-busy="lista.isFetching.value">
          <table>
            <thead>
              <tr>
                <th scope="col">Contato</th>
                <th scope="col">Atendente</th>
                <th scope="col">Encerrado por</th>
                <th scope="col">Etiquetas</th>
                <th scope="col">Data</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="a in lista.data.value.itens" :key="a.id">
                <td>
                  <span class="contato">
                    <span class="avatar" aria-hidden="true">{{
                      iniciais(nomeContato(a)).slice(0, 1)
                    }}</span>
                    <span>
                      <RouterLink
                        :to="{
                          name: 'atendimento-detalhe',
                          params: { id: a.id },
                          query: { volta: route.fullPath },
                        }"
                        >{{ nomeContato(a) }}</RouterLink
                      >
                      <span class="ajuda codigo">{{ a.codigo }}</span>
                    </span>
                  </span>
                </td>
                <td>{{ a.responsavel?.nome ?? '—' }}</td>
                <td>{{ a.encerradoPor?.nome ?? '—' }}</td>
                <td>
                  <ul v-if="a.etiquetas.length" class="etiquetas">
                    <li v-for="e in a.etiquetas" :key="e.id" class="etiqueta">
                      {{ rotuloItem(e) }}
                    </li>
                  </ul>
                  <span v-else class="ajuda">Sem etiqueta</span>
                </td>
                <td>{{ a.encerradoEm ? formatarData(a.encerradoEm) : '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <footer v-if="lista.data.value.totalItens > 0" class="rodape">
          <p class="ajuda">{{ faixa }}</p>
          <nav
            v-if="lista.data.value.totalPaginas > 1"
            class="paginacao"
            aria-label="Paginação do histórico"
          >
            <button
              type="button"
              class="botao-icone"
              aria-label="Página anterior"
              :disabled="pagina === 0"
              @click="pagina--"
            >
              <IconeTraco nome="voltar" />
            </button>
            <button
              v-for="n in paginas"
              :key="n"
              type="button"
              class="numero"
              :class="{ secundario: n !== pagina }"
              :aria-current="n === pagina ? 'page' : undefined"
              :aria-label="`Página ${n + 1}`"
              @click="pagina = n"
            >
              {{ n + 1 }}
            </button>
            <button
              type="button"
              class="botao-icone"
              aria-label="Próxima página"
              :disabled="pagina + 1 >= lista.data.value.totalPaginas"
              @click="pagina++"
            >
              <IconeTraco nome="voltar" class="girada" />
            </button>
          </nav>
        </footer>
      </template>
    </section>
  </main>
</template>

<style scoped>
.cabecalho {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
}

.cabecalho .botao-icone {
  margin-top: 0.15rem;
}

.filtros {
  display: grid;
  grid-template-columns: 2fr repeat(4, minmax(0, 1fr)) auto;
  gap: 0.75rem;
  align-items: end;
}

.filtros input,
.filtros select {
  width: 100%;
  box-sizing: border-box;
}

/* HG-02: busca com a lupa dentro do campo. */
.busca-icone {
  position: relative;
  display: flex;
  align-items: center;
}

.busca-icone .icone {
  position: absolute;
  left: 12px;
  color: var(--cor-texto-2);
  pointer-events: none;
}

.busca-icone input {
  padding-left: 38px;
}

.erro-periodo {
  grid-column: 1 / -1;
  margin: -0.5rem 0 0.75rem;
  color: var(--cor-erro);
}

.botoes {
  margin-bottom: 1rem;
}

.contato {
  display: inline-flex;
  align-items: center;
  gap: 0.6rem;
}

.avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.25rem;
  height: 2.25rem;
  border-radius: 999px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 0.8rem;
  font-weight: 600;
}

.codigo {
  display: block;
}

.etiquetas {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.vazio {
  text-align: center;
  color: var(--cor-texto-2);
  padding: 2rem 0;
}

.rodape {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.75rem;
  margin-top: 1rem;
}

.paginacao {
  display: flex;
  gap: 0.35rem;
}

button.numero {
  min-width: 2.25rem;
  padding: 0.35rem 0.5rem;
}

.girada {
  transform: rotate(180deg);
}

@media (max-width: 72rem) {
  .filtros {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 48rem) {
  .filtros {
    grid-template-columns: 1fr;
  }
}
</style>
