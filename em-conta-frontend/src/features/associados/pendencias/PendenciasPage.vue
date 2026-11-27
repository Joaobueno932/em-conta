<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import AbasLinha from '@/shared/components/AbasLinha.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoIndicadorFiltro from '@/shared/components/CartaoIndicadorFiltro.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import alerta18 from '@/shared/assets/figma/alerta-18-erro.svg'
import alerta31 from '@/shared/assets/figma/alerta-31-erro.svg'
import arquivo26 from '@/shared/assets/figma/arquivo-26-texto.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import busca31 from '@/shared/assets/figma/busca-31-destaque.svg'
import cadastro18 from '@/shared/assets/figma/cadastro-18-texto.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import carregando19 from '@/shared/assets/figma/carregando-19-destaque.svg'
import casaRaio26 from '@/shared/assets/figma/casa-raio-26-destaque.svg'
import checkCirculo31 from '@/shared/assets/figma/check-circulo-31-destaque.svg'
import documentoX26 from '@/shared/assets/figma/documento-x-26-destaque.svg'
import historico18 from '@/shared/assets/figma/historico-18-texto.svg'
import informacao16 from '@/shared/assets/figma/informacao-16-texto2.svg'
import ordenar12 from '@/shared/assets/figma/ordenar-12-texto2.svg'
import pessoa18 from '@/shared/assets/figma/pessoa-18-destaque.svg'
import pessoas26 from '@/shared/assets/figma/pessoas-26-destaque.svg'
import predio18 from '@/shared/assets/figma/predio-18-destaque.svg'
import reticencias20 from '@/shared/assets/figma/reticencias-20-texto2.svg'
import revisar18 from '@/shared/assets/figma/revisar-18-texto.svg'
import setaDireita20 from '@/shared/assets/figma/seta-direita-20-texto2.svg'

import { dataCurta, HOJE_DEMO } from '../simulacao.mock'
import { CATEGORIAS, categoriaDoSlug } from './categoria'
import {
  associadosComPendencias,
  chavesPendencias,
  contarParaExportacao,
  listarPendencias,
  RESPONSAVEIS,
  TAMANHOS_PAGINA_PENDENCIAS,
  type CategoriaPendencia,
  type AbaPendencias,
  type FiltroPendencias,
  type Pendencia,
} from './pendencias.mock'
import PainelRevisao from './PainelRevisao.vue'
import SeloCategoria from './SeloCategoria.vue'

/**
 * Pendências cadastrais (prancha "⚠️ Associados — Pendências cadastrais", PC-01 a PC-11, com os
 * overlays OV-P01 a OV-P05, lidos pelo MCP figma): indicadores, abas Em aberto e Resolvidas, busca,
 * popover de filtros, menu de ações da linha, exportação, filtros aplicados e os estados vazio,
 * carregando e de erro. Aba, busca, filtros, período, ordem e página ficam na URL; `destaque` marca
 * a pendência recém-resolvida na aba Resolvidas (PC-09). Dados de pendencias.mock.ts: o backend
 * ainda não identifica pendências (docs/lacunas-backend.md).
 */
const route = useRoute()
const router = useRouter()
const TAMANHO_PADRAO = 8

interface Estado extends FiltroPendencias {
  destaque: number | null
}

function estadoDaUrl(query: LocationQuery): Estado {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tamanho = inteiro(query.tamanho, TAMANHO_PADRAO)
  const destaque = inteiro(query.destaque, -1)
  const dataIso = (valor: unknown) => (/^\d{4}-\d{2}-\d{2}$/.test(texto(valor)) ? texto(valor) : '')
  return {
    aba: texto(query.aba) === 'resolvidas' ? 'resolvidas' : 'abertas',
    busca: texto(query.busca).slice(0, 100),
    categoria: categoriaDoSlug(texto(query.categoria)),
    responsavel: texto(query.responsavel),
    associado: texto(query.associado),
    de: dataIso(query.de),
    ate: dataIso(query.ate),
    ordem: texto(query.ordem),
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS_PAGINA_PENDENCIAS as readonly number[]).includes(tamanho)
      ? tamanho
      : TAMANHO_PADRAO,
    destaque: destaque >= 0 ? destaque : null,
  }
}

