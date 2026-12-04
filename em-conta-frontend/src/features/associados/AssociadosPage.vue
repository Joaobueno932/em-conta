<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import BotaoIconeTabela from '@/shared/components/BotaoIconeTabela.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import baixar24 from '@/shared/assets/figma/baixar-24-texto.svg'
import carregando19 from '@/shared/assets/figma/carregando-19-destaque.svg'
import maisCirculo19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import ordenar13 from '@/shared/assets/figma/ordenar-13-texto2.svg'
import upload20 from '@/shared/assets/figma/upload-20-texto.svg'

import {
  chaves,
  listarAssociados,
  ROTULO_TIPO,
  TAMANHOS_PAGINA,
  type FiltroAssociados,
  type TipoPessoa,
} from './associados-api'
import { chavesCadastro, listarEquipe } from './cadastro/cadastro-api'
import JanelaImportacao from './importacao/JanelaImportacao.vue'
import MenuAssociado from './MenuAssociado.vue'

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

/**
 * Listagem (prancha "👥 Associados — Visão geral e listagem", AS-02 a AS-12) com os overlays
 * OV-A01 a OV-A10 lidos pelo MCP figma: popover de filtros com a dica, menu da linha, importação e
 * exportação. O filtro vive na URL (`?busca=&tipo=&responsavel=&pagina=`): ao abrir um associado e
 * voltar, a listagem reaparece na mesma página e com os mesmos filtros. Tipo e responsável vêm da
 * API; usina (vínculo), situação do cliente e pendências têm coluna, como nas pranchas, mas a
 * listagem da API ainda não traz esses campos: as células mostram "—" e os grupos do popover
 * aparecem desabilitados. Importar e exportar são demonstrativos (docs/lacunas-backend.md).
 */
const PADRAO_TAMANHO = TAMANHOS_PAGINA[0]

function filtroDaUrl(query: LocationQuery): FiltroAssociados {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tipo = texto(query.tipo)
  const tamanho = inteiro(query.tamanho, PADRAO_TAMANHO)
  return {
    busca: texto(query.busca).slice(0, 100),
    tipo: tipo === 'PF' || tipo === 'PJ' ? tipo : '',
    responsavelId: inteiro(query.responsavel, 0),
    ordenacao: texto(query.ordenacao) === 'CADASTRO_RECENTE' ? 'CADASTRO_RECENTE' : 'NOME',
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS_PAGINA as readonly number[]).includes(tamanho) ? tamanho : PADRAO_TAMANHO,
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
      ...(novo.responsavelId ? { responsavel: String(novo.responsavelId) } : {}),
      ...(novo.ordenacao !== 'NOME' ? { ordenacao: novo.ordenacao } : {}),
      ...(novo.pagina ? { pagina: String(novo.pagina) } : {}),
      ...(novo.tamanho !== PADRAO_TAMANHO ? { tamanho: String(novo.tamanho) } : {}),
    },
  })
}

const lista = useQuery({
  queryKey: computed(() => chaves.lista(filtro.value)),
  queryFn: () => listarAssociados(http, filtro.value),
  placeholderData: keepPreviousData,
})
// AS-10: na troca de página ou de filtro, as linhas viram esqueleto e o rodapé fica esmaecido.
const carregando = computed(
  () => !lista.isError.value && (lista.isPending.value || lista.isPlaceholderData.value),
)
// AS-12: o cadastro recém-criado chega destacado (`?destaque=<id>`), no topo da ordem por cadastro.
const destaque = computed(() => Number(route.query.destaque) || null)
const LARGURAS_ESQUELETO = [180, 40, 130, 60, 110, 150, 120, 110]

function abrir(id: number) {
  void router.push({ name: 'associado', params: { id } })
}

const podeCadastrar = computed(() => temPermissao(sessao.value, 'associados:cadastrar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'associados:editar'))
const temFiltro = computed(
  () => !!(filtro.value.busca || filtro.value.tipo || filtro.value.responsavelId),
)

// Popover de filtros (OV-A01). Tipo de pessoa e responsável existem no backend; situação e
// pendências ficam desabilitados, em "Todas", até a API ter esses dados.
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
const equipe = useQuery({
  queryKey: chavesCadastro.equipe,
  queryFn: () => listarEquipe(http),
  enabled: computed(() => temPermissao(sessao.value, 'equipe:consultar')),
})
const responsaveis = computed(() => [
  { valor: '', rotulo: 'Todos' },
  ...(equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome })),
])
const nomeResponsavel = (id: number) =>
  equipe.data.value?.find((m) => m.id === id)?.nome ?? `Usuário #${id}`

