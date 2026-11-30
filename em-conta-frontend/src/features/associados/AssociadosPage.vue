<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoIconeTabela from '@/shared/components/BotaoIconeTabela.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import IconeTraco from '@/shared/components/IconeTraco.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoLista from '@/shared/components/PaginacaoLista.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import baixar24 from '@/shared/assets/figma/baixar-24-texto.svg'
import upload20 from '@/shared/assets/figma/upload-20-texto.svg'

import {
  chaves,
  formatarData,
  listarAssociados,
  ROTULO_TIPO,
  TAMANHOS_PAGINA,
  type FiltroAssociados,
  type TipoPessoa,
} from './associados-api'
import JanelaImportacao from './importacao/JanelaImportacao.vue'
import MenuAssociado from './MenuAssociado.vue'

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

/**
 * Listagem (prancha "👥 Associados — Visão geral e listagem", quadros 2 a 12) com os overlays
 * OV-A01 a OV-A10 lidos pelo MCP figma: popover de filtros com a dica, menu da linha, importação e
 * exportação. O filtro vive na URL (`?busca=&tipo=&pagina=`): ao abrir um associado e voltar, a
 * listagem reaparece na mesma página e com os mesmos filtros. Usina, situação do cliente,
 * pendências e responsável não existem no cadastro: não ganham colunas, e os grupos do popover
 * aparecem desabilitados. Importar e exportar são demonstrativos (docs/lacunas-backend.md).
 */
function filtroDaUrl(query: LocationQuery): FiltroAssociados {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tipo = texto(query.tipo)
  const tamanho = inteiro(query.tamanho, 20)
  return {
    busca: texto(query.busca).slice(0, 100),
    tipo: tipo === 'PF' || tipo === 'PJ' ? tipo : '',
    ordenacao: texto(query.ordenacao) === 'CADASTRO_RECENTE' ? 'CADASTRO_RECENTE' : 'NOME',
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS_PAGINA as readonly number[]).includes(tamanho) ? tamanho : 20,
  }
}

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (valor) => (busca.value = valor),
)

function aplicar(mudancas: Partial<FiltroAssociados>) {
  const novo = { ...filtro.value, pagina: 0, ...mudancas }
  void router.push({
    query: {
      ...(novo.busca ? { busca: novo.busca } : {}),
      ...(novo.tipo ? { tipo: novo.tipo } : {}),
      ...(novo.ordenacao !== 'NOME' ? { ordenacao: novo.ordenacao } : {}),
      ...(novo.pagina ? { pagina: String(novo.pagina) } : {}),
      ...(novo.tamanho !== 20 ? { tamanho: String(novo.tamanho) } : {}),
    },
  })
}

const lista = useQuery({
  queryKey: computed(() => chaves.lista(filtro.value)),
  queryFn: () => listarAssociados(http, filtro.value),
  placeholderData: keepPreviousData,
})