const estado = computed(() => estadoDaUrl(route.query))
const filtro = computed<FiltroPendencias>(() => {
  const e = estado.value
  return {
    aba: e.aba,
    busca: e.busca,
    categoria: e.categoria,
    responsavel: e.responsavel,
    associado: e.associado,
    de: e.de,
    ate: e.ate,
    ordem: e.ordem,
    pagina: e.pagina,
    tamanho: e.tamanho,
  }
})
const busca = ref(estado.value.busca)
watch(
  () => estado.value.busca,
  (valor) => (busca.value = valor),
)

function consulta(e: Partial<Estado>) {
  return {
    ...(e.aba === 'resolvidas' ? { aba: 'resolvidas' } : {}),
    ...(e.busca ? { busca: e.busca } : {}),
    ...(e.categoria ? { categoria: CATEGORIAS[e.categoria].slug } : {}),
    ...(e.responsavel ? { responsavel: e.responsavel } : {}),
    ...(e.associado ? { associado: e.associado } : {}),
    ...(e.de ? { de: e.de } : {}),
    ...(e.ate ? { ate: e.ate } : {}),
    ...(e.ordem ? { ordem: e.ordem } : {}),
    ...(e.pagina ? { pagina: String(e.pagina) } : {}),
    ...(e.tamanho && e.tamanho !== TAMANHO_PADRAO ? { tamanho: String(e.tamanho) } : {}),
    ...(e.destaque !== null && e.destaque !== undefined ? { destaque: String(e.destaque) } : {}),
  }
}

function aplicar(mudancas: Partial<Estado>) {
  void router.push({
    query: consulta({ ...estado.value, pagina: 0, destaque: null, ...mudancas }),
  })
}

const lista = useQuery({
  queryKey: computed(() => chavesPendencias.lista(filtro.value)),
  queryFn: () => listarPendencias(filtro.value),
  placeholderData: keepPreviousData,
})
const contagens = computed(() => lista.data.value?.contagens)

const filtrosAtivos = computed(() => {
  const e = estado.value
  return [
    ...(e.categoria
      ? [{ chave: 'categoria', rotulo: `Categoria: ${CATEGORIAS[e.categoria].rotulo}` }]
      : []),
    ...(e.responsavel ? [{ chave: 'responsavel', rotulo: `Responsável: ${e.responsavel}` }] : []),
    ...(e.associado ? [{ chave: 'associado', rotulo: `Associado: ${e.associado}` }] : []),
    ...(e.de || e.ate
      ? [{ chave: 'periodo', rotulo: `Identificada: ${rotuloPeriodo(e.de, e.ate)}` }]
      : []),
  ]
})
const semFiltros = computed(() => filtrosAtivos.value.length === 0)
const removerFiltro = (chave: string) =>
  aplicar(chave === 'periodo' ? { de: '', ate: '' } : { [chave]: '' })
const limparFiltros = () =>
  aplicar({ categoria: '', responsavel: '', associado: '', de: '', ate: '' })

