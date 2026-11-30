<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { normalizar } from '@/features/associados/simulacao.mock'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'
import busca31 from '@/shared/assets/figma/busca-31-destaque.svg'
import casaRaio26 from '@/shared/assets/figma/casa-raio-26-destaque.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'

import JanelaVincularUc from './JanelaVincularUc.vue'
import PainelUc from './PainelUc.vue'
import {
  chavesUsinas,
  hojeIso,
  listarVinculos,
  type SituacaoVinculo,
  type Usina,
  type VinculoUsina,
} from './usinas-api'

/**
 * Aba "Unidades consumidoras" da usina (UU-01 a UU-04 com OV-U03, OV-U09 a OV-U12 e OV-U14, lidos
 * pelo MCP figma). Os vínculos vêm da API (até 100 por situação); busca, filtros e paginação
 * correm no navegador. A tabela de 2564 px rola na horizontal; das 17 colunas, a API tem situação
 * do vínculo, número, associado, usina e concessionária — as demais (endereço, tipo, modalidade,
 * consumo, desconto, contrato, economia, fatura e saldo) ficam "—" (docs/lacunas-backend.md).
 * Clicar na linha abre o detalhe da UC (`?uc=`). A situação do vínculo (vigentes, encerrados) entra
 * no popover para não perder os encerrados, que a prancha não mostra.
 */
const props = defineProps<{ usina: Usina; vincularAoAbrir?: boolean }>()

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

const podeVincular = computed(() => temPermissao(sessao.value, 'vinculos-usina:criar'))
const podeEncerrar = computed(() => temPermissao(sessao.value, 'vinculos-usina:encerrar'))
const podeVerUcs = computed(() => temPermissao(sessao.value, 'ucs:consultar'))
const podeVerAssociado = computed(() => temPermissao(sessao.value, 'associados:consultar'))

const TAMANHOS = [10, 20, 50] as const
const situacao = ref<SituacaoVinculo>('VIGENTES')
const busca = ref('')
const buscaAplicada = ref('')
const concessionaria = ref('')
const periodo = ref<'' | '30' | '90'>('')
const pagina = ref(0)
const tamanho = ref(10)

const vinculos = useQuery({
  queryKey: computed(() => [...chavesUsinas.vinculos(props.usina.id), situacao.value, 0, 100]),
  queryFn: () => listarVinculos(http, props.usina.id, situacao.value, 0, 100),
})

function diasAtras(dias: number) {
  const d = new Date(`${hojeIso()}T12:00:00`)
  d.setDate(d.getDate() - dias)
  return d.toISOString().slice(0, 10)
}

const filtrados = computed(() => {
  const termo = normalizar(buscaAplicada.value)
  const desde = periodo.value ? diasAtras(Number(periodo.value)) : ''
  return (vinculos.data.value?.itens ?? []).filter(
    (v) =>
      (!termo ||
        normalizar(v.uc.numero).includes(termo) ||
        normalizar(v.uc.associadoNome).includes(termo)) &&
      (!concessionaria.value || v.uc.concessionariaNome === concessionaria.value) &&
      (!desde || v.inicio >= desde),
  )
})
const totalPaginas = computed(() => Math.max(1, Math.ceil(filtrados.value.length / tamanho.value)))
const visiveis = computed(() =>
  filtrados.value.slice(pagina.value * tamanho.value, (pagina.value + 1) * tamanho.value),
)
watch([buscaAplicada, concessionaria, periodo, situacao, tamanho], () => (pagina.value = 0))

// Popover de filtros (OV-U03).
const filtrosAbertos = ref(false)
const rascunho = ref({ situacao: 'VIGENTES' as string, concessionaria: '', periodo: '' })
const SITUACOES = [
  { valor: 'VIGENTES', rotulo: 'Vigentes' },
  { valor: 'ENCERRADOS', rotulo: 'Encerrados' },
  { valor: 'TODOS', rotulo: 'Todos' },
]
const PERIODOS = [
  { valor: '30', rotulo: 'Últimos 30 dias' },
  { valor: '90', rotulo: 'Últimos 90 dias' },
  { valor: 'todo', rotulo: 'Todo o período' },
]
const concessionarias = computed(() =>
  [...new Set((vinculos.data.value?.itens ?? []).map((v) => v.uc.concessionariaNome))]
    .filter(Boolean)
    .map((c) => ({ valor: c, rotulo: c })),
)
function abrirFiltros() {
  rascunho.value = {
    situacao: situacao.value,
    concessionaria: concessionaria.value,
    periodo: periodo.value || 'todo',
  }
}
function aplicarFiltros() {
  situacao.value = (rascunho.value.situacao || 'VIGENTES') as SituacaoVinculo
  concessionaria.value = rascunho.value.concessionaria
  periodo.value = rascunho.value.periodo === 'todo' ? '' : (rascunho.value.periodo as '30' | '90')
}
function limparFiltros() {
  situacao.value = 'VIGENTES'
  concessionaria.value = ''
  periodo.value = ''
  busca.value = ''
  buscaAplicada.value = ''
}
const filtrosAtivos = computed(() => [
  ...(situacao.value !== 'VIGENTES'
    ? [
        {
          chave: 'situacao',
          rotulo: `Vínculos: ${SITUACOES.find((s) => s.valor === situacao.value)?.rotulo}`,
        },
      ]
    : []),
  ...(concessionaria.value
    ? [{ chave: 'concessionaria', rotulo: `Concessionária: ${concessionaria.value}` }]
    : []),
  ...(periodo.value ? [{ chave: 'periodo', rotulo: `Desde: últimos ${periodo.value} dias` }] : []),
])
function removerFiltro(chave: string) {
  if (chave === 'situacao') situacao.value = 'VIGENTES'
  if (chave === 'concessionaria') concessionaria.value = ''
  if (chave === 'periodo') periodo.value = ''
}