const podeCadastrar = computed(() => temPermissao(sessao.value, 'associados:cadastrar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'associados:editar'))
const temFiltro = computed(() => !!(filtro.value.busca || filtro.value.tipo))

// Popover de filtros (OV-A01). Só o tipo de pessoa existe no backend; os demais grupos ficam
// desabilitados, em "Todas"/"Todos", até a API ter situação, responsável e pendências.
const TIPOS = [
  { valor: 'TODOS', rotulo: 'Todos' },
  { valor: 'PF', rotulo: 'PF' },
  { valor: 'PJ', rotulo: 'PJ' },
]
const SITUACOES = ['Todas', 'Ativo', 'Aguardando ativação', 'Em contratação', 'Inativo'].map(
  (rotulo) => ({ valor: rotulo, rotulo }),
)
const PENDENCIAS = ['Todas', 'Com pendências', 'Sem pendências'].map((rotulo) => ({
  valor: rotulo,
  rotulo,
}))
const RESPONSAVEIS = [{ valor: '', rotulo: 'Todos' }]

const filtrosAbertos = ref(false)
const tipoRascunho = ref<TipoPessoa | ''>('')
const tipoMarcado = computed({
  get: () => tipoRascunho.value || 'TODOS',
  set: (valor: string) => (tipoRascunho.value = valor === 'PF' || valor === 'PJ' ? valor : ''),
})
const abrirFiltros = () => (tipoRascunho.value = filtro.value.tipo)
const aplicarFiltros = () => aplicar({ tipo: tipoRascunho.value })
const limparFiltros = () => aplicar({ busca: '', tipo: '' })
const filtrosAtivos = computed(() =>
  filtro.value.tipo ? [{ chave: 'tipo', rotulo: `Tipo: ${filtro.value.tipo}` }] : [],
)

// Menu da linha (OV-A03), importação (OV-A04 a OV-A08) e exportação (OV-A09, OV-A10).
const menuAberto = ref<number | null>(null)
const importarAberta = ref(false)
const exportarAberta = ref(false)
const escopo = ref('todos')
const todos = useQuery({
  queryKey: computed(() =>
    chaves.lista({ busca: '', tipo: '', ordenacao: 'NOME', pagina: 0, tamanho: 20 }),
  ),
  queryFn: () =>
    listarAssociados(http, { busca: '', tipo: '', ordenacao: 'NOME', pagina: 0, tamanho: 20 }),
  enabled: exportarAberta,
})
const registros = (n: number | undefined) =>
  n === undefined ? '… registros' : `${n} ${n === 1 ? 'registro' : 'registros'}`
const escoposExportacao = computed(() => [
  {
    valor: 'todos',
    titulo: 'Todos os associados',
    descricao: registros(todos.data.value?.totalItens),
  },
  {
    valor: 'atuais',
    titulo: 'Resultados da busca e dos filtros atuais',
    descricao: temFiltro.value
      ? registros(lista.data.value?.totalItens)
      : 'Sem busca ou filtro aplicado',
    desabilitado: !temFiltro.value,
  },
])
function abrirExportacao() {
  escopo.value = 'todos'
  exportarAberta.value = true
}
function mensagemPronta(formato: 'csv' | 'xlsx') {
  const n = escopo.value === 'atuais' ? lista.data.value?.totalItens : todos.data.value?.totalItens
  const hoje = new Date()
  const dia = [hoje.getDate(), hoje.getMonth() + 1]
    .map((v) => String(v).padStart(2, '0'))
    .concat(String(hoje.getFullYear()))
    .join('-')
  return `Arquivo “associados-${dia}.${formato}” gerado com ${registros(n ?? 0)}. Download demonstrativo — nenhum arquivo real é baixado no protótipo.`
}

// "Associado" no cabeçalho alterna entre nome (A–Z) e cadastro mais recente.
function alternarOrdenacao() {
  aplicar({ ordenacao: filtro.value.ordenacao === 'NOME' ? 'CADASTRO_RECENTE' : 'NOME' })
}
</script>

<template>
  <main class="pagina-modulo">
    <CabecalhoPagina
      titulo="Todos os associados"
      subtitulo="Consulte e gerencie os cadastros dos clientes da Em Conta."
    >
      <template #acoes>
        <RouterLink v-if="podeCadastrar" class="botao-primario" :to="{ name: 'associado-novo' }">
          <IconeTraco nome="mais-circulo" :tamanho="18" />
          Novo associado
        </RouterLink>
      </template>
    </CabecalhoPagina>

    <section class="painel lista" aria-labelledby="titulo-lista">
      <h2 id="titulo-lista" class="titulo-lista">
        Associados cadastrados
        <span v-if="lista.data.value" class="total">
          {{ lista.data.value.totalItens }}
          {{
            !temFiltro ? 'no total' : lista.data.value.totalItens === 1 ? 'resultado' : 'resultados'
          }}
        </span>
      </h2>

      <div class="barra-lista">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar associados"
          placeholder="Buscar por nome, razão social ou CPF/CNPJ…"
          :largura="1110"
          @buscar="aplicar({ busca: $event })"
        />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de associados"
          :largura="320"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por tipo, situação, responsável e pendências"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro v-model="tipoMarcado" rotulo="Tipo de pessoa" :opcoes="TIPOS" />
          <ChipsFiltro
            model-value="Todas"
            rotulo="Situação do cliente"
            :opcoes="SITUACOES"
            desabilitado
          />
          <CampoEscolhaFiltro
            model-value=""
            rotulo="Responsável"
            :opcoes="RESPONSAVEIS"
            desabilitado
          />
          <ChipsFiltro
            model-value="Todas"
            rotulo="Pendências cadastrais"
            :opcoes="PENDENCIAS"
            desabilitado
          />
        </PopoverFiltros>
        <BotaoIconeTabela
          v-if="podeCadastrar"
          :icone="upload20"
          rotulo="Importar associados"
          @click="importarAberta = true"
        />
        <BotaoIconeTabela :icone="baixar24" rotulo="Exportar associados" @click="abrirExportacao" />
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="aplicar({ tipo: '' })"
        @limpar="limparFiltros"
      />

      <div v-if="lista.isPending.value" role="status">
        <span class="visualmente-oculto">Carregando associados…</span>
        <table class="tabela-dados" aria-hidden="true">
          <tbody>
            <tr v-for="n in 8" :key="n">
              <td v-for="m in 6" :key="m"><span class="esqueleto" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else-if="lista.isError.value" class="estado-vazio estado-vazio--erro">
        <span class="estado-vazio__icone"><IconeTraco nome="alerta" :tamanho="24" /></span>
        <strong>Não foi possível carregar os associados</strong>
        <AlertaMensagem tipo="erro">{{ describeApiError(lista.error.value) }}</AlertaMensagem>
        <button type="button" class="botao-contorno" @click="lista.refetch()">
          Tentar novamente
        </button>
      </div>
      <template v-else-if="lista.data.value">
        <div v-if="lista.data.value.totalItens === 0" class="estado-vazio" role="status">
          <span class="estado-vazio__icone"><IconeTraco nome="busca" :tamanho="24" /></span>
          <template v-if="temFiltro">
            <strong>Nenhum associado encontrado</strong>
            <p>Nenhum associado corresponde à busca ou aos filtros informados.</p>
            <button type="button" class="botao-contorno" @click="limparFiltros">
              Limpar filtros
            </button>
          </template>
          <template v-else>
            <strong>Nenhum associado cadastrado ainda</strong>
            <p>Os cadastros aparecem aqui assim que forem criados.</p>
          </template>
        </div>
        <div v-else class="tabela-rolavel">
          <table class="tabela-dados">
            <thead>
              <tr>
                <th scope="col" :aria-sort="filtro.ordenacao === 'NOME' ? 'ascending' : undefined">
                  <button type="button" class="ordenar" @click="alternarOrdenacao">
                    Associado
                    <IconeTraco
                      :nome="filtro.ordenacao === 'NOME' ? 'seta-abaixo' : 'seta-acima'"
                      :tamanho="12"
                    />
                    <span class="visualmente-oculto">
                      {{
                        filtro.ordenacao === 'NOME'
                          ? '(ordenar por cadastro mais recente)'
                          : '(ordenar por nome)'
                      }}
                    </span>
                  </button>
                </th>
                <th scope="col">Tipo</th>
                <th scope="col">CPF/CNPJ</th>
                <th scope="col">UCs</th>
                <th
                  scope="col"
                  :aria-sort="filtro.ordenacao === 'CADASTRO_RECENTE' ? 'descending' : undefined"
                >
                  Cadastrado em
                </th>
                <th scope="col" class="col-acoes"><span class="visualmente-oculto">Ações</span></th>
              </tr>
            </thead>
            <tbody :aria-busy="lista.isFetching.value">
              <tr v-for="associado in lista.data.value.itens" :key="associado.id">
                <td>
                  <RouterLink :to="{ name: 'associado', params: { id: associado.id } }">
                    {{ associado.nome }}
                  </RouterLink>
                  <span v-if="associado.nomeFantasia" class="fantasia">
                    {{ associado.nomeFantasia }}
                  </span>
                </td>
                <td class="texto-secundario" :title="ROTULO_TIPO[associado.tipo]">
                  {{ associado.tipo }}
                </td>
                <td class="texto-secundario">{{ associado.documentoMascarado }}</td>
                <td>{{ associado.quantidadeUcs }}</td>
                <td class="texto-secundario">{{ formatarData(associado.criadoEm) }}</td>
                <td class="col-acoes">
                  <MenuAssociado
                    :associado
                    :pode-editar="podeEditar"
                    :aberto="menuAberto === associado.id"
                    @update:aberto="menuAberto = $event ? associado.id : null"
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <PaginacaoLista
          v-if="lista.data.value.totalItens > 0"
          :pagina="filtro.pagina"
          :total-paginas="lista.data.value.totalPaginas"
          :total-itens="lista.data.value.totalItens"
          :itens-na-pagina="lista.data.value.itens.length"
          :tamanho="filtro.tamanho"
          :tamanhos="TAMANHOS_PAGINA"
          rotulo="associados"
          @ir="aplicar({ pagina: $event })"
          @tamanho="aplicar({ tamanho: $event })"
        />
      </template>
    </section>

    <JanelaImportacao v-model:aberta="importarAberta" />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar associados"
      :escopos="escoposExportacao"
      rotulo-escopo="Registros"
      :largura="520"
      :espaco="14"
      :pronta="mensagemPronta"
    />
  </main>
</template>

<style scoped>
.lista {
  padding: 22px 20px 20px;
}

.titulo-lista {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin: 0 0 12px;
  font-size: 18px;
  font-weight: 600;
}

.total {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.barra-lista {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.col-acoes {
  width: 40px;
  text-align: right;
}

.tabela-dados tbody td {
  height: 37px;
}

.tabela-dados td a {
  font-weight: 500;
}

.fantasia {
  display: block;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.texto-secundario {
  color: var(--cor-texto-2);
}

button.ordenar {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: none;
  color: inherit;
  font: inherit;
}

.estado-vazio :deep(.alerta) {
  margin: 0 0 8px;
}
</style>