const filtrosAbertos = ref(false)
const tipoRascunho = ref<TipoPessoa | ''>('')
const responsavelRascunho = ref('')
const tipoMarcado = computed({
  get: () => tipoRascunho.value || 'TODOS',
  set: (valor: string) => (tipoRascunho.value = valor === 'PF' || valor === 'PJ' ? valor : ''),
})
function abrirFiltros() {
  tipoRascunho.value = filtro.value.tipo
  responsavelRascunho.value = filtro.value.responsavelId ? String(filtro.value.responsavelId) : ''
}
const aplicarFiltros = () =>
  aplicar({ tipo: tipoRascunho.value, responsavelId: Number(responsavelRascunho.value) || 0 })
const limparFiltros = () => aplicar({ busca: '', tipo: '', responsavelId: 0 })
const filtrosAtivos = computed(() => [
  ...(filtro.value.tipo ? [{ chave: 'tipo', rotulo: `Tipo: ${filtro.value.tipo}` }] : []),
  ...(filtro.value.responsavelId
    ? [
        {
          chave: 'responsavel',
          rotulo: `Responsável: ${nomeResponsavel(filtro.value.responsavelId)}`,
        },
      ]
    : []),
])

// Menu da linha (OV-A03), importação (OV-A04 a OV-A08) e exportação (OV-A09, OV-A10).
const menuAberto = ref<number | null>(null)
const importarAberta = ref(false)
const exportarAberta = ref(false)
const escopo = ref('todos')
const filtroTodos: FiltroAssociados = {
  busca: '',
  tipo: '',
  ordenacao: 'NOME',
  pagina: 0,
  tamanho: PADRAO_TAMANHO,
}
const todos = useQuery({
  queryKey: chaves.lista(filtroTodos),
  queryFn: () => listarAssociados(http, filtroTodos),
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
  <main class="pagina-conteudo">
    <CabecalhoPagina
      variante="modulo"
      titulo="Todos os associados"
      subtitulo="Consulte e gerencie os cadastros dos clientes da Em Conta."
    >
      <template #acoes>
        <BotaoAcao
          v-if="podeCadastrar"
          variante="primario"
          :icone="maisCirculo19"
          :para="{ name: 'associado-novo' }"
        >
          Novo associado
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <section class="cartao-lista" aria-labelledby="titulo-lista">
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
            v-model="responsavelRascunho"
            rotulo="Responsável"
            :opcoes="responsaveis"
            :desabilitado="!equipe.data.value"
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
        @remover="
          (chave: string) => aplicar(chave === 'tipo' ? { tipo: '' } : { responsavelId: 0 })
        "
        @limpar="limparFiltros"
      />

      <div class="tabela-rolavel">
        <table class="tabela-associados">
          <colgroup>
            <col style="width: 224px" />
            <col style="width: 46px" />
            <col style="width: 150px" />
            <col style="width: 48px" />
            <col style="width: 138px" />
            <col style="width: 186px" />
            <col style="width: 260px" />
            <col style="width: 150px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col" :aria-sort="filtro.ordenacao === 'NOME' ? 'ascending' : undefined">
                <button type="button" class="ordenar" @click="alternarOrdenacao">
                  Associado
                  <img :src="ordenar13" alt="" />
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
              <th scope="col">Usina (vínculo)</th>
              <th scope="col">Situação do cliente</th>
              <th scope="col">Pendências</th>
              <th scope="col">Responsável</th>
              <th scope="col"><span class="visualmente-oculto">Ações</span></th>
            </tr>
          </thead>
          <tbody v-if="carregando" aria-hidden="true">
            <tr v-for="n in 12" :key="n" class="esqueleto-linha">
              <td colspan="9">
                <span
                  v-for="(largura, i) in LARGURAS_ESQUELETO"
                  :key="i"
                  :style="{ width: `${largura}px` }"
                />
              </td>
            </tr>
          </tbody>
          <tbody v-else-if="!lista.isError.value && lista.data.value?.totalItens">
            <tr
              v-for="associado in lista.data.value.itens"
              :key="associado.id"
              :class="{ destacada: associado.id === destaque }"
              @click="abrir(associado.id)"
            >
              <td class="nome">
                <RouterLink :to="{ name: 'associado', params: { id: associado.id } }" @click.stop>
                  {{ associado.nome }}
                </RouterLink>
              </td>
              <td class="secundario" :title="ROTULO_TIPO[associado.tipo]">
                {{ associado.tipo }}
              </td>
              <td class="secundario">{{ associado.documentoMascarado }}</td>
              <td>{{ associado.quantidadeUcs }}</td>
              <td>—</td>
              <td class="vazio-14">—</td>
              <td class="vazio-14">—</td>
              <td class="secundario">
                {{ associado.responsaveis.map((r) => r.nome).join(', ') || '—' }}
              </td>
              <td class="col-acoes" @click.stop>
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

      <p v-if="carregando" class="carregando" role="status">
        <img :src="carregando19" alt="" />
        Carregando associados…
      </p>
      <div v-else-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar os associados"
          texto="Houve uma falha na comunicação com o servidor. Seus dados não foram alterados."
          :icone="alerta33"
          tom="erro"
          acao="Tentar novamente"
          @acao="lista.refetch()"
        />
      </div>
      <div v-else-if="lista.data.value && !lista.data.value.totalItens" class="estado">
        <EstadoSemResultados
          v-if="temFiltro"
          titulo="Nenhum associado encontrado"
          :texto="
            filtro.busca
              ? `Não há resultados para “${filtro.busca}”. Confira a grafia ou busque pelo CPF/CNPJ.`
              : 'Nenhum associado corresponde aos filtros aplicados.'
          "
          :icone="mensagem33"
          :acao="filtro.busca ? 'Limpar busca' : 'Limpar filtros'"
          @acao="filtro.busca ? aplicar({ busca: '' }) : limparFiltros()"
        />
        <EstadoSemResultados
          v-else
          titulo="Nenhum associado cadastrado ainda"
          texto="Os cadastros aparecem aqui assim que forem criados."
          :icone="mensagem33"
        />
      </div>

      <PaginacaoTabela
        v-if="lista.data.value?.totalItens && !lista.isError.value"
        :class="{ esmaecida: carregando }"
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
/* Cartão "Associados cadastrados" (AS-02): 20 px nas laterais e no topo, 16 px embaixo, 12 px entre
   título, barra, cabeçalho da tabela e linhas. */
.cartao-lista {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 20px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 4px 18px rgb(20 64 31 / 6%);
}

.titulo-lista {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  line-height: normal;
}

.total {
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 400;
}

.barra-lista {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
}

.tabela-associados {
  width: 100%;
  min-width: 1240px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

/* Cabeçalho de 33 px; a borda transparente faz os 12 px até a primeira linha. */
th {
  padding: 9px 0;
  border-bottom: 12px solid transparent;
  background: var(--cor-superficie-2);
  background-clip: padding-box;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child {
  padding-left: 10px;
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

.ordenar {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: none;
  color: inherit;
  font: inherit;
  cursor: pointer;
}

.ordenar img {
  display: block;
}

td {
  padding: 8px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

td:first-child {
  padding-left: 10px;
}

tbody tr:not(.esqueleto-linha) {
  cursor: pointer;
}

tbody tr:not(.esqueleto-linha):hover td {
  background: var(--cor-fundo);
}

tr.destacada td,
tr.destacada:hover td {
  background: var(--cor-destaque-suave);
}

.nome a {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  text-decoration: none;
}

.secundario {
  color: var(--cor-texto-2);
}

.vazio-14 {
  color: var(--cor-texto-3);
  font-size: 14px;
}

td.col-acoes {
  line-height: 0;
}

/* AS-10: 12 linhas de 39 px com as barras do esqueleto. */
.esqueleto-linha td {
  padding: 14px 8px;
  line-height: 0;
}

.esqueleto-linha span {
  display: inline-block;
  height: 10px;
  margin-right: 24px;
  border-radius: 5px;
  background: var(--cor-fundo);
}

.carregando {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin: -12px 0 0;
  padding-top: 12px;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
}

.carregando img {
  display: block;
}

.esmaecida {
  opacity: 0.4;
  pointer-events: none;
}

/* AS-09 e AS-11: estado a 85 %, 60 px abaixo do cabeçalho e com 60 px até o fim do cartão. */
.estado {
  display: flex;
  justify-content: center;
  padding: 48px 0 60px;
}
</style>