// Detalhe da UC (`?uc=`), vínculo e exportação.
const ucAberta = computed<VinculoUsina | null>(() => {
  const id = Number(route.query.uc)
  return (vinculos.data.value?.itens ?? []).find((v) => v.id === id) ?? null
})
function abrirUc(v: VinculoUsina) {
  void router.replace({ query: { ...route.query, uc: String(v.id) } })
}
function fecharUc() {
  const query = { ...route.query }
  delete query.uc
  void router.replace({ query })
}

const vincularAberta = ref(props.vincularAoAbrir === true)
watch(
  () => props.vincularAoAbrir,
  (valor) => {
    if (valor) vincularAberta.value = true
  },
)
watch(vincularAberta, (valor) => {
  if (!valor && route.query.vincular) {
    const query = { ...route.query }
    delete query.vincular
    void router.replace({ query })
  }
})

const exportarAberta = ref(false)
const escopo = ref('atuais')
const ESCOPOS = [
  { valor: 'atuais', titulo: 'Resultados atuais', descricao: 'Respeita busca e filtros aplicados' },
  { valor: 'todos', titulo: 'Todos os registros autorizados', descricao: 'Sem filtros' },
]
function exportado() {
  avisar('Exportação gerada', 'Arquivo demonstrativo — nenhum arquivo real é gerado no protótipo.')
}

const CABECALHOS: [string, number][] = [
  ['Status', 160],
  ['Nº UC', 110],
  ['Associado', 200],
  ['Geradora', 140],
  ['Concessionária', 130],
  ['Novo nº UC', 110],
  ['Endereço completo', 320],
  ['Tipo', 120],
  ['Modalidade tarifária', 170],
  ['Tipo de conexão', 130],
  ['Média de consumo', 140],
  ['Desconto', 100],
  ['Início do contrato', 130],
  ['Economia total', 130],
  ['Economia do último mês', 170],
  ['Vencimento da fatura', 160],
  ['Saldo', 120],
]
const SEM_DADO = CABECALHOS.length - 5

// "Mais colunas → arraste a tabela": arrastar com o mouse rola a tabela na horizontal.
const rolagem = ref<HTMLElement | null>(null)
let arraste: { x: number; inicio: number } | null = null
function comecarArraste(evento: PointerEvent) {
  if (evento.pointerType !== 'mouse') return
  arraste = { x: evento.clientX, inicio: rolagem.value?.scrollLeft ?? 0 }
}
function arrastar(evento: PointerEvent) {
  if (arraste && rolagem.value)
    rolagem.value.scrollLeft = arraste.inicio - (evento.clientX - arraste.x)
}
const soltar = () => (arraste = null)
</script>

