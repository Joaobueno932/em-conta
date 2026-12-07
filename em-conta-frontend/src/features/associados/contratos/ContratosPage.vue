<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoIndicadorFiltro from '@/shared/components/CartaoIndicadorFiltro.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import arquivo20 from '@/shared/assets/figma/arquivo-20-texto2.svg'
import arquivo27 from '@/shared/assets/figma/arquivo-27-destaque.svg'
import arquivo33 from '@/shared/assets/figma/arquivo-33-destaque.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import check27 from '@/shared/assets/figma/check-circulo-27-destaque.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import relogio27 from '@/shared/assets/figma/relogio-27-info.svg'
import setaAbaixo14 from '@/shared/assets/figma/seta-abaixo-14-texto2.svg'
import x27 from '@/shared/assets/figma/x-circulo-27-erro.svg'

import { opcoesDePeriodo, periodoDoValor, rotuloPeriodo } from '../periodos'
import { useHttpClient } from '@/app/injection'

import { dataCurta } from '../simulacao.mock'
import { avisarDownload, copiarLinkDeAssinatura } from './acoes'
import {
  chavesContratos,
  contarParaExportacao,
  listarContratos,
  SITUACOES_DA_ABA,
  TAMANHOS_PAGINA_CONTRATOS,
  TIPOS_DOCUMENTO,
  type AbaContratos,
  type ContratoResumo,
  type FiltroContratos,
  type OrdemContratos,
  type SituacaoAssinatura,
} from './contratos-api'
import JanelaCancelamento from './JanelaCancelamento.vue'
import JanelaDocumento from './JanelaDocumento.vue'
import JanelaSignatarios from './JanelaSignatarios.vue'
import MenuContrato, { type AcaoContrato } from './MenuContrato.vue'
import { SELO_ASSINATURA } from './situacao'

