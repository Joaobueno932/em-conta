<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import atualizar14 from '@/shared/assets/figma/atualizar-14-texto2.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import calendario18 from '@/shared/assets/figma/calendario-18-texto.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import setaAbaixo17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import usina19 from '@/shared/assets/figma/usina-19-texto2.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'
import { useHttpClient } from '@/app/injection'
import { competenciasRecentes } from '@/features/financeiro/faturas/faturas-api'
import { opcoesInstituicoes } from '@/features/usinas/usinas-api'

import {
  chavesCobrancas,
  listarCobrancas,
  ROTULOS_SITUACAO,
  saldo,
  TAMANHOS_COBRANCAS,
  urlDiferencaTarifa,
  urlExportacao,
  urlPdf,
  type Cobranca,
  type FiltroCobrancas,
  type SituacaoFinanceira,
} from './cobrancas-api'
import DefinicaoIndicadores from './DefinicaoIndicadores.vue'
import JanelaPdfsLote from './JanelaPdfsLote.vue'
import MenuCobranca from './MenuCobranca.vue'
import SeloCobranca from './SeloCobranca.vue'

/**
 * Financeiro — Cobranças (FN-01 a FN-06, FN-01 lido pelo MCP figma; os demais pelo PDF), com o
 * popover de filtros (OV-F01), a definição dos indicadores (OV-F03), o menu da linha (OV-F04), a
 * exportação (OV-F05) e os PDFs em lote (OV-F06). Os indicadores somam as cobranças do período —
 * links de renegociação não entram. Dados da API (/cobrancas, M12). Período (por vencimento, mês a mês),
 * busca, filtros e página vivem na URL; associado e UC chegam por link de outras telas (ids).
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

/** Meses por vencimento: do próximo até 11 meses atrás (o vencimento é no mês seguinte à competência). */
function periodosPorMes(hoje = new Date()) {
  return Array.from({ length: 13 }, (_, i) => {
    const inicio = new Date(hoje.getFullYear(), hoje.getMonth() + 1 - i, 1)
    const fim = new Date(inicio.getFullYear(), inicio.getMonth() + 1, 0)
    const iso = (d: Date) =>
      `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
    const br = (d: Date) => d.toLocaleDateString('pt-BR')
    return { inicio: iso(inicio), fim: iso(fim), rotulo: `${br(inicio)} – ${br(fim)}` }
  })
}
const PERIODOS = periodosPorMes()

const PADRAO_PERIODO = PERIODOS[1]!
const PADRAO_TAMANHO = TAMANHOS_COBRANCAS[0]
const SITUACOES = (Object.keys(ROTULOS_SITUACAO) as SituacaoFinanceira[]).map((valor) => ({
  valor,
  rotulo: ROTULOS_SITUACAO[valor],
}))

function filtroDaUrl(q: LocationQuery): FiltroCobrancas {
  const texto = (v: unknown) => (typeof v === 'string' ? v : '')
  const inteiro = (v: unknown, padrao: number) => {
    const n = Number(texto(v))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const periodo = PERIODOS.find((p) => p.inicio === texto(q.de)) ?? PADRAO_PERIODO
  const tamanho = inteiro(q.tamanho, PADRAO_TAMANHO)
  return {
    busca: texto(q.busca).slice(0, 100),
    inicio: periodo.inicio,
    fim: periodo.fim,
    situacao: texto(q.situacao)
      .split(',')
      .filter((s): s is SituacaoFinanceira => s in ROTULOS_SITUACAO),
    associado: texto(q.associado),
    uc: texto(q.uc),
    competencia: texto(q.competencia),
    instituicao: texto(q.investidor),
    pagina: inteiro(q.pagina, 0),
    tamanho: (TAMANHOS_COBRANCAS as readonly number[]).includes(tamanho) ? tamanho : PADRAO_TAMANHO,
  }
}

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)

function consulta(f: FiltroCobrancas) {
  const q: Record<string, string | undefined> = {
    busca: f.busca || undefined,
    de: f.inicio === PADRAO_PERIODO.inicio ? undefined : f.inicio,
    situacao: f.situacao.length ? f.situacao.join(',') : undefined,
    associado: f.associado || undefined,
    uc: f.uc || undefined,
    competencia: f.competencia || undefined,
    investidor: f.instituicao || undefined,
    pagina: f.pagina ? String(f.pagina) : undefined,
    tamanho: f.tamanho !== PADRAO_TAMANHO ? String(f.tamanho) : undefined,
  }
  return Object.fromEntries(Object.entries(q).filter(([, v]) => v !== undefined)) as Record<
    string,
    string
  >
}
function aplicar(mudancas: Partial<FiltroCobrancas>) {
  selecionadas.value = []
  void router.push({ query: consulta({ ...filtro.value, pagina: 0, ...mudancas }) })
}
function mudarPeriodo(inicio: string) {
  const p = PERIODOS.find((x) => x.inicio === inicio) ?? PADRAO_PERIODO
  aplicar({ inicio: p.inicio, fim: p.fim })
}
const periodoRotulo = computed(
  () => PERIODOS.find((p) => p.inicio === filtro.value.inicio)?.rotulo ?? '',
)
const curta = (iso: string) => iso.split('-').reverse().slice(0, 2).join('/')

const lista = useQuery({
  queryKey: computed(() => chavesCobrancas.lista(filtro.value)),
  queryFn: () => listarCobrancas(http, filtro.value),
  placeholderData: keepPreviousData,
})
const carregando = computed(
  () => !lista.isError.value && (lista.isPending.value || lista.isPlaceholderData.value),
)
const itens = computed(() => lista.data.value?.itens ?? [])
const resumo = computed(() => lista.data.value?.resumo)

// OV-F01: popover de filtros com rascunho; aplica tudo de uma vez.
const filtrosAbertos = ref(false)
const rascunho = ref({
  situacao: [] as SituacaoFinanceira[],
  associado: '',
  uc: '',
  competencia: '',
  instituicao: '',
  inicio: PADRAO_PERIODO.inicio,
})
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    situacao: [...f.situacao],
    associado: f.associado,
    uc: f.uc,
    competencia: f.competencia,
    instituicao: f.instituicao ?? '',
    inicio: f.inicio,
  }
}
function aplicarFiltros() {
  const { inicio, ...resto } = rascunho.value
  const p = PERIODOS.find((x) => x.inicio === inicio) ?? PADRAO_PERIODO
  aplicar({ ...resto, inicio: p.inicio, fim: p.fim })
}
const limparFiltros = () =>
  aplicar({ busca: '', situacao: [], associado: '', uc: '', competencia: '', instituicao: '' })

const todos = (rotulo: string, valores: string[]) => [
  { valor: '', rotulo },
  ...valores.map((v) => ({ valor: v, rotulo: v })),
]
const opcoesCompetencia = todos('Todas', competenciasRecentes())
// Investidor (instituição): sem permissão de usinas, a lista vem vazia e o filtro some.
const instituicoes = useQuery({
  queryKey: ['instituicoes', 'opcoes', true],
  queryFn: () => opcoesInstituicoes(http, true),
  retry: false,
})
const opcoesInvestidor = computed(() => [
  { valor: '', rotulo: 'Todos' },
  ...(instituicoes.data.value ?? []).map((i) => ({ valor: String(i.id), rotulo: i.nome })),
])
const nomeInvestidor = (id: string) =>
  instituicoes.data.value?.find((i) => String(i.id) === id)?.nome ?? `#${id}`

function listaEmTexto(itens: string[]) {
  if (itens.length < 2) return itens.join('')
  return itens.join(', ')
}
const filtrosAtivos = computed(() => {
  const f = filtro.value
  const ativos: { chave: string; rotulo: string }[] = []
  if (f.situacao.length)
    ativos.push({
      chave: 'situacao',
      rotulo: `Situação: ${listaEmTexto(f.situacao.map((s) => ROTULOS_SITUACAO[s]))}`,
    })
  if (f.associado)
    ativos.push({
      chave: 'associado',
      rotulo: `Associado: ${itens.value[0]?.associado ?? `#${f.associado}`}`,
    })
  if (f.uc) ativos.push({ chave: 'uc', rotulo: `UC: ${itens.value[0]?.ucs[0]?.uc ?? `#${f.uc}`}` })
  if (f.competencia) ativos.push({ chave: 'competencia', rotulo: `Competência: ${f.competencia}` })
  if (f.instituicao)
    ativos.push({ chave: 'instituicao', rotulo: `Investidor: ${nomeInvestidor(f.instituicao)}` })
  return ativos
})
function removerFiltro(chave: string) {
  aplicar({ [chave]: chave === 'situacao' ? [] : '' } as Partial<FiltroCobrancas>)
}
const temFiltro = computed(() => !!(filtro.value.busca || filtrosAtivos.value.length))

// FN-06: seleção em lote.
const selecionadas = ref<number[]>([])
const todasMarcadas = computed(
  () => !!itens.value.length && itens.value.every((c) => selecionadas.value.includes(c.id)),
)
function alternarTodas() {
  selecionadas.value = todasMarcadas.value ? [] : itens.value.map((c) => c.id)
}
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`

const registrada = (c: Cobranca) => !['PROCESSANDO', 'FALHA', 'CANCELADA'].includes(c.situacao)
const comDocumento = (lista: readonly Cobranca[]) => lista.filter(registrada).length
const escopoPdfs = computed(() => {
  const marcadas = itens.value.filter((c) => selecionadas.value.includes(c.id))
  const resultados = itens.value
  return {
    selecionadas: { total: marcadas.length, comDocumento: comDocumento(marcadas) },
    resultados: { total: resultados.length, comDocumento: comDocumento(resultados) },
  }
})

const menuAberto = ref<number | null>(null)
const pdfsAberta = ref(false)
const exportarAberta = ref(false)
const escopo = ref('atuais')
const escoposExportacao = computed(() => [
  {
    valor: 'atuais',
    titulo: 'Resultados da busca e dos filtros atuais',
    descricao: `${plural(lista.data.value?.totalItens ?? 0, 'cobrança', 'cobranças')} — todas as páginas`,
  },
  {
    valor: 'todas',
    titulo: 'Todas as cobranças autorizadas',
    descricao: 'Sem filtros, respeitando suas permissões',
  },
])

// OV-F18 e OV-F19: PDFs do boleto (um por cobrança registrada; o .zip em lote ainda não existe na API).
function baixarPdfs(lista: readonly Cobranca[]) {
  const comBoleto = lista.filter(registrada).slice(0, 10)
  comBoleto.forEach((c) => window.open(urlPdf(c.id), '_blank', 'noopener'))
  avisar(
    'Download iniciado',
    comBoleto.length
      ? `${plural(comBoleto.length, 'PDF aberto', 'PDFs abertos')} em nova aba (até 10 por vez).`
      : 'Nenhuma cobrança do escopo tem boleto registrado.',
    undefined,
    'info',
  )
}
function baixarEscopoPdfs() {
  const marcadas = itens.value.filter((c) => selecionadas.value.includes(c.id))
  baixarPdfs(marcadas.length ? marcadas : itens.value)
}
function baixarDiferencaTarifa() {
  window.location.assign(urlDiferencaTarifa)
}
function exportado() {
  const f = filtro.value
  const base =
    escopo.value === 'todas'
      ? { ...f, busca: '', situacao: [], associado: '', uc: '', competencia: '', instituicao: '' }
      : f
  window.location.assign(urlExportacao(base))
  avisar('Exportação gerada', 'CSV com todas as páginas do escopo.', undefined, 'info')
}
const atualizadoEm = computed(() =>
  lista.dataUpdatedAt.value
    ? new Date(lista.dataUpdatedAt.value).toLocaleString('pt-BR', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    : '—',
)

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const ucsTexto = (c: Cobranca) =>
  `UC ${c.ucs[0]?.uc ?? '—'}${c.observacao ? ` · ${c.observacao}` : ''}`
const anterior = computed(() => {
  const ordenados = [...PERIODOS].sort((a, b) => a.inicio.localeCompare(b.inicio))
  return ordenados[ordenados.findIndex((p) => p.inicio === filtro.value.inicio) - 1]
})
const LARGURAS_ESQUELETO = [90, 180, 60, 80, 80, 80, 80, 140]
</script>

<template>
  <main class="pagina-cobrancas">
    <CabecalhoPagina
      titulo="Cobranças"
      subtitulo="Acompanhe emissão, recebimento e saldo das cobranças dos associados."
    >
      <template #acoes>
        <BotaoAcao :icone="planilha19" :para="{ name: 'cobrancas-lote' }">Gerar em lote</BotaoAcao>
        <BotaoAcao variante="primario" :icone="mais19" :para="{ name: 'cobranca-nova' }">
          Gerar cobrança
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Financeiro"
      :abas="[
        {
          rotulo: 'Faturas',
          para: { name: 'faturas' },
          ativa: false,
        },
        {
          rotulo: 'Cobranças',
          contagem: lista.data.value?.totalItens,
          para: { name: 'cobrancas' },
          ativa: true,
        },
        {
          rotulo: 'Links de renegociação',
          para: { name: 'links' },
          ativa: false,
        },
        {
          rotulo: 'Histórico do GDASH',
          para: { name: 'cobrancas-gdash' },
          ativa: false,
        },
      ]"
    />

    <div class="periodo">
      <label class="seletor">
        <span class="visualmente-oculto">Período por</span>
        <select aria-label="Período por" disabled>
          <option>Período por: vencimento</option>
        </select>
        <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
      </label>
      <label class="seletor">
        <span class="visualmente-oculto">Período</span>
        <img :src="calendario18" alt="" width="18" height="18" />
        <select
          :value="filtro.inicio"
          @change="mudarPeriodo(($event.target as HTMLSelectElement).value)"
        >
          <option v-for="p in PERIODOS" :key="p.inicio" :value="p.inicio">{{ p.rotulo }}</option>
        </select>
        <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
      </label>
      <span class="espaco" />
      <span class="atualizado">
        <img :src="atualizar14" alt="" width="14.4" height="14.4" />
        Atualizado em {{ atualizadoEm }} · confirmações da integração
      </span>
    </div>

    <section class="indicadores" aria-label="Indicadores do período">
      <CartaoValor
        rotulo="Valor emitido"
        :valor="resumo ? moeda(resumo.emitido) : '—'"
        legenda="Cobranças com vencimento no período"
      >
        <template #definicao><DefinicaoIndicadores indicador="Valor emitido" /></template>
      </CartaoValor>
      <CartaoValor
        rotulo="Valor recebido"
        :valor="resumo ? moeda(resumo.recebido) : '—'"
        legenda="Baixas confirmadas pela integração · conciliação à parte"
      >
        <template #definicao><DefinicaoIndicadores indicador="Valor recebido" /></template>
      </CartaoValor>
      <CartaoValor
        rotulo="Saldo em aberto"
        :valor="resumo ? moeda(resumo.aberto) : '—'"
        legenda="Emitido − recebido"
      >
        <template #definicao><DefinicaoIndicadores indicador="Saldo em aberto" /></template>
      </CartaoValor>
      <CartaoValor
        rotulo="dos quais vencido"
        prefixo="↳"
        tom="erro"
        :valor="resumo ? moeda(resumo.vencido) : '—'"
        legenda="Parte do saldo em aberto — não somar"
      >
        <template #definicao><DefinicaoIndicadores indicador="dos quais vencido" /></template>
      </CartaoValor>
    </section>

    <section class="cartao-cobrancas" aria-label="Cobranças">
      <div v-if="selecionadas.length" class="lote" role="status">
        <strong>{{
          plural(selecionadas.length, 'cobrança selecionada', 'cobranças selecionadas')
        }}</strong>
        <span class="espaco" />
        <BotaoAcao :icone="baixar19" @click="pdfsAberta = true">Baixar PDFs da seleção</BotaoAcao>
        <button type="button" class="limpar-selecao" @click="selecionadas = []">
          Limpar seleção
        </button>
      </div>
      <div v-else class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar cobranças"
          placeholder="Buscar por associado ou identificador…"
          :largura="520"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <BotaoAcao :icone="baixar19" @click="pdfsAberta = true">Baixar PDFs</BotaoAcao>
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de cobranças"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por situação, competência e vencimento"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro
            v-model="rascunho.situacao"
            rotulo="Situação financeira"
            :opcoes="SITUACOES"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.competencia"
            rotulo="Competência"
            :icone="calendario19"
            :opcoes="opcoesCompetencia"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.inicio"
            rotulo="Vencimento"
            :icone="calendario19"
            :opcoes="PERIODOS.map((p) => ({ valor: p.inicio, rotulo: p.rotulo }))"
          />
          <CampoEscolhaFiltro
            v-if="instituicoes.data.value?.length"
            v-model="rascunho.instituicao"
            rotulo="Investidor"
            :icone="usina19"
            :opcoes="opcoesInvestidor"
          />
        </PopoverFiltros>
        <BotaoAcao :icone="planilha19" @click="exportarAberta = true">Exportar</BotaoAcao>
        <BotaoAcao
          :icone="planilha19"
          title="Cobranças já emitidas com tarifa diferente da tarifa sem tributos do simulador"
          @click="baixarDiferencaTarifa"
        >
          Relatório de diferença de tarifa
        </BotaoAcao>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div class="tabela-rolavel">
        <table class="tabela-cobrancas">
          <colgroup>
            <col style="width: 44px" />
            <col style="width: 120px" />
            <col style="width: 230px" />
            <col style="width: 110px" />
            <col style="width: 120px" />
            <col style="width: 130px" />
            <col style="width: 130px" />
            <col style="width: 130px" />
            <col style="width: 190px" />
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
                  aria-label="Selecionar todas as cobranças da página"
                  @change="alternarTodas"
                />
              </th>
              <th scope="col">Identificador</th>
              <th scope="col">Associado</th>
              <th scope="col">Competência</th>
              <th scope="col">Vencimento</th>
              <th scope="col">Valor</th>
              <th scope="col">Recebido</th>
              <th scope="col">Saldo em aberto</th>
              <th scope="col">Situação financeira</th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody v-if="carregando" aria-hidden="true">
            <tr v-for="n in 8" :key="n" class="esqueleto-linha">
              <td colspan="10">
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
              v-for="c in itens"
              :key="c.id"
              :class="{ marcada: selecionadas.includes(c.id) }"
              @click="router.push({ name: 'cobranca', params: { id: c.id } })"
            >
              <td @click.stop>
                <input
                  v-model="selecionadas"
                  type="checkbox"
                  class="caixa"
                  :value="c.id"
                  :aria-label="`Selecionar ${c.codigo}`"
                />
              </td>
              <td class="codigo">{{ c.codigo }}</td>
              <td>
                <span class="associado">
                  <strong>{{ c.associado }}</strong>
                  <span>{{ ucsTexto(c) }}</span>
                </span>
              </td>
              <td>{{ c.competencia }}</td>
              <td>{{ c.vencimento ?? '—' }}</td>
              <td class="medio">{{ moeda(c.valor) }}</td>
              <td>{{ c.recebido === null ? '—' : moeda(c.recebido) }}</td>
              <td class="forte">{{ saldo(c) === null ? '—' : moeda(saldo(c)!) }}</td>
              <td><SeloCobranca :situacao="c.situacao" /></td>
              <td class="col-acoes" @click.stop>
                <span class="acoes">
                  <RouterLink
                    :to="{ name: 'cobranca', params: { id: c.id } }"
                    class="ver"
                    :aria-label="`Ver ${c.codigo}`"
                    >Ver</RouterLink
                  >
                  <MenuCobranca
                    :cobranca="c"
                    :aberto="menuAberto === c.id"
                    @update:aberto="menuAberto = $event ? c.id : null"
                    @baixar="baixarPdfs([c])"
                  />
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <span class="visualmente-oculto" role="status">{{
        carregando ? 'Carregando cobranças…' : ''
      }}</span>

      <div v-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar as cobranças"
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
          v-if="filtro.busca"
          titulo="Nenhuma cobrança encontrada"
          :texto="`Não há resultados para “${filtro.busca}”.`"
          :icone="mensagem33"
          acao="Limpar busca"
          @acao="aplicar({ busca: '' })"
        />
        <EstadoSemResultados
          v-else-if="temFiltro"
          titulo="Nenhuma cobrança encontrada"
          texto="Nenhuma cobrança corresponde aos filtros aplicados."
          :icone="mensagem33"
          acao="Limpar filtros"
          @acao="limparFiltros"
        />
        <EstadoSemResultados
          v-else
          titulo="Nenhuma cobrança no período"
          :texto="`Não há cobranças com vencimento entre ${curta(filtro.inicio)} e ${periodoRotulo.slice(-10)}.`"
          :icone="mensagem33"
          :acao="anterior ? 'Ver período anterior' : undefined"
          @acao="anterior && mudarPeriodo(anterior.inicio)"
        />
      </div>
      <PaginacaoTabela
        v-else-if="lista.data.value && !carregando"
        :pagina="filtro.pagina"
        :total-paginas="lista.data.value.totalPaginas"
        :total-itens="lista.data.value.totalItens"
        :itens-na-pagina="itens.length"
        :tamanho="filtro.tamanho"
        :tamanhos="TAMANHOS_COBRANCAS"
        rotulo="cobranças"
        @ir="router.push({ query: consulta({ ...filtro, pagina: $event }) })"
        @tamanho="aplicar({ tamanho: $event })"
      />
    </section>

    <footer class="rodape">
      <img :src="informacao14" alt="" width="14.4" height="14.4" />
      <p>
        Links de renegociação não somam aos indicadores: o valor renegociado continua contado nas
        cobranças de origem.
      </p>
    </footer>

    <JanelaPdfsLote
      v-model:aberta="pdfsAberta"
      :selecionadas="escopoPdfs.selecionadas"
      :resultados="escopoPdfs.resultados"
      @baixar="baixarEscopoPdfs"
    />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar cobranças"
      :escopos="escoposExportacao"
      rotulo-escopo="Registros"
      aviso="Colunas secundárias (UC, usina, envio, datas) podem ser incluídas na configuração de colunas."
      @exportar="exportado"
    />
  </main>
</template>

<style scoped>
/* Content (FN-01): 22 px no topo, 18 px embaixo, 32 px nas laterais e 16 px entre os blocos. */
.pagina-cobrancas {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.pagina-cobrancas > :deep(.cabecalho-pagina) {
  margin: 0;
}

.periodo,
.barra,
.lote {
  display: flex;
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.seletor {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 10px;
  padding: 8px 12px 8px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.seletor img {
  display: block;
  pointer-events: none;
}

.seletor select {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
  opacity: 1;
  appearance: none;
  cursor: pointer;
}

.seletor select:disabled {
  cursor: default;
}

.seletor:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.seletor select:focus-visible {
  outline: none;
}

.atualizado {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.atualizado img {
  display: block;
}

.indicadores {
  display: flex;
  gap: 12px;
}

.cartao-cobrancas {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

/* FN-06: faixa verde-clara no lugar da barra. */
.lote {
  gap: 12px;
  padding: 8px 14px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
}

.lote strong {
  color: var(--cor-destaque-forte);
  font-size: 14px;
  font-weight: 600;
}

.limpar-selecao {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.tabela-rolavel {
  overflow-x: auto;
}

.tabela-cobrancas {
  width: 100%;
  min-width: 1270px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  line-height: normal;
}

/* Cabeçalho: 11 × 12 px, texto de 12 px Medium; 10 px até a primeira linha. */
th {
  padding: 11px 0;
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

.codigo,
.forte {
  font-weight: 600;
}

.medio {
  font-weight: 500;
}

.associado {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.associado strong {
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  text-overflow: ellipsis;
}

.associado span {
  overflow: hidden;
  color: var(--cor-texto-2);
  font-size: 11px;
  text-overflow: ellipsis;
}

.acoes {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.ver {
  color: var(--cor-destaque);
  font-size: 13px;
  font-weight: 600;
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
  color: var(--cor-texto-2);
  font-size: 12px;
}

.rodape p {
  margin: 0;
}

.rodape img {
  display: block;
  flex-shrink: 0;
}

.nota-dados {
  color: var(--cor-texto-3);
  font-size: 11px;
}
</style>