// Popover de filtros (OV-P01). O período de identificação não tem padrão: sem escolha, vale tudo.
function rotuloPeriodo(de: string, ate: string) {
  if (de === ate) return dataCurta(de)
  return `${de ? dataCurta(de) : '…'} – ${ate ? dataCurta(ate) : '…'}`
}
function diasAntes(dias: number) {
  const d = new Date(`${HOJE_DEMO}T12:00:00Z`)
  d.setUTCDate(d.getUTCDate() - dias)
  return d.toISOString().slice(0, 10)
}
const PERIODOS = [
  { de: '', ate: '' },
  { de: HOJE_DEMO, ate: HOJE_DEMO },
  { de: diasAntes(6), ate: HOJE_DEMO },
  { de: `${HOJE_DEMO.slice(0, 8)}01`, ate: HOJE_DEMO },
]
const filtrosAbertos = ref(false)
const rascunho = ref({
  associado: '',
  categoria: '' as CategoriaPendencia | '',
  responsavel: '',
  periodo: '',
})
const opcoesFiltro = computed(() => {
  const periodoAtual = `${estado.value.de}|${estado.value.ate}`
  const periodos = PERIODOS.map((p) => ({
    valor: `${p.de}|${p.ate}`,
    rotulo: p.de ? rotuloPeriodo(p.de, p.ate) : 'Todo o período',
  }))
  return {
    associados: [
      { valor: '', rotulo: 'Todos os associados' },
      ...associadosComPendencias().map((a) => ({ valor: a, rotulo: a })),
    ],
    categorias: (Object.keys(CATEGORIAS) as CategoriaPendencia[]).map((c) => ({
      valor: c,
      rotulo: CATEGORIAS[c].rotulo,
    })),
    responsaveis: [
      { valor: '', rotulo: 'Todos' },
      ...RESPONSAVEIS.map((r) => ({ valor: r, rotulo: r })),
    ],
    periodos: periodos.some((p) => p.valor === periodoAtual)
      ? periodos
      : [
          ...periodos,
          { valor: periodoAtual, rotulo: rotuloPeriodo(estado.value.de, estado.value.ate) },
        ],
  }
})
function abrirFiltros() {
  const e = estado.value
  rascunho.value = {
    associado: e.associado,
    categoria: e.categoria,
    responsavel: e.responsavel,
    periodo: `${e.de}|${e.ate}`,
  }
}
function aplicarFiltros() {
  const { periodo, ...resto } = rascunho.value
  const [de = '', ate = ''] = periodo.split('|')
  aplicar({ ...resto, de, ate })
}

const abertas = computed(() => estado.value.aba === 'abertas')
const abas = computed(() =>
  (['abertas', 'resolvidas'] as AbaPendencias[]).map((aba) => ({
    rotulo: aba === 'abertas' ? 'Em aberto' : 'Resolvidas',
    ativa: estado.value.aba === aba,
    para: { query: consulta({ ...estado.value, aba, pagina: 0, destaque: null }) },
  })),
)

const COLUNAS_ABERTAS = [
  { chave: 'associado', rotulo: 'Associado', largura: 264 },
  { chave: 'pendencia', rotulo: 'Pendência', largura: 250 },
  { chave: 'categoria', rotulo: 'Categoria', largura: 190 },
  { chave: 'responsavel', rotulo: 'Responsável', largura: 150 },
  { chave: 'identificada', rotulo: 'Identificada em', largura: 130 },
]
const COLUNAS_RESOLVIDAS = [
  { chave: 'associado', rotulo: 'Associado', largura: 244 },
  { chave: 'pendencia', rotulo: 'Pendência', largura: 220 },
  { chave: 'categoria', rotulo: 'Categoria', largura: 170 },
  { chave: 'identificada', rotulo: 'Identificada em', largura: 120 },
  { chave: 'resolvida', rotulo: 'Resolvida em', largura: 120 },
  { chave: 'resolvidaPor', rotulo: 'Resolvida por', largura: 140 },
]
const colunas = computed(() => (abertas.value ? COLUNAS_ABERTAS : COLUNAS_RESOLVIDAS))

function ordenarPor(chave: string) {
  const atual = estado.value.ordem
  aplicar({ ordem: atual === chave ? `-${chave}` : atual === `-${chave}` ? '' : chave })
}
const ordemDa = (chave: string) =>
  estado.value.ordem === chave
    ? 'ascending'
    : estado.value.ordem === `-${chave}`
      ? 'descending'
      : undefined

const complemento = computed(() => {
  if (estado.value.categoria !== 'UC' || !lista.data.value) return ''
  const n = lista.data.value.totalItens
  return ` · ${n} ${n === 1 ? 'UC' : 'UCs'}`
})