/**
 * Contratos (prancha "📄 Associados — Contratos", CT-01 a CT-06, com os overlays OV-C01 a OV-C12,
 * lidos pelo MCP figma). Os cartões de indicador são as abas da lista; o popover de filtros afina a
 * situação, o documento e o período de criação. Aba, filtros, busca, ordem e página ficam na URL.
 * O menu de cada linha abre o documento, os signatários e o cancelamento. Dados da API
 * (contratos-api.ts).
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

const ABAS: {
  aba: AbaContratos
  rotulo: string
  icone: string
  tom: 'destaque' | 'info' | 'erro'
}[] = [
  { aba: 'todos', rotulo: 'Todos', icone: arquivo27, tom: 'destaque' },
  { aba: 'assinados', rotulo: 'Assinados', icone: check27, tom: 'destaque' },
  { aba: 'aguardando', rotulo: 'Aguardando assinatura', icone: relogio27, tom: 'info' },
  { aba: 'recusados', rotulo: 'Recusados', icone: x27, tom: 'erro' },
]
const TAMANHO_PADRAO = 8

// Situações e documentos do popover, com o valor de cada um na URL.
const SITUACOES: { valor: SituacaoAssinatura; rotulo: string; slug: string }[] = [
  { valor: 'RASCUNHO', rotulo: 'Não enviado', slug: 'rascunho' },
  { valor: 'AGUARDANDO', rotulo: 'Aguardando assinatura', slug: 'aguardando' },
  { valor: 'PARCIAL', rotulo: 'Assinatura parcial', slug: 'parcial' },
  { valor: 'ASSINADO', rotulo: 'Assinado', slug: 'assinado' },
  { valor: 'RECUSADO', rotulo: 'Recusado', slug: 'recusado' },
  { valor: 'CANCELADO', rotulo: 'Cancelada', slug: 'cancelada' },
]
const DOCUMENTOS = TIPOS_DOCUMENTO.map((d, i) => ({
  valor: d,
  rotulo: d,
  slug: ['adesao', 'aditivo', 'cancelamento'][i]!,
}))

const listaDaUrl = <T extends { slug: string; valor: string }>(valor: string, itens: T[]) =>
  valor
    .split(',')
    .map((slug) => itens.find((i) => i.slug === slug)?.valor)
    .filter((v): v is T['valor'] => !!v)

function filtroDaUrl(query: LocationQuery): FiltroContratos {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const dataIso = (valor: unknown) => (/^\d{4}-\d{2}-\d{2}$/.test(texto(valor)) ? texto(valor) : '')
  const aba = texto(query.situacao)
  const ordem = texto(query.ordem)
  const tamanho = inteiro(query.tamanho, TAMANHO_PADRAO)
  return {
    aba: ABAS.some((a) => a.aba === aba) ? (aba as AbaContratos) : 'todos',
    situacoes: listaDaUrl(texto(query.assinatura), SITUACOES) as SituacaoAssinatura[],
    documentos: listaDaUrl(texto(query.documento), DOCUMENTOS),
    de: dataIso(query.de),
    ate: dataIso(query.ate),
    busca: texto(query.busca).slice(0, 100),
    ordem: ordem === 'criado' || ordem === 'concluido' ? ordem : '',
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS_PAGINA_CONTRATOS as readonly number[]).includes(tamanho)
      ? tamanho
      : TAMANHO_PADRAO,
  }
}

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (valor) => (busca.value = valor),
)

const slugsDe = (valores: string[], itens: { valor: string; slug: string }[]) =>
  itens
    .filter((i) => valores.includes(i.valor))
    .map((i) => i.slug)
    .join(',')

function consulta(f: FiltroContratos) {
  return {
    ...(f.aba !== 'todos' ? { situacao: f.aba } : {}),
    ...(f.situacoes.length ? { assinatura: slugsDe(f.situacoes, SITUACOES) } : {}),
    ...(f.documentos.length ? { documento: slugsDe(f.documentos, DOCUMENTOS) } : {}),
    ...(f.de ? { de: f.de } : {}),
    ...(f.ate ? { ate: f.ate } : {}),
    ...(f.busca ? { busca: f.busca } : {}),
    ...(f.ordem ? { ordem: f.ordem } : {}),
    ...(f.pagina ? { pagina: String(f.pagina) } : {}),
    ...(f.tamanho !== TAMANHO_PADRAO ? { tamanho: String(f.tamanho) } : {}),
  }
}

function aplicar(mudancas: Partial<FiltroContratos>) {
  void router.push({ query: consulta({ ...filtro.value, pagina: 0, ...mudancas }) })
}

const lista = useQuery({
  queryKey: computed(() => chavesContratos.lista(filtro.value)),
  queryFn: () => listarContratos(http, filtro.value),
  placeholderData: keepPreviousData,
})
const contagens = computed(() => lista.data.value?.contagens)

function alternarOrdem(coluna: Exclude<OrdemContratos, ''>) {
  aplicar({ ordem: filtro.value.ordem === coluna ? '' : coluna })
}

function abrir(id: number) {
  void router.push({ name: 'contrato', params: { id } })
}

// Popover de filtros (OV-C01): as situações começam pelas da aba escolhida nos cartões.
const filtrosAbertos = ref(false)
const rascunho = ref({
  situacoes: [] as SituacaoAssinatura[],
  documentos: [] as string[],
  periodo: '|',
})

function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    situacoes: f.situacoes.length ? [...f.situacoes] : [...SITUACOES_DA_ABA[f.aba]],
    documentos: [...f.documentos],
    periodo: `${f.de}|${f.ate}`,
  }
}

const mesmaLista = (a: string[], b: string[]) =>
  a.length === b.length && a.every((v) => b.includes(v))

function aplicarFiltros() {
  const { situacoes, documentos, periodo } = rascunho.value
  // Se as situações batem com um cartão, o cartão volta a ser a aba; senão vale a lista.
  const aba = ABAS.find((a) => mesmaLista(SITUACOES_DA_ABA[a.aba], situacoes))?.aba
  aplicar({
    aba: aba ?? 'todos',
    situacoes: aba ? [] : situacoes,
    documentos,
    ...periodoDoValor(periodo),
  })
}

const filtrosAtivos = computed(() => {
  const f = filtro.value
  const rotulos = (valores: string[], itens: { valor: string; rotulo: string }[]) =>
    itens
      .filter((i) => valores.includes(i.valor))
      .map((i) => i.rotulo)
      .join(', ')
  return [
    ...(f.situacoes.length
      ? [{ chave: 'situacoes', rotulo: `Situação: ${rotulos(f.situacoes, SITUACOES)}` }]
      : []),
    ...(f.documentos.length
      ? [{ chave: 'documentos', rotulo: `Documento: ${rotulos(f.documentos, DOCUMENTOS)}` }]
      : []),
    ...(f.de || f.ate
      ? [{ chave: 'periodo', rotulo: `Criado em: ${rotuloPeriodo(f.de, f.ate)}` }]
      : []),
  ]
})
function removerFiltro(chave: string) {
  if (chave === 'periodo') aplicar({ de: '', ate: '' })
  else aplicar({ [chave]: [] })
}
const limparFiltros = () =>
  aplicar({ aba: 'todos', situacoes: [], documentos: [], de: '', ate: '' })

// Menu da linha (OV-C02 a OV-C04) e as janelas que ele abre (OV-C05 a OV-C08).
const menuAberto = ref<number | null>(null)
const janela = ref<{ tipo: 'documento' | 'signatarios' | 'cancelar'; id: number } | null>(null)
const idDa = (tipo: 'documento' | 'signatarios' | 'cancelar') =>
  janela.value?.tipo === tipo ? janela.value.id : null

function acaoDoMenu(c: ContratoResumo, acao: AcaoContrato) {
  if (acao === 'copiar') void copiarLinkDeAssinatura(c.id, null)
  else if (acao === 'baixar') avisarDownload(c)
  else janela.value = { tipo: acao, id: c.id }
}

// Exportação (OV-C09, OV-C10). "Resultados atuais" só vale com busca, aba ou filtro.
const exportarAberta = ref(false)
const escopo = ref('todos')
const totais = useQuery({
  queryKey: computed(() => chavesContratos.exportacao(filtro.value)),
  queryFn: () => contarParaExportacao(http, filtro.value),
  enabled: exportarAberta,
})
const semFiltro = computed(
  () => !filtro.value.busca && filtro.value.aba === 'todos' && !filtrosAtivos.value.length,
)
const registros = (n: number | undefined) =>
  n === undefined ? '… registros' : `${n} ${n === 1 ? 'registro' : 'registros'}`
const escoposExportacao = computed(() => [
  {
    valor: 'todos',
    titulo: 'Todos os contratos',
    descricao: registros(totais.data.value?.todos),
  },
  {
    valor: 'atuais',
    titulo: 'Resultados da busca e dos filtros atuais',
    descricao: semFiltro.value
      ? 'Sem busca ou filtro aplicado'
      : registros(totais.data.value?.atuais),
    desabilitado: semFiltro.value,
  },
])
function abrirExportacao() {
  escopo.value = 'todos'
  exportarAberta.value = true
}
function mensagemPronta(formato: 'csv' | 'xlsx') {
  const n = escopo.value === 'atuais' ? totais.data.value?.atuais : totais.data.value?.todos
  const dia = new Date().toLocaleDateString('pt-BR').replace(/\//g, '-')
  return `Arquivo “contratos-${dia}.${formato}” gerado com ${registros(n ?? 0)}. Download demonstrativo — nenhum arquivo real é baixado no protótipo.`
}
</script>

<template>
  <main class="pagina-conteudo">
    <CabecalhoPagina
      variante="modulo"
      titulo="Contratos"
      subtitulo="Gerencie os contratos dos associados e acompanhe as assinaturas."
    />

    <nav class="indicadores" aria-label="Situação da assinatura">
      <CartaoIndicadorFiltro
        v-for="a in ABAS"
        :key="a.aba"
        :rotulo="a.rotulo"
        :valor="contagens ? contagens[a.aba] : '—'"
        :icone="a.icone"
        :tom="a.tom"
        :selecionado="filtro.aba === a.aba && !filtro.situacoes.length"
        :para="{ query: consulta({ ...filtro, aba: a.aba, situacoes: [], pagina: 0 }) }"
      />
    </nav>

    <section class="cartao-lista" aria-label="Contratos">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar contratos"
          placeholder="Buscar por documento ou associado…"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de contratos"
          :largura="340"
          :contagem="filtrosAtivos.length"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro
            v-model="rascunho.situacoes"
            rotulo="Situação da assinatura"
            :opcoes="SITUACOES"
          />
          <ChipsFiltro v-model="rascunho.documentos" rotulo="Documento" :opcoes="DOCUMENTOS" />
          <CampoEscolhaFiltro
            v-model="rascunho.periodo"
            rotulo="Criado em"
            :opcoes="opcoesDePeriodo(filtro.de, filtro.ate)"
            :icone="calendario19"
          />
        </PopoverFiltros>
        <BotaoAcao :icone="baixar19" @click="abrirExportacao">Exportar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="mais19" :para="{ name: 'contrato-novo' }">
          Novo contrato
        </BotaoAcao>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <AlertaMensagem v-if="lista.isError.value" tipo="erro">
        Não foi possível carregar os contratos.
      </AlertaMensagem>
      <p v-else-if="lista.isPending.value" class="carregando" role="status">
        Carregando contratos…
      </p>
      <template v-else-if="lista.data.value">
        <div class="tabela-rolavel">
          <table class="tabela-contratos">
            <colgroup>
              <col style="width: 272px" />
              <col style="width: 240px" />
              <col style="width: 230px" />
              <col style="width: 110px" />
              <col style="width: 140px" />
              <col style="width: 150px" />
              <col />
            </colgroup>
            <thead>
              <tr>
                <th scope="col">Documento</th>
                <th scope="col">Associado</th>
                <th scope="col">Situação da assinatura</th>
                <th scope="col">Signatários</th>
                <th scope="col" :aria-sort="filtro.ordem === 'criado' ? 'descending' : undefined">
                  <button type="button" class="ordenar" @click="alternarOrdem('criado')">
                    Criado em <img :src="setaAbaixo14" alt="" />
                  </button>
                </th>
                <th
                  scope="col"
                  :aria-sort="filtro.ordem === 'concluido' ? 'descending' : undefined"
                >
                  <button type="button" class="ordenar" @click="alternarOrdem('concluido')">
                    Concluído em <img :src="setaAbaixo14" alt="" />
                  </button>
                </th>
                <th scope="col" class="col-acoes">Ações</th>
              </tr>
            </thead>
            <tbody v-if="lista.data.value.totalItens > 0" :aria-busy="lista.isFetching.value">
              <tr v-for="c in lista.data.value.itens" :key="c.id" @click="abrir(c.id)">
                <td>
                  <span class="documento">
                    <img :src="arquivo20" alt="" />
                    <RouterLink :to="{ name: 'contrato', params: { id: c.id } }" @click.stop>
                      {{ c.documento }}
                    </RouterLink>
                  </span>
                </td>
                <td class="cortado">{{ c.associado }}</td>
                <td>
                  <SeloEstado
                    :rotulo="SELO_ASSINATURA[c.situacao].rotulo"
                    :tom="SELO_ASSINATURA[c.situacao].tom"
                    :icone="SELO_ASSINATURA[c.situacao].icone"
                  />
                </td>
                <td>{{ c.assinaturas }} / {{ c.signatarios }}</td>
                <td>{{ dataCurta(c.criadoEm) }}</td>
                <td>{{ c.concluidoEm ? dataCurta(c.concluidoEm) : '—' }}</td>
                <td class="col-acoes" @click.stop>
                  <MenuContrato
                    :contrato="c"
                    :aberto="menuAberto === c.id"
                    @update:aberto="menuAberto = $event ? c.id : null"
                    @acao="acaoDoMenu(c, $event)"
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="lista.data.value.totalItens === 0" class="vazio">
          <EstadoSemResultados
            titulo="Nenhum contrato encontrado"
            :texto="
              filtro.busca
                ? `Não há documentos para “${filtro.busca}”. Confira o nome do documento ou do associado.`
                : 'Não há contratos nesta situação.'
            "
            :icone="arquivo33"
            :acao="
              filtro.busca ? 'Limpar busca' : filtrosAtivos.length ? 'Limpar filtros' : undefined
            "
            @acao="filtro.busca ? aplicar({ busca: '' }) : limparFiltros()"
          />
        </div>
        <PaginacaoTabela
          v-else
          :pagina="filtro.pagina"
          :total-paginas="lista.data.value.totalPaginas"
          :total-itens="lista.data.value.totalItens"
          :itens-na-pagina="lista.data.value.itens.length"
          :tamanho="filtro.tamanho"
          :tamanhos="TAMANHOS_PAGINA_CONTRATOS"
          rotulo="contratos"
          @ir="aplicar({ pagina: $event })"
          @tamanho="aplicar({ tamanho: $event })"
        />
      </template>
    </section>

    <p class="nota-dados">Dados ilustrativos</p>

    <JanelaDocumento :id="idDa('documento')" @fechar="janela = null" />
    <JanelaSignatarios :id="idDa('signatarios')" @fechar="janela = null" />
    <JanelaCancelamento :id="idDa('cancelar')" @fechar="janela = null" />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar contratos"
      :escopos="escoposExportacao"
      rotulo-escopo="Registros"
      :largura="520"
      :espaco="14"
      :pronta="mensagemPronta"
    />
  </main>
</template>

<style scoped>
.indicadores {
  display: flex;
  gap: 14px;
}

.cartao-lista {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 20px 16px;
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

.documento img,
.ordenar img {
  display: block;
  flex-shrink: 0;
}

.tabela-contratos {
  width: 100%;
  min-width: 1240px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 14px;
  line-height: normal;
}

th {
  color: var(--cor-texto);
  padding: 11px 0;
  border-bottom: none;
  background: var(--cor-superficie-2);
  font-size: 13px;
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

td {
  padding: 12px 0;
  border-bottom: none;
  font-size: 14px;
  white-space: nowrap;
  vertical-align: middle;
}

/* Entre o cabeçalho e a primeira linha há 12 px (gap do cartão na prancha). */
tbody tr:first-child td {
  padding-top: 24px;
}

tbody tr:not(:last-child) td {
  border-bottom: 1px solid var(--cor-borda);
}

td:first-child {
  padding-left: 12px;
}

td:last-child {
  padding-right: 16px;
}

tbody tr {
  cursor: pointer;
}

tbody tr:hover td {
  background: var(--cor-fundo);
}

.documento {
  display: flex;
  align-items: center;
  gap: 12px;
}

.documento a {
  color: inherit;
  font-weight: 400;
  text-decoration: none;
}

.cortado {
  overflow: hidden;
  text-overflow: ellipsis;
}

.col-acoes {
  text-align: right;
}

td.col-acoes {
  line-height: 0;
}

.vazio {
  display: flex;
  justify-content: center;
  padding: 50px 0;
}

.carregando {
  margin: 0;
  padding: 24px 12px;
  color: var(--cor-texto-2);
}
</style>
