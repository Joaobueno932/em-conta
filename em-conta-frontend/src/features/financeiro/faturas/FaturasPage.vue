<script setup lang="ts">
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import calendario18 from '@/shared/assets/figma/calendario-18-texto.svg'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import fatura19 from '@/shared/assets/figma/fatura-19-branco.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import setaAbaixo17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  associadosComFatura,
  chavesFaturas,
  COMPETENCIAS,
  gerarCobrancas,
  listarFaturas,
  TAMANHOS_FATURAS,
  USINAS_FATURAS,
  type Conferencia,
  type Fatura,
  type FiltroFaturas,
  type Processamento,
} from './faturas.mock'
import JanelaImportacaoFaturas from './JanelaImportacaoFaturas.vue'
import JanelaInsercaoManual from './JanelaInsercaoManual.vue'
import MenuFatura from './MenuFatura.vue'
import SelosFatura from './SelosFatura.vue'

/**
 * Financeiro — Faturas (FA-01 a FA-08, lidos pelo MCP figma), com o popover de filtros (OF-01),
 * a dica (OF-02), o menu da linha (OF-03), a seleção em lote (FA-05) e os avisos de importação e de
 * cobrança (FA-06, FA-07). Os dados são de demonstração (faturas.mock.ts): o backend de faturas ainda
 * não existe. Busca, competência, filtros e página vivem na URL.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()

const PADRAO_COMPETENCIA = '09/2026'
const PADRAO_TAMANHO = TAMANHOS_FATURAS[0]

function filtroDaUrl(q: LocationQuery): FiltroFaturas {
  const texto = (v: unknown) => (typeof v === 'string' ? v : '')
  const lista = <T extends string>(v: unknown, validos: readonly T[]) =>
    texto(v)
      .split(',')
      .filter((x): x is T => (validos as readonly string[]).includes(x))
  const inteiro = (v: unknown, padrao: number) => {
    const n = Number(texto(v))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const competencia = texto(q.competencia)
  const tamanho = inteiro(q.tamanho, PADRAO_TAMANHO)
  return {
    busca: texto(q.busca).slice(0, 100),
    competencia:
      competencia === 'todas'
        ? ''
        : COMPETENCIAS.includes(competencia)
          ? competencia
          : PADRAO_COMPETENCIA,
    processamento: lista(
      q.processamento,
      PROCESSAMENTOS.map((p) => p.valor),
    ),
    conferencia: lista(
      q.conferencia,
      CONFERENCIAS.map((c) => c.valor),
    ),
    cobranca: lista(q.cobranca, ['COM', 'SEM'] as const),
    usina: lista(q.usina, USINAS_FATURAS),
    associado: texto(q.associado),
    pagina: inteiro(q.pagina, 0),
    tamanho: (TAMANHOS_FATURAS as readonly number[]).includes(tamanho) ? tamanho : PADRAO_TAMANHO,
  }
}

const PROCESSAMENTOS: { valor: Processamento; rotulo: string }[] = [
  { valor: 'ARQUIVO', rotulo: 'Arquivo processado' },
  { valor: 'MANUAL', rotulo: 'Inserção manual' },
  { valor: 'FALHA', rotulo: 'Falha no arquivo' },
]
const CONFERENCIAS: { valor: Conferencia; rotulo: string }[] = [
  { valor: 'CONFERIDA', rotulo: 'Conferida' },
  { valor: 'PENDENTE', rotulo: 'Pendente' },
  { valor: 'DIVERGENCIA', rotulo: 'Divergência' },
  { valor: 'UC_NAO_LOCALIZADA', rotulo: 'UC não localizada' },
]
const COBRANCAS: { valor: 'COM' | 'SEM'; rotulo: string }[] = [
  { valor: 'COM', rotulo: 'Com cobrança' },
  { valor: 'SEM', rotulo: 'Sem cobrança' },
]

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)

function consulta(f: FiltroFaturas, extra: Record<string, string> = {}) {
  const juntar = (v: string[]) => (v.length ? v.join(',') : undefined)
  const q: Record<string, string | undefined> = {
    busca: f.busca || undefined,
    competencia: f.competencia === PADRAO_COMPETENCIA ? undefined : f.competencia || 'todas',
    processamento: juntar(f.processamento),
    conferencia: juntar(f.conferencia),
    cobranca: juntar(f.cobranca),
    usina: juntar(f.usina),
    associado: f.associado || undefined,
    pagina: f.pagina ? String(f.pagina) : undefined,
    tamanho: f.tamanho !== PADRAO_TAMANHO ? String(f.tamanho) : undefined,
    ...extra,
  }
  return Object.fromEntries(Object.entries(q).filter(([, v]) => v !== undefined)) as Record<
    string,
    string
  >
}
function aplicar(mudancas: Partial<FiltroFaturas>) {
  selecionadas.value = []
  void router.push({ query: consulta({ ...filtro.value, pagina: 0, ...mudancas }) })
}

const destaque = computed(() =>
  String(route.query.destaque ?? '')
    .split(',')
    .map(Number)
    .filter(Boolean),
)
const lista = useQuery({
  queryKey: computed(() => chavesFaturas.lista(filtro.value, destaque.value)),
  queryFn: () => listarFaturas(filtro.value, destaque.value),
  placeholderData: keepPreviousData,
})
const carregando = computed(
  () => !lista.isError.value && (lista.isPending.value || lista.isPlaceholderData.value),
)
const competenciaRotulo = computed(() =>
  filtro.value.competencia ? filtro.value.competencia : 'todas as competências',
)

// OF-01: popover de filtros com rascunho; aplica tudo de uma vez.
const filtrosAbertos = ref(false)
const rascunho = ref({
  processamento: [] as Processamento[],
  conferencia: [] as Conferencia[],
  cobranca: [] as ('COM' | 'SEM')[],
  usina: [] as string[],
  associado: '',
})
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    processamento: [...f.processamento],
    conferencia: [...f.conferencia],
    cobranca: [...f.cobranca],
    usina: [...f.usina],
    associado: f.associado,
  }
}
const aplicarFiltros = () =>
  aplicar({
    ...rascunho.value,
    // FA-08: filtrar por associado mostra todas as competências dele.
    ...(rascunho.value.associado && !filtro.value.associado ? { competencia: '' } : {}),
  })
const limparFiltros = () =>
  aplicar({
    busca: '',
    processamento: [],
    conferencia: [],
    cobranca: [],
    usina: [],
    associado: '',
    competencia: PADRAO_COMPETENCIA,
  })
const associados = computed(() => [
  { valor: '', rotulo: 'Todos' },
  ...associadosComFatura().map((a) => ({ valor: a, rotulo: a })),
])

function listaEmTexto(itens: string[]) {
  if (itens.length < 2) return itens.join('')
  return `${itens.slice(0, -1).join(', ')} ou ${itens[itens.length - 1]}`
}
const rotulos = <T extends string>(valores: T[], opcoes: { valor: T; rotulo: string }[]) =>
  valores.map((v) => {
    const r = opcoes.find((o) => o.valor === v)?.rotulo ?? v
    // Minúscula no início, menos em siglas ("UC não localizada").
    return /^[A-Z]{2}/.test(r) ? r : r.charAt(0).toLowerCase() + r.slice(1)
  })
const filtrosAtivos = computed(() => {
  const f = filtro.value
  const ativos: { chave: string; rotulo: string }[] = []
  if (f.processamento.length)
    ativos.push({
      chave: 'processamento',
      rotulo: `Processamento: ${listaEmTexto(rotulos(f.processamento, PROCESSAMENTOS))}`,
    })
  if (f.conferencia.length)
    ativos.push({
      chave: 'conferencia',
      rotulo: `Conferência: ${listaEmTexto(rotulos(f.conferencia, CONFERENCIAS))}`,
    })
  if (f.cobranca.length)
    ativos.push({
      chave: 'cobranca',
      rotulo: `Cobrança: ${listaEmTexto(rotulos(f.cobranca, COBRANCAS))}`,
    })
  if (f.usina.length) ativos.push({ chave: 'usina', rotulo: `Usina: ${listaEmTexto(f.usina)}` })
  if (f.associado) {
    const ucs = [
      ...new Set(
        (lista.data.value?.itens ?? []).filter((x) => x.associado === f.associado).map((x) => x.uc),
      ),
    ]
    ativos.push({
      chave: 'associado',
      rotulo: `Associado: ${f.associado}${ucs.length === 1 ? ` · UC ${ucs[0]}` : ''}`,
    })
  }
  return ativos
})
function removerFiltro(chave: string) {
  aplicar({ [chave]: chave === 'associado' ? '' : [] } as Partial<FiltroFaturas>)
}
const temFiltro = computed(() => !!(filtro.value.busca || filtrosAtivos.value.length))

// FA-05: seleção em lote e geração das cobranças das faturas aptas.
const selecionadas = ref<number[]>([])
const itens = computed(() => lista.data.value?.itens ?? [])
const apta = (f: Fatura) => !f.cobranca && f.semCobranca === 'APTA'
const aptasSelecionadas = computed(() =>
  itens.value.filter((f) => selecionadas.value.includes(f.id) && apta(f)),
)
const todasMarcadas = computed(
  () => !!itens.value.length && itens.value.every((f) => selecionadas.value.includes(f.id)),
)
function alternarTodas() {
  selecionadas.value = todasMarcadas.value ? [] : itens.value.map((f) => f.id)
}
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`

async function gerar(ids: number[]) {
  const geradas = gerarCobrancas(ids)
  if (!geradas.length) return
  selecionadas.value = []
  await queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
  const destacadas = itens.value.filter((f) => geradas.some((g) => g.fatura === f.codigo))
  void router.replace({
    query: { ...route.query, destaque: destacadas.map((f) => f.id).join(',') },
  })
  const [primeira] = geradas
  if (geradas.length === 1 && primeira)
    avisar(`Cobrança ${primeira.cobranca} vinculada`, `Gerada a partir da ${primeira.fatura} (v1).`)
  else
    avisar(
      `${geradas.length} cobranças vinculadas`,
      `Geradas a partir das faturas conferidas (v1).`,
    )
}

function acaoDoMenu(f: Fatura, acao: 'gerar' | 'reprocessar' | 'baixar') {
  if (acao === 'gerar') void gerar([f.id])
  else if (acao === 'reprocessar') void router.push({ name: 'fatura', params: { id: f.id } })
  else
    avisar(
      'Download iniciado',
      `${f.arquivo} · demonstrativo, nenhum arquivo real é baixado.`,
      undefined,
      'info',
    )
}

const menuAberto = ref<number | null>(null)
const importarAberta = ref(false)
const manualAberta = ref(false)
const exportarAberta = ref(false)
const escopo = ref('todas')
const escoposExportacao = computed(() => [
  {
    valor: 'todas',
    titulo: 'Todas as faturas',
    descricao: plural(lista.data.value?.total ?? 0, 'registro', 'registros'),
  },
  {
    valor: 'atuais',
    titulo: 'Resultados da busca e dos filtros atuais',
    descricao: plural(lista.data.value?.totalItens ?? 0, 'registro', 'registros'),
  },
])
function exportado() {
  avisar(
    'Exportação gerada',
    'Arquivo demonstrativo — nenhum arquivo real é baixado.',
    undefined,
    'info',
  )
}

async function aposImportar(ids: number[], pendentes: number) {
  await queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
  void router.push({
    query: { ...consulta({ ...filtro.value, pagina: 0 }), destaque: ids.join(',') },
  })
  avisar(
    'Importação concluída',
    `${plural(ids.length, 'fatura importada', 'faturas importadas')} · ${pendentes} pendente de conferência.`,
  )
}

async function aposInserir(id: number, pendente: boolean) {
  await queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
  void router.push({
    query: { ...consulta({ ...filtro.value, pagina: 0 }), destaque: String(id) },
  })
  avisar(
    'Fatura registrada',
    pendente ? 'Inserção manual salva · conferência pendente.' : 'Inserção manual salva.',
  )
}

const COBRANCA_SEM: Record<string, string> = {
  APTA: 'Apta a gerar',
  SEM: 'Sem cobrança',
  A_DEFINIR: 'Valor Em Conta a definir',
}
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const LARGURAS_ESQUELETO = [180, 40, 130, 60, 110, 150, 120, 110]
</script>

<template>
  <main class="pagina-faturas">
    <CabecalhoPagina
      titulo="Faturas"
      subtitulo="Faturas da concessionária por UC e competência — base conferida para gerar as cobranças Em Conta."
    >
      <template #acoes>
        <BotaoAcao :icone="editar19" @click="manualAberta = true">
          Inserir dados manualmente
        </BotaoAcao>
        <BotaoAcao variante="primario" :icone="upload19" @click="importarAberta = true">
          Importar faturas
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Financeiro"
      :abas="[
        {
          rotulo: 'Faturas',
          contagem: lista.data.value?.total,
          para: { name: 'faturas' },
          ativa: true,
        },
        {
          rotulo: 'Cobranças',
          para: { name: 'em-breve', params: { modulo: 'cobrancas' } },
          ativa: false,
        },
        {
          rotulo: 'Links de renegociação',
          para: { name: 'em-breve', params: { modulo: 'renegociacao' } },
          ativa: false,
        },
      ]"
    />

    <section class="cartao-faturas" aria-label="Faturas">
      <div v-if="selecionadas.length" class="lote" role="status">
        <strong>
          {{ plural(selecionadas.length, 'fatura selecionada', 'faturas selecionadas') }} ·
          {{ plural(aptasSelecionadas.length, 'apta', 'aptas') }} a gerar cobrança
        </strong>
        <span class="espaco" />
        <BotaoAcao :icone="planilha19" @click="exportado">Exportar seleção</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="fatura19"
          :desabilitado="!aptasSelecionadas.length"
          @click="gerar(aptasSelecionadas.map((f) => f.id))"
        >
          Gerar cobranças ({{ aptasSelecionadas.length }})
        </BotaoAcao>
      </div>
      <div v-else class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar faturas"
          placeholder="Buscar por associado, nº da UC ou identificador…"
          :largura="440"
          @buscar="aplicar({ busca: $event })"
        />
        <label class="seletor-competencia">
          <span class="visualmente-oculto">Competência</span>
          <img :src="calendario18" alt="" width="18" height="18" />
          <select
            :value="filtro.competencia || 'todas'"
            @change="
              aplicar({
                competencia: ($event.target as HTMLSelectElement).value.replace('todas', ''),
              })
            "
          >
            <option v-for="c in COMPETENCIAS" :key="c" :value="c">Competência: {{ c }}</option>
            <option value="todas">Competência: todas</option>
          </select>
          <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
        </label>
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de faturas"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por processamento, conferência, cobrança e usina"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro
            v-model="rascunho.processamento"
            rotulo="Processamento"
            :opcoes="PROCESSAMENTOS"
          />
          <ChipsFiltro v-model="rascunho.conferencia" rotulo="Conferência" :opcoes="CONFERENCIAS" />
          <ChipsFiltro v-model="rascunho.cobranca" rotulo="Cobrança Em Conta" :opcoes="COBRANCAS" />
          <ChipsFiltro
            v-model="rascunho.usina"
            rotulo="Usina vinculada"
            :opcoes="USINAS_FATURAS.map((u) => ({ valor: u, rotulo: u }))"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.associado"
            rotulo="Associado / UC"
            :opcoes="associados"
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

      <div class="tabela-rolavel">
        <table class="tabela-faturas">
          <colgroup>
            <col style="width: 48px" />
            <col style="width: 230px" />
            <col style="width: 120px" />
            <col style="width: 100px" />
            <col style="width: 120px" />
            <col style="width: 140px" />
            <col style="width: 170px" />
            <col style="width: 170px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">
                <input
                  type="checkbox"
                  class="caixa"
                  :checked="todasMarcadas"
                  :disabled="!itens.length || carregando"
                  aria-label="Selecionar todas as faturas da página"
                  @change="alternarTodas"
                />
              </th>
              <th scope="col">Associado</th>
              <th scope="col">Nº da UC</th>
              <th scope="col">Competência</th>
              <th scope="col">Valor da conta</th>
              <th scope="col">Energia compensada</th>
              <th scope="col">Processamento / conferência</th>
              <th scope="col">Cobrança Em Conta</th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody v-if="carregando" aria-hidden="true">
            <tr v-for="n in 8" :key="n" class="esqueleto-linha">
              <td colspan="9">
                <span
                  v-for="(largura, i) in LARGURAS_ESQUELETO"
                  :key="i"
                  :style="{ width: `${largura}px` }"
                />
              </td>
            </tr>
          </tbody>
          <tbody v-else-if="!lista.isError.value && itens.length">
            <tr
              v-for="f in itens"
              :key="f.id"
              :class="{ marcada: selecionadas.includes(f.id) || destaque.includes(f.id) }"
              @click="router.push({ name: 'fatura', params: { id: f.id } })"
            >
              <td @click.stop>
                <input
                  v-model="selecionadas"
                  type="checkbox"
                  class="caixa"
                  :value="f.id"
                  :aria-label="`Selecionar ${f.codigo}`"
                />
              </td>
              <td>
                <span class="associado">
                  <strong :class="{ alerta: !f.associado }">
                    {{ f.associado ?? 'Não identificado' }}
                  </strong>
                  <span>{{ f.codigo }}</span>
                </span>
              </td>
              <td class="medio">{{ f.uc }}</td>
              <td>{{ f.competencia }}</td>
              <td class="medio">{{ moeda(f.valor) }}</td>
              <td :class="{ alerta: f.energiaCompensada === null }">
                {{
                  f.energiaCompensada === null ? 'Não identificado' : `${f.energiaCompensada} kWh`
                }}
              </td>
              <td>
                <span class="selos">
                  <SelosFatura :processamento="f.processamento" :conferencia="f.conferencia" />
                </span>
              </td>
              <td @click.stop>
                <RouterLink
                  v-if="f.cobranca"
                  :to="{ name: 'em-breve', params: { modulo: 'cobrancas' } }"
                  class="cobranca"
                >
                  {{ f.cobranca }}
                </RouterLink>
                <span v-else class="sem-cobranca" :class="{ apta: f.semCobranca === 'APTA' }">
                  {{ COBRANCA_SEM[f.semCobranca] }}
                </span>
              </td>
              <td class="col-acoes" @click.stop>
                <span class="acoes">
                  <RouterLink
                    :to="{ name: 'fatura', params: { id: f.id } }"
                    class="ver"
                    :aria-label="`Ver ${f.codigo}`"
                    >Ver</RouterLink
                  >
                  <MenuFatura
                    :fatura="f"
                    :aberto="menuAberto === f.id"
                    @update:aberto="menuAberto = $event ? f.id : null"
                    @acao="acaoDoMenu(f, $event)"
                  />
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <span class="visualmente-oculto" role="status">{{
        carregando ? 'Carregando faturas…' : ''
      }}</span>

      <div v-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar as faturas"
          texto="Houve uma falha na comunicação com o servidor. Seus dados não foram alterados."
          :icone="alerta33"
          tom="erro"
          acao="Tentar novamente"
          @acao="lista.refetch()"
        />
      </div>
      <div
        v-else-if="lista.data.value && !lista.data.value.totalItens && !carregando"
        class="estado"
      >
        <EstadoSemResultados
          titulo="Nenhuma fatura encontrada"
          :texto="
            filtro.busca
              ? `Não há faturas para “${filtro.busca}” na competência ${competenciaRotulo}.`
              : 'Nenhuma fatura corresponde aos filtros aplicados.'
          "
          :icone="mensagem33"
          :acao="filtro.busca ? 'Limpar busca' : temFiltro ? 'Limpar filtros' : undefined"
          @acao="filtro.busca ? aplicar({ busca: '' }) : limparFiltros()"
        />
      </div>
      <PaginacaoTabela
        v-else-if="lista.data.value && !carregando"
        :pagina="filtro.pagina"
        :total-paginas="lista.data.value.totalPaginas"
        :total-itens="lista.data.value.totalItens"
        :itens-na-pagina="itens.length"
        :tamanho="filtro.tamanho"
        :tamanhos="TAMANHOS_FATURAS"
        rotulo="faturas"
        :complemento="` · ${competenciaRotulo}`"
        @ir="router.push({ query: consulta({ ...filtro, pagina: $event }) })"
        @tamanho="aplicar({ tamanho: $event })"
      />
    </section>

    <p class="rodape">
      <img :src="informacao14" alt="" />
      Valor da conta = fatura da concessionária. A cobrança Em Conta é calculada pelas regras
      contratuais, não copia esse valor. Importar não confirma pagamento nem ativa o associado.
    </p>
    <p class="nota-dados">Dados ilustrativos</p>

    <JanelaImportacaoFaturas v-model:aberta="importarAberta" @concluida="aposImportar" />
    <JanelaInsercaoManual v-model:aberta="manualAberta" @salva="aposInserir" />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar faturas"
      :escopos="escoposExportacao"
      rotulo-escopo="Registros"
      :largura="500"
      @exportar="exportado"
    />
  </main>
</template>

<style scoped>
/* Content (FA-01): 22 px no topo, 18 px embaixo, 32 px nas laterais e 16 px entre os blocos. */
.pagina-faturas {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
}