const vazio = computed(() => {
  const e = estado.value
  if (e.busca)
    return {
      titulo: 'Nenhuma pendência encontrada',
      texto: `Não há resultados para “${e.busca}”. Confira a grafia ou limpe a busca.`,
      icone: busca31,
      acao: 'Limpar busca',
    }
  const quem = e.associado || e.responsavel
  return {
    titulo: abertas.value ? 'Nenhuma pendência em aberto' : 'Nenhuma pendência resolvida',
    texto: quem
      ? `${quem} não tem pendências ${abertas.value ? 'em aberto' : 'resolvidas'} com os filtros atuais.`
      : 'Não há pendências com os filtros atuais.',
    icone: checkCirculo31,
    acao: semFiltros.value ? undefined : 'Limpar filtros',
  }
})

function acaoVazio() {
  if (estado.value.busca) aplicar({ busca: '' })
  else limparFiltros()
}

function revisar(p: Pendencia) {
  void router.push({ query: { ...route.query, revisar: String(p.id) } })
}

// Menu "Mais ações" da linha (OV-P03): um aberto por vez.
const menuAberto = ref<number | null>(null)

// Exportação (OV-P04, OV-P05): situação, escopo e os totais de cada combinação.
type Situacao = 'abertas' | 'resolvidas' | 'ambas'
const exportarAberta = ref(false)
const situacao = ref<Situacao>('abertas')
const escopo = ref('atuais')
const totais = useQuery({
  queryKey: computed(() => chavesPendencias.exportacao(filtro.value)),
  queryFn: () => contarParaExportacao(filtro.value),
  enabled: exportarAberta,
})
function totalDe(sit: Situacao, todos = escopo.value === 'todos') {
  const t = totais.data.value?.[todos ? 'todos' : 'atuais']
  if (!t) return null
  return sit === 'abertas'
    ? t.abertas
    : sit === 'resolvidas'
      ? t.resolvidas
      : t.abertas + t.resolvidas
}
const registros = (n: number | null) =>
  n === null ? '… registros' : `${n} ${n === 1 ? 'registro' : 'registros'}`
const SITUACOES: { valor: Situacao; titulo: string }[] = [
  { valor: 'abertas', titulo: 'Em aberto' },
  { valor: 'resolvidas', titulo: 'Resolvidas' },
  { valor: 'ambas', titulo: 'Ambas' },
]
const escoposExportacao = computed(() => {
  const qual = { abertas: ' em aberto', resolvidas: ' resolvidos', ambas: '' }[situacao.value]
  return [
    {
      valor: 'atuais',
      titulo: 'Resultados da busca e dos filtros atuais',
      descricao: `${registros(totalDe(situacao.value, false))}${qual} — todas as páginas, não apenas a visível`,
    },
    {
      valor: 'todos',
      titulo: 'Todos os registros autorizados',
      descricao: 'Ignora busca e filtros; respeita a situação escolhida acima',
    },
  ]
})
function abrirExportacao() {
  situacao.value = abertas.value ? 'abertas' : 'resolvidas'
  escopo.value = 'atuais'
  exportarAberta.value = true
}
function mensagemPronta(formato: 'csv' | 'xlsx') {
  const nome = { abertas: 'em-aberto', resolvidas: 'resolvidas', ambas: 'todas' }[situacao.value]
  const dia = HOJE_DEMO.split('-').reverse().join('-')
  return `“pendencias-${nome}-${dia}.${formato}” gerado com ${registros(totalDe(situacao.value) ?? 0)}. Download demonstrativo — nenhum arquivo real é gerado no protótipo.`
}
</script>