<template>
  <div class="aba-ucs">
    <section class="cartao" aria-label="Unidades consumidoras da usina">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar UCs da usina"
          placeholder="Buscar por número da UC ou associado…"
          :largura="480"
          @buscar="buscaAplicada = $event"
        />
        <span class="espaco" />
        <span class="dica-rolagem">Mais colunas → arraste a tabela ou use Shift + rolagem</span>
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de UCs da usina"
          :largura="340"
          :contagem="filtrosAtivos.length"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro v-model="rascunho.situacao" rotulo="Vínculos" :opcoes="SITUACOES" />
          <ChipsFiltro
            v-model="rascunho.concessionaria"
            rotulo="Concessionária"
            :opcoes="concessionarias"
          />
          <ChipsFiltro model-value="" rotulo="Cidade da UC" :opcoes="[]" desabilitado />
          <ChipsFiltro
            v-model="rascunho.periodo"
            rotulo="Vínculo cadastral desde"
            :opcoes="PERIODOS"
          />
        </PopoverFiltros>
        <BotaoAcao :icone="planilha19" @click="exportarAberta = true">Exportar</BotaoAcao>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div v-if="vinculos.isError.value" class="erro">
        <AlertaMensagem tipo="erro">{{ describeApiError(vinculos.error.value) }}</AlertaMensagem>
        <BotaoAcao @click="vinculos.refetch()">Tentar novamente</BotaoAcao>
      </div>
      <p v-else-if="vinculos.isPending.value" class="carregando" role="status">
        Carregando vínculos…
      </p>
      <div v-else-if="!vinculos.data.value?.itens.length" class="vazio">
        <EstadoSemResultados
          :titulo="
            situacao === 'VIGENTES'
              ? 'Nenhuma UC vinculada a esta usina'
              : 'Nenhum vínculo nesta situação'
          "
          texto="Vincule unidades consumidoras já cadastradas. O vínculo é cadastral e não comprova rateio."
          :icone="casaRaio26"
          :escala="0.8"
          :acao="podeVincular ? 'Vincular unidade consumidora' : undefined"
          @acao="vincularAberta = true"
        />
      </div>
      <div v-else-if="!filtrados.length" class="vazio">
        <EstadoSemResultados
          titulo="Nenhuma UC encontrada"
          :texto="
            buscaAplicada
              ? `Não há UCs com “${buscaAplicada}” no número ou no associado.`
              : 'Nenhuma UC corresponde aos filtros aplicados.'
          "
          :icone="busca31"
          :escala="0.8"
          :acao="buscaAplicada ? 'Limpar busca' : 'Limpar filtros'"
          @acao="limparFiltros"
        />
      </div>
      <template v-else>
        <div
          ref="rolagem"
          class="rolagem"
          @pointerdown="comecarArraste"
          @pointermove="arrastar"
          @pointerup="soltar"
          @pointerleave="soltar"
        >
          <table class="tabela-ucs">
            <colgroup>
              <col
                v-for="[rotulo, largura] in CABECALHOS"
                :key="rotulo"
                :style="{ width: `${largura}px` }"
              />
            </colgroup>
            <thead>
              <tr>
                <th v-for="[rotulo] in CABECALHOS" :key="rotulo" scope="col">{{ rotulo }}</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="v in visiveis"
                :key="v.id"
                tabindex="0"
                :aria-label="`UC ${v.uc.numero} — ${v.uc.associadoNome}`"
                @click="abrirUc(v)"
                @keydown.enter="abrirUc(v)"
              >
                <td>
                  <span class="status" :class="{ encerrado: !v.vigente }">
                    {{ v.vigente ? 'Vínculo cadastral' : 'Vínculo encerrado' }}
                  </span>
                </td>
                <td class="forte">{{ v.uc.numero }}</td>
                <td class="medio">{{ v.uc.associadoNome }}</td>
                <td>{{ v.usina.nome }}</td>
                <td>{{ v.uc.concessionariaNome }}</td>
                <td v-for="n in SEM_DADO" :key="n" class="sem-dado">—</td>
              </tr>
            </tbody>
          </table>
        </div>
        <PaginacaoTabela
          :pagina
          :total-paginas
          :total-itens="filtrados.length"
          :itens-na-pagina="visiveis.length"
          :tamanho
          :tamanhos="TAMANHOS"
          rotulo="UCs"
          @ir="pagina = $event"
          @tamanho="tamanho = $event"
        />
      </template>
    </section>

    <p class="nota">
      <img :src="informacao14" alt="" />
      Status = situação da UC (mesma definição da aba Unidades consumidoras do associado). Situações
      contratual e financeira ficam no cadastro do associado.
    </p>

    <PainelUc
      :vinculo="ucAberta"
      :pode-ver-ucs="podeVerUcs"
      :pode-ver-associado="podeVerAssociado"
      :pode-encerrar="podeEncerrar"
      @fechar="fecharUc"
    />
    <JanelaVincularUc v-model:aberta="vincularAberta" :usina />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar"
      :escopos="ESCOPOS"
      rotulo-escopo="Registros"
      :largura="500"
      :espaco-formato="14"
      :topo="110"
      @exportar="exportado"
    />
  </div>
</template>

<style scoped>
.aba-ucs {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.cartao {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.barra {
  display: flex;
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.dica-rolagem {
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
  white-space: nowrap;
}

.rolagem {
  overflow-x: auto;
  cursor: grab;
}

@supports not selector(::-webkit-scrollbar) {
  .rolagem {
    scrollbar-color: #c9cfca var(--cor-superficie-2);
  }
}

.rolagem::-webkit-scrollbar {
  height: 8px;
}

.rolagem::-webkit-scrollbar-track {
  border-radius: 4px;
  background: var(--cor-superficie-2);
}

.rolagem::-webkit-scrollbar-thumb {
  border-radius: 4px;
  background: #c9cfca;
}

.tabela-ucs {
  width: 2564px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

th {
  padding: 10px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child,
td:first-child {
  padding-left: 12px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

td {
  padding: 10px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  text-overflow: ellipsis;
  white-space: nowrap;
}

tbody tr {
  cursor: pointer;
}

tbody tr:hover td {
  background: var(--cor-superficie-2);
}

.forte {
  font-weight: 600;
}

.medio {
  font-weight: 500;
}

.sem-dado {
  color: var(--cor-texto-3);
}

/* Selo "Vínculo cadastral" do protótipo (UcBadge): âmbar, raio 6 px, 3 × 10 px, 12 px Medium. */
.status {
  display: inline-flex;
  padding: 3px 10px;
  border: 1px solid var(--cor-alerta);
  border-radius: 6px;
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 500;
}

.status.encerrado {
  border-color: var(--cor-borda);
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.vazio {
  padding: 40px 0;
}

.erro {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.nota {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.nota img {
  display: block;
  flex-shrink: 0;
}
</style>