.pagina-faturas > :deep(.cabecalho-pagina) {
  margin: 0;
}

.cartao-faturas {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}

.barra,
.lote {
  display: flex;
  align-items: center;
  gap: 10px;
}

/* FA-05: faixa verde-clara de 57 px no lugar da barra. */
.lote {
  gap: 12px;
  padding: 8px 10px 8px 14px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
}

.lote strong {
  color: var(--cor-destaque-forte);
  font-size: 14px;
  font-weight: 600;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}

.seletor-competencia {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 10px;
  padding: 8px 12px 8px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.seletor-competencia img {
  display: block;
  pointer-events: none;
}

.seletor-competencia select {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
  appearance: none;
  cursor: pointer;
}

.seletor-competencia:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.seletor-competencia select:focus-visible {
  outline: none;
}

.tabela-faturas {
  width: 100%;
  min-width: 1240px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  line-height: normal;
}

/* Table/Faturas Header: 10 × 12 px, texto de 12 px Medium; 10 px até a primeira linha. */
th {
  padding: 10px 0;
  border-bottom: 10px solid transparent;
  background: var(--cor-superficie-2);
  background-clip: padding-box;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child {
  padding-left: 12px;
  border-radius: 6px 0 0 6px;
}

th:last-child {
  padding-right: 12px;
  border-radius: 0 6px 6px 0;
}

.col-acoes {
  text-align: right;
}

td {
  padding: 10px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

td:first-child {
  padding-left: 12px;
}

td:last-child {
  padding-right: 12px;
}

tbody tr:not(.esqueleto-linha) {
  cursor: pointer;
}

tbody tr:not(.esqueleto-linha):hover td {
  background: var(--cor-fundo);
}

tr.marcada td,
tr.marcada:hover td {
  background: var(--cor-destaque-suave);
}

.caixa {
  display: block;
  width: 18px;
  height: 18px;
  margin: 0;
  accent-color: var(--cor-destaque);
  cursor: pointer;
}

.associado {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.associado strong {
  font-size: 13px;
  font-weight: 600;
}

.associado span {
  color: var(--cor-texto-3);
  font-size: 11px;
}

.medio {
  font-weight: 500;
}

.alerta {
  color: var(--cor-alerta);
}

.selos {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.cobranca,
.sem-cobranca,
.ver {
  font-size: 13px;
  font-weight: 600;
}

.cobranca {
  color: var(--cor-destaque-forte);
  text-decoration: underline;
  text-underline-position: from-font;
}

.sem-cobranca {
  color: var(--cor-texto-3);
}

.sem-cobranca.apta {
  color: var(--cor-destaque-forte);
}

.acoes {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.ver {
  color: var(--cor-destaque-forte);
  text-decoration: none;
}

.esqueleto-linha td {
  padding: 26px 8px;
  line-height: 0;
}

.esqueleto-linha span {
  display: inline-block;
  height: 10px;
  margin-right: 24px;
  border-radius: 5px;
  background: var(--cor-fundo);
}

.estado {
  display: flex;
  justify-content: center;
  padding: 36px 0 44px;
}

.rodape {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.rodape img {
  display: block;
  flex-shrink: 0;
}
</style>