<template>
  <main class="pagina-conteudo pagina-pendencias">
    <CabecalhoPagina
      variante="modulo"
      titulo="Pendências cadastrais"
      subtitulo="Identifique informações incompletas e acompanhe a regularização dos cadastros."
    />

    <section class="indicadores" aria-label="Indicadores de pendências">
      <CartaoIndicadorFiltro
        rotulo="Pendências em aberto"
        :valor="contagens?.abertas ?? '—'"
        detalhe="registros a regularizar"
        :icone="arquivo26"
        tom="destaque"
        circular
        :selecionado="abertas && semFiltros"
      />
      <CartaoIndicadorFiltro
        rotulo="Associados com pendências"
        :valor="contagens?.associados ?? '—'"
        detalhe="pessoas distintas"
        :icone="pessoas26"
        tom="destaque"
        circular
        :selecionado="false"
      />
      <CartaoIndicadorFiltro
        rotulo="Documentos pendentes"
        :valor="contagens?.documentos ?? '—'"
        detalhe="na categoria Documentação"
        :icone="documentoX26"
        tom="destaque"
        circular
        :selecionado="estado.categoria === 'DOCUMENTACAO'"
        :para="{ query: consulta({ categoria: 'DOCUMENTACAO' }) }"
      />
      <CartaoIndicadorFiltro
        rotulo="UCs com pendências"
        :valor="contagens?.ucs ?? '—'"
        detalhe="unidades com pendência — não o total de UCs"
        :icone="casaRaio26"
        tom="destaque"
        circular
        :selecionado="estado.categoria === 'UC'"
        :para="{ query: consulta({ categoria: 'UC' }) }"
      />
    </section>

    <section class="cartao-lista" aria-label="Pendências">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar pendências"
          placeholder="Buscar por associado ou pendência…"
          :largura="600"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de pendências"
          :largura="340"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por associado, categoria, responsável e período"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <CampoEscolhaFiltro
            v-model="rascunho.associado"
            rotulo="Associado"
            :opcoes="opcoesFiltro.associados"
          />
          <ChipsFiltro
            v-model="rascunho.categoria"
            rotulo="Categoria"
            :opcoes="opcoesFiltro.categorias"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.responsavel"
            rotulo="Responsável"
            :opcoes="opcoesFiltro.responsaveis"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.periodo"
            rotulo="Período de identificação"
            :opcoes="opcoesFiltro.periodos"
            :icone="calendario19"
          />
        </PopoverFiltros>
        <BotaoAcao variante="contorno-destaque" :icone="baixar19" @click="abrirExportacao">
          Exportar
        </BotaoAcao>
      </div>

      <AbasLinha rotulo="Situação das pendências" :abas="abas" />

      <FiltrosAplicados
        v-if="!semFiltros"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div class="tabela-rolavel">
        <table class="tabela-pendencias">
          <colgroup>
            <col v-for="c in colunas" :key="c.chave" :style="{ width: `${c.largura}px` }" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th v-for="c in colunas" :key="c.chave" scope="col" :aria-sort="ordemDa(c.chave)">
                <button type="button" class="ordenar" @click="ordenarPor(c.chave)">
                  {{ c.rotulo }} <img :src="ordenar12" alt="" />
                </button>
              </th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody v-if="lista.isPending.value" aria-hidden="true">
            <tr v-for="n in 8" :key="n" class="esqueleto-linha">
              <td :colspan="colunas.length + 1">
                <span
                  v-for="(largura, i) in [180, 40, 130, 60, 110, 150, 120, 110]"
                  :key="i"
                  :style="{ width: `${largura}px` }"
                />
              </td>
            </tr>
          </tbody>
          <tbody
            v-else-if="lista.data.value && lista.data.value.totalItens > 0"
            :aria-busy="lista.isFetching.value"
          >
            <tr
              v-for="p in lista.data.value.itens"
              :key="p.id"
              :class="{ destacada: p.id === estado.destaque }"
            >
              <td>
                <span class="associado">
                  <span class="avatar" :class="{ alerta: p.categoria === 'DUPLICIDADE' }">
                    <img
                      :src="
                        p.categoria === 'DUPLICIDADE'
                          ? alerta18
                          : p.tipo === 'PJ'
                            ? predio18
                            : pessoa18
                      "
                      alt=""
                    />
                  </span>
                  <span class="nome-associado">
                    <strong>{{ p.associado }}</strong>
                    <span>{{ p.tipo }}</span>
                  </span>
                </span>
              </td>
              <td class="cortado">{{ p.descricao }}</td>
              <td><SeloCategoria :categoria="p.categoria" /></td>
              <template v-if="abertas">
                <td class="secundario">{{ p.responsavel }}</td>
                <td class="secundario">{{ dataCurta(p.identificadaEm) }}</td>
                <td class="col-acoes">
                  <span class="acoes-linha">
                    <button type="button" class="link-acao" @click="revisar(p)">Revisar</button>
                    <PainelFlutuante
                      :aberto="menuAberto === p.id"
                      :rotulo="`Ações da pendência ${p.descricao} — ${p.associado}`"
                      tipo="menu"
                      :largura="260"
                      :espaco="0"
                      fixo
                      @update:aberto="menuAberto = $event ? p.id : null"
                    >
                      <template #gatilho>
                        <button
                          type="button"
                          class="menu-linha"
                          aria-haspopup="menu"
                          :aria-expanded="menuAberto === p.id"
                          :aria-label="`Mais ações para ${p.descricao} — ${p.associado}`"
                          @click="menuAberto = menuAberto === p.id ? null : p.id"
                        >
                          <img :src="reticencias20" alt="" />
                        </button>
                      </template>
                      <button
                        type="button"
                        role="menuitem"
                        class="item-menu"
                        @click="((menuAberto = null), revisar(p))"
                      >
                        <img :src="revisar18" alt="" />
                        Revisar pendência
                      </button>
                      <RouterLink
                        role="menuitem"
                        class="item-menu"
                        :to="{ name: 'historico-alteracoes', query: { associado: p.associado } }"
                      >
                        <img :src="historico18" alt="" />
                        Ver histórico do associado
                      </RouterLink>
                      <RouterLink
                        role="menuitem"
                        class="item-menu"
                        :to="{ name: 'associados', query: { busca: p.associado } }"
                      >
                        <img :src="cadastro18" alt="" />
                        Ver cadastro
                      </RouterLink>
                    </PainelFlutuante>
                  </span>
                </td>
              </template>
              <template v-else>
                <td class="secundario menor">{{ dataCurta(p.identificadaEm) }}</td>
                <td class="resolvida">{{ p.resolvidaEm ? dataCurta(p.resolvidaEm) : '—' }}</td>
                <td class="secundario menor">{{ p.resolvidaPor }}</td>
                <td class="col-acoes">
                  <RouterLink
                    class="acoes-linha link-acao"
                    :to="{ name: 'historico-alteracoes', query: { pendencia: String(p.id) } }"
                  >
                    Ver detalhes
                    <img :src="setaDireita20" alt="" />
                  </RouterLink>
                </td>
              </template>
            </tr>
          </tbody>
        </table>
      </div>

      <p v-if="lista.isPending.value" class="carregando" role="status">
        <img :src="carregando19" alt="" />
        Carregando pendências…
      </p>
      <div v-else-if="lista.isError.value" class="vazio">
        <EstadoSemResultados
          titulo="Não foi possível carregar as pendências"
          texto="Houve uma falha de comunicação. Nenhum cadastro foi alterado."
          :icone="alerta31"
          tom="erro"
          :escala="0.8"
          acao="Tentar novamente"
          @acao="lista.refetch()"
        />
      </div>
      <template v-else-if="lista.data.value">
        <div v-if="lista.data.value.totalItens === 0" class="vazio">
          <EstadoSemResultados
            :titulo="vazio.titulo"
            :texto="vazio.texto"
            :icone="vazio.icone"
            :acao="vazio.acao"
            :escala="0.8"
            @acao="acaoVazio"
          />
        </div>
        <PaginacaoTabela
          v-else
          :pagina="estado.pagina"
          :total-paginas="lista.data.value.totalPaginas"
          :total-itens="lista.data.value.totalItens"
          :itens-na-pagina="lista.data.value.itens.length"
          :tamanho="estado.tamanho"
          :tamanhos="TAMANHOS_PAGINA_PENDENCIAS"
          :rotulo="
            abertas
              ? lista.data.value.totalItens === 1
                ? 'pendência'
                : 'pendências'
              : 'pendências resolvidas'
          "
          :complemento="complemento"
          @ir="aplicar({ pagina: $event })"
          @tamanho="aplicar({ tamanho: $event })"
        />
      </template>
    </section>

    <footer class="rodape-pendencias">
      <img :src="informacao16" alt="" />
      <span>As pendências cadastrais são independentes da situação do associado.</span>
      <span class="espaco" />
      <span class="nota-dados">Dados ilustrativos</span>
    </footer>

    <PainelRevisao />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar pendências"
      :escopos="escoposExportacao"
      aviso="A exportação inclui apenas pendências que seu perfil pode consultar. Conteúdo de documentos não é exportado."
      :pronta="mensagemPronta"
    >
      <template #secoes>
        <div class="secao-exportacao" role="radiogroup" aria-labelledby="rotulo-situacao">
          <span id="rotulo-situacao" class="rotulo-exportacao">Situação incluída</span>
          <div class="situacoes">
            <CartaoOpcao
              v-for="s in SITUACOES"
              :key="s.valor"
              v-model="situacao"
              :valor="s.valor"
              nome="situacao-exportacao"
              :titulo="s.titulo"
              :descricao="registros(totalDe(s.valor, false))"
            />
          </div>
        </div>
      </template>
    </JanelaExportacao>
  </main>
</template>

<style scoped>
.pagina-pendencias {
  gap: 16px;
  padding-bottom: 16px;
}

.indicadores {
  display: flex;
  gap: 14px;
}

.cartao-lista {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 20px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
}

.barra {
  display: flex;
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.tabela-pendencias {
  width: 100%;
  min-width: 1240px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  line-height: normal;
}

th {
  color: var(--cor-texto);
  padding: 12px 0;
  border-bottom: none;
  background: var(--cor-superficie-2);
  font-size: 13px;
  font-weight: 600;
  text-align: left;
  white-space: nowrap;
}

th:first-child {
  padding-left: 14px;
  border-radius: 8px 0 0 8px;
}

th:last-child {
  padding-right: 60px;
  border-radius: 0 8px 8px 0;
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

.ordenar img,
.avatar img,
.menu-linha img,
.link-acao img,
.carregando img {
  display: block;
  flex-shrink: 0;
}

td {
  padding: 10px 0;
  border-bottom: none;
  font-size: 14px;
  white-space: nowrap;
  vertical-align: middle;
}

/* 12 px entre o cabeçalho e a primeira linha, como o intervalo do cartão na prancha. */
tbody tr:first-child td {
  padding-top: 22px;
}

tbody tr:not(:last-child) td {
  border-bottom: 1px solid var(--cor-borda);
}

td:first-child {
  padding-left: 14px;
}

td:last-child {
  padding-right: 14px;
}

tr.destacada td {
  background: var(--cor-destaque-suave);
}

.associado {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 18px;
  background: var(--cor-destaque-suave);
}

.avatar.alerta {
  background: var(--cor-erro-fundo);
}

.nome-associado {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.nome-associado strong {
  font-size: 14px;
  font-weight: 600;
}

.nome-associado span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.cortado {
  overflow: hidden;
  text-overflow: ellipsis;
}

.secundario {
  color: var(--cor-texto-2);
}

.menor {
  font-size: 13px;
}

.resolvida {
  font-size: 13px;
  font-weight: 500;
}

.col-acoes {
  text-align: right;
}

.acoes-linha {
  display: inline-flex;
  align-items: center;
  gap: 14px;
}

.link-acao {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.menu-linha {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.item-menu {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 16px 9px 12px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  font-weight: 400;
  line-height: normal;
  text-align: left;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
}

/* O primeiro item recebe o foco ao abrir e aparece em cinza, como na prancha OV-P03. */
.item-menu:hover,
.item-menu:focus {
  outline: none;
  background: var(--cor-superficie-2);
}

.item-menu img {
  display: block;
  flex-shrink: 0;
}

.secao-exportacao {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rotulo-exportacao {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  line-height: normal;
}

.situacoes {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.esqueleto-linha td {
  padding: 18px 8px;
  border-bottom: 1px solid var(--cor-borda);
}

.esqueleto-linha:first-child td {
  padding-top: 30px;
}

.esqueleto-linha td span {
  display: inline-block;
  height: 10px;
  margin-right: 24px;
  border-radius: 5px;
  background: var(--cor-fundo);
  vertical-align: middle;
}

.carregando {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin: 0;
  padding-top: 10px;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
}

.vazio {
  display: flex;
  justify-content: center;
  padding: 40px 0;
}

.rodape-pendencias {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}
</style>
