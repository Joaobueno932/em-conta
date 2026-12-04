<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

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
import SeletorPeriodo from '@/shared/components/SeletorPeriodo.vue'
import alerta31 from '@/shared/assets/figma/alerta-31-erro.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import busca31 from '@/shared/assets/figma/busca-31-destaque.svg'
import carregando19 from '@/shared/assets/figma/carregando-19-destaque.svg'
import escudo22 from '@/shared/assets/figma/escudo-22-destaque.svg'
import informacao16 from '@/shared/assets/figma/informacao-16-texto2.svg'
import ordenar12 from '@/shared/assets/figma/ordenar-12-texto2.svg'
import setaDireita17 from '@/shared/assets/figma/seta-direita-17-destaque.svg'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'

import { chaves, listarAssociados, type FiltroAssociados } from '../associados-api'
import { chavesCadastro, listarEquipe } from '../cadastro/cadastro-api'
import { dataCurta } from '../simulacao.mock'
import {
  chavesHistoricoGeral,
  consultarHistoricoGeral,
  hojeLocal,
  periodoPadrao,
} from './historico-api'
import {
  TAMANHOS_PAGINA_HISTORICO,
  type AcaoHistorico,
  type CategoriaHistorico,
  type FiltroHistorico,
  type OrigemHistorico,
  type RegistroHistorico,
} from './historico-tipos'
import PainelDetalheAlteracao from './PainelDetalheAlteracao.vue'
import {
  ACOES_HISTORICO,
  CATEGORIAS_HISTORICO,
  chaveDoSlug,
  iniciais,
  opcoesDe,
  ORIGENS_HISTORICO,
} from './rotulos'
import SeloOrigem from './SeloOrigem.vue'

/**
 * Histórico de alterações (prancha "🕘 Associados — Histórico de alterações", HA-01 a HA-08, com os
 * overlays OV-H01 a OV-H05, lidos pelo MCP figma): faixa de rastreabilidade, busca, período,
 * filtros, exportação, categorias em pílulas e a tabela somente leitura. Busca, categoria,
 * filtros, período, ordem, página e o registro aberto (`detalhe`) ficam na URL; `pendencia` destaca
 * os registros de uma pendência resolvida (HA-07, quando as pendências tiverem backend). Os registros
 * vêm de GET /api/v1/historico (historico-api.ts); a busca procura pelo associado, o período é o dia
 * local e só a data e hora ordena. A exportação continua demonstrativa (docs/lacunas-backend.md).
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()
const { data: sessao } = useSessao()
const TAMANHO_PADRAO = 9
const PERIODO_PADRAO = periodoPadrao()
const HOJE = hojeLocal()

interface Estado extends FiltroHistorico {
  pendencia: number | null
}

const dataIso = (valor: string) => (/^\d{4}-\d{2}-\d{2}$/.test(valor) ? valor : '')

function estadoDaUrl(query: LocationQuery): Estado {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tamanho = inteiro(query.tamanho, TAMANHO_PADRAO)
  const pendencia = inteiro(query.pendencia, -1)
  const de = dataIso(texto(query.de)) || PERIODO_PADRAO.de
  const ate = dataIso(texto(query.ate)) || PERIODO_PADRAO.ate
  return {
    busca: texto(query.busca).slice(0, 100),
    categoria: chaveDoSlug(CATEGORIAS_HISTORICO, texto(query.categoria)),
    associado: texto(query.associado),
    autor: texto(query.autor),
    acao: chaveDoSlug(ACOES_HISTORICO, texto(query.acao)),
    origem: chaveDoSlug(ORIGENS_HISTORICO, texto(query.origem)),
    de: de <= ate ? de : ate,
    ate,
    ordem: texto(query.ordem),
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS_PAGINA_HISTORICO as readonly number[]).includes(tamanho)
      ? tamanho
      : TAMANHO_PADRAO,
    pendencia: pendencia > 0 ? pendencia : null,
  }
}

const estado = computed(() => estadoDaUrl(route.query))
const filtro = computed<FiltroHistorico>(() => {
  const e = estado.value
  return {
    busca: e.busca,
    categoria: e.categoria,
    associado: e.associado,
    autor: e.autor,
    acao: e.acao,
    origem: e.origem,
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
    ...(e.busca ? { busca: e.busca } : {}),
    ...(e.categoria ? { categoria: CATEGORIAS_HISTORICO[e.categoria].slug } : {}),
    ...(e.associado ? { associado: e.associado } : {}),
    ...(e.autor ? { autor: e.autor } : {}),
    ...(e.acao ? { acao: ACOES_HISTORICO[e.acao].slug } : {}),
    ...(e.origem ? { origem: ORIGENS_HISTORICO[e.origem].slug } : {}),
    ...(e.de && e.de !== PERIODO_PADRAO.de ? { de: e.de } : {}),
    ...(e.ate && e.ate !== PERIODO_PADRAO.ate ? { ate: e.ate } : {}),
    ...(e.ordem ? { ordem: e.ordem } : {}),
    ...(e.pagina ? { pagina: String(e.pagina) } : {}),
    ...(e.tamanho && e.tamanho !== TAMANHO_PADRAO ? { tamanho: String(e.tamanho) } : {}),
    ...(e.pendencia ? { pendencia: String(e.pendencia) } : {}),
  }
}

function aplicar(mudancas: Partial<Estado>) {
  void router.push({
    query: consulta({ ...estado.value, pagina: 0, pendencia: null, ...mudancas }),
  })
}

const lista = useQuery({
  queryKey: computed(() => chavesHistoricoGeral.lista(filtro.value)),
  queryFn: () => consultarHistoricoGeral(http, filtro.value),
  placeholderData: keepPreviousData,
})

// Categorias em pílulas (HA-01, HA-02): "Todos os registros" e uma por categoria.
const pilulas = computed(() =>
  [
    { rotulo: 'Todos os registros', categoria: '' as const },
    ...opcoesDe(CATEGORIAS_HISTORICO).map((o) => ({ rotulo: o.rotulo, categoria: o.valor })),
  ].map((p) => ({
    ...p,
    ativa: estado.value.categoria === p.categoria,
    para: {
      query: consulta({ ...estado.value, categoria: p.categoria, pagina: 0, pendencia: null }),
    },
  })),
)

// Filtros do popover (OV-H01): a categoria é a mesma das pílulas e não entra na contagem.
const filtrosAbertos = ref(false)
const rascunho = ref({
  associado: '',
  autor: '',
  categoria: '' as CategoriaHistorico | '',
  acao: '' as AcaoHistorico | '',
  origem: '' as OrigemHistorico | '',
})
// Opções do popover: os associados (os 100 primeiros por nome) e a equipe ativa.
const FILTRO_ASSOCIADOS: FiltroAssociados = {
  busca: '',
  tipo: '',
  ordenacao: 'NOME',
  pagina: 0,
  tamanho: 100,
}
const associadosDoFiltro = useQuery({
  queryKey: chaves.lista(FILTRO_ASSOCIADOS),
  queryFn: () => listarAssociados(http, FILTRO_ASSOCIADOS),
  enabled: filtrosAbertos,
})
const equipe = useQuery({
  queryKey: chavesCadastro.equipe,
  queryFn: () => listarEquipe(http),
  enabled: computed(() => temPermissao(sessao.value, 'equipe:consultar')),
})
const opcoes = computed(() => ({
  associados: [
    { valor: '', rotulo: 'Todos os associados' },
    ...(associadosDoFiltro.data.value?.itens ?? []).map((a) => ({
      valor: String(a.id),
      rotulo: a.nome,
    })),
  ],
  autores: [
    { valor: '', rotulo: 'Todos' },
    ...(equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome })),
  ],
}))
const nomeDaOpcao = (lista: { valor: string; rotulo: string }[], valor: string) =>
  lista.find((o) => o.valor === valor)?.rotulo ?? `#${valor}`

function abrirFiltros() {
  const e = estado.value
  rascunho.value = {
    associado: e.associado,
    autor: e.autor,
    categoria: e.categoria,
    acao: e.acao,
    origem: e.origem,
  }
}

const filtrosAtivos = computed(() => {
  const e = estado.value
  return [
    ...(e.associado
      ? [
          {
            chave: 'associado',
            rotulo: `Associado: ${nomeDaOpcao(opcoes.value.associados, e.associado)}`,
          },
        ]
      : []),
    ...(e.autor
      ? [{ chave: 'autor', rotulo: `Realizado por: ${nomeDaOpcao(opcoes.value.autores, e.autor)}` }]
      : []),
    ...(e.acao ? [{ chave: 'acao', rotulo: `Ação: ${ACOES_HISTORICO[e.acao].rotulo}` }] : []),
    ...(e.origem
      ? [{ chave: 'origem', rotulo: `Origem: ${ORIGENS_HISTORICO[e.origem].rotulo}` }]
      : []),
  ]
})
const removerFiltro = (chave: string) => aplicar({ [chave]: '' })
const limparFiltros = () => aplicar({ associado: '', autor: '', acao: '', origem: '' })

// A primeira coluna soma os 14 px de respiro da linha aos 160 px da célula. Só a data e hora ordena
// (a consulta da API ordena pelo instante).
const COLUNAS = [
  { chave: 'em', rotulo: 'Data e hora', largura: 174, ordenavel: true },
  { chave: 'associado', rotulo: 'Associado', largura: 240, ordenavel: false },
  { chave: 'alteracao', rotulo: 'Alteração', largura: 290, ordenavel: false },
  { chave: 'autor', rotulo: 'Realizado por', largura: 200, ordenavel: false },
  { chave: 'origem', rotulo: 'Origem', largura: 140, ordenavel: false },
]

// Sem ordem escolhida, os mais recentes vêm primeiro (a "Data e hora" decrescente).
function ordenarPor(chave: string) {
  const atual = estado.value.ordem || '-em'
  const proxima = atual === chave ? `-${chave}` : atual === `-${chave}` ? '' : chave
  aplicar({ ordem: proxima === '-em' ? '' : proxima })
}
const ordemDa = (chave: string) => {
  const atual = estado.value.ordem || '-em'
  return atual === chave ? 'ascending' : atual === `-${chave}` ? 'descending' : undefined
}

const dataHoraLinha = (iso: string) => `${dataCurta(iso)} ${iso.slice(11, 16)}`
const automatico = (r: RegistroHistorico) => r.origem !== 'MANUAL'

const vazio = computed(() => {
  const e = estado.value
  if (e.busca)
    return {
      texto: `Não há alterações para “${e.busca}” no período selecionado.`,
      acao: 'Limpar busca',
    }
  return {
    texto: 'Não há alterações com a categoria e os filtros atuais no período selecionado.',
    acao: filtrosAtivos.value.length || e.categoria ? 'Limpar filtros' : undefined,
  }
})

function acaoVazio() {
  if (estado.value.busca) aplicar({ busca: '' })
  else aplicar({ categoria: '', associado: '', autor: '', acao: '', origem: '' })
}

function abrir(r: RegistroHistorico) {
  void router.push({ query: { ...route.query, detalhe: String(r.id) } })
}

// Exportação (OV-H04, OV-H05): os totais vêm da API (o da tabela e o sem filtros); o arquivo ainda
// é demonstrativo.
const exportarAberta = ref(false)
const escopo = ref('atuais')
const semFiltros = computed<FiltroHistorico>(() => ({
  busca: '',
  categoria: '',
  associado: '',
  autor: '',
  acao: '',
  origem: '',
  de: '',
  ate: '',
  ordem: '',
  pagina: 0,
  tamanho: 1,
}))
const todos = useQuery({
  queryKey: computed(() => chavesHistoricoGeral.lista(semFiltros.value)),
  queryFn: () => consultarHistoricoGeral(http, semFiltros.value),
  enabled: exportarAberta,
})
const totais = computed(() => ({
  atuais: lista.data.value?.totalItens,
  todos: todos.data.value?.totalItens,
}))
const periodoCurto = computed(
  () => `${dataCurta(estado.value.de).slice(0, 5)}–${dataCurta(estado.value.ate)}`,
)
const escopos = computed(() => {
  const n = totais.value.atuais
  const quantos = n === undefined ? '…' : `${n} ${n === 1 ? 'registro' : 'registros'}`
  return [
    {
      valor: 'atuais',
      titulo: 'Resultados da busca, categoria e filtros atuais',
      descricao: `${quantos} no período ${periodoCurto.value} — todas as páginas`,
    },
    {
      valor: 'todos',
      titulo: 'Todos os registros autorizados',
      descricao: 'Sem busca, categoria ou filtros; limitado ao que seu perfil pode consultar',
    },
  ]
})

function abrirExportacao() {
  escopo.value = 'atuais'
  exportarAberta.value = true
}

function mensagemPronta(formato: 'csv' | 'xlsx') {
  const n = (escopo.value === 'todos' ? totais.value.todos : totais.value.atuais) ?? 0
  const dia = HOJE.split('-').reverse().join('-')
  return `“historico-alteracoes-${dia}.${formato}” gerado com ${n} ${n === 1 ? 'registro' : 'registros'}. Download demonstrativo.`
}
</script>

<template>
  <main class="pagina-conteudo pagina-historico">
    <CabecalhoPagina
      variante="modulo"
      titulo="Histórico de alterações"
      subtitulo="Consulte o que mudou, quem realizou a alteração e quando."
    />

    <p class="faixa-rastreabilidade">
      <span class="circulo-escudo"><img :src="escudo22" alt="" /></span>
      Rastreabilidade das alterações de associados, unidades consumidoras, contratos e documentos.
      Registros somente leitura.
    </p>

    <section class="cartao-lista" aria-label="Registros do histórico">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar no histórico"
          placeholder="Buscar por associado (nome ou CPF/CNPJ)…"
          :largura="560"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <SeletorPeriodo
          :de="estado.de"
          :ate="estado.ate"
          :hoje="HOJE"
          nota="Horário de referência: o do seu navegador"
          @aplicar="aplicar($event)"
        />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros do histórico"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por associado, usuário, categoria, ação e origem"
          @abrir="abrirFiltros"
          @aplicar="aplicar({ ...rascunho })"
          @limpar="aplicar({ categoria: '', associado: '', autor: '', acao: '', origem: '' })"
        >
          <CampoEscolhaFiltro
            v-model="rascunho.associado"
            rotulo="Associado"
            :opcoes="opcoes.associados"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.autor"
            rotulo="Usuário ou sistema"
            :opcoes="opcoes.autores"
          />
          <ChipsFiltro
            v-model="rascunho.categoria"
            rotulo="Categoria"
            :opcoes="opcoesDe(CATEGORIAS_HISTORICO)"
          />
          <ChipsFiltro
            v-model="rascunho.acao"
            rotulo="Tipo de ação"
            :opcoes="opcoesDe(ACOES_HISTORICO)"
          />
          <ChipsFiltro
            v-model="rascunho.origem"
            rotulo="Origem"
            :opcoes="opcoesDe(ORIGENS_HISTORICO)"
          />
        </PopoverFiltros>
        <BotaoAcao variante="contorno-destaque" :icone="baixar19" @click="abrirExportacao">
          Exportar
        </BotaoAcao>
      </div>

      <nav class="pilulas" aria-label="Categorias do histórico">
        <RouterLink
          v-for="p in pilulas"
          :key="p.rotulo"
          :to="p.para"
          class="pilula"
          :class="{ ativa: p.ativa }"
          :aria-current="p.ativa ? 'true' : undefined"
        >
          {{ p.rotulo }}
        </RouterLink>
      </nav>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div class="tabela-rolavel">
        <table class="tabela-historico">
          <colgroup>
            <col v-for="c in COLUNAS" :key="c.chave" :style="{ width: `${c.largura}px` }" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th
                v-for="c in COLUNAS"
                :key="c.chave"
                scope="col"
                :aria-sort="c.ordenavel ? ordemDa(c.chave) : undefined"
              >
                <button
                  v-if="c.ordenavel"
                  type="button"
                  class="ordenar"
                  @click="ordenarPor(c.chave)"
                >
                  {{ c.rotulo }} <img :src="ordenar12" alt="" />
                </button>
                <span v-else class="ordenar">{{ c.rotulo }}</span>
              </th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody v-if="lista.isPending.value" aria-hidden="true">
            <tr v-for="n in 9" :key="n" class="esqueleto-linha">
              <td :colspan="COLUNAS.length + 1">
                <span
                  v-for="(largura, i) in [120, 36, 150, 170, 36, 110, 90, 110]"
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
              v-for="r in lista.data.value.itens"
              :key="r.id"
              :class="{ destacada: estado.pendencia !== null && r.pendencia === estado.pendencia }"
              @click="abrir(r)"
            >
              <td>{{ dataHoraLinha(r.em) }}</td>
              <td>
                <span class="pessoa">
                  <span class="avatar avatar--associado" aria-hidden="true">
                    {{ r.iniciais ?? iniciais(r.associado) }}
                  </span>
                  <span class="nome-associado">
                    <strong>{{ r.associado }}</strong>
                    <span>{{ r.tipo }}</span>
                  </span>
                </span>
              </td>
              <td>
                <span class="alteracao">
                  <span class="cortado">{{ r.titulo }}</span>
                  <span class="complemento cortado">{{ r.complemento }}</span>
                </span>
              </td>
              <td>
                <span class="pessoa pessoa--autor">
                  <span
                    class="avatar avatar--autor"
                    :class="{ neutro: automatico(r) }"
                    aria-hidden="true"
                  >
                    {{ iniciais(r.autor) }}
                  </span>
                  <span class="cortado">{{ r.autor }}</span>
                </span>
              </td>
              <td><SeloOrigem :origem="r.origem" /></td>
              <td class="col-acoes">
                <button
                  type="button"
                  class="link-acao"
                  :aria-label="`Ver detalhes: ${r.titulo} — ${r.associado}, ${dataHoraLinha(r.em)}`"
                  @click.stop="abrir(r)"
                >
                  Ver detalhes
                  <img :src="setaDireita17" alt="" />
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <p v-if="lista.isPending.value" class="carregando" role="status">
        <img :src="carregando19" alt="" />
        Carregando histórico…
      </p>
      <div v-else-if="lista.isError.value" class="vazio">
        <EstadoSemResultados
          titulo="Não foi possível carregar o histórico"
          texto="Falha de comunicação. Tente novamente em instantes."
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
            titulo="Nenhum registro encontrado"
            :texto="vazio.texto"
            :icone="busca31"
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
          :tamanhos="TAMANHOS_PAGINA_HISTORICO"
          :rotulo="lista.data.value.totalItens === 1 ? 'registro' : 'registros'"
          @ir="aplicar({ pagina: $event, pendencia: estado.pendencia })"
          @tamanho="aplicar({ tamanho: $event })"
        />
      </template>
    </section>

    <footer class="rodape-historico">
      <img :src="informacao16" alt="" />
      <span
        >As alterações são registradas automaticamente e não podem ser editadas ou apagadas.</span
      >
    </footer>

    <PainelDetalheAlteracao />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar histórico"
      :escopos="escopos"
      aviso="O arquivo é somente leitura e não inclui conteúdo de documentos, CPF completo ou credenciais."
      :pronta="mensagemPronta"
    />
  </main>
</template>

<style scoped>
.pagina-historico {
  gap: 14px;
  padding-bottom: 16px;
}

.faixa-rastreabilidade {
  display: flex;
  align-items: center;
  gap: 14px;
  margin: 0;
  padding: 12px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-faixa-informativa);
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.circulo-escudo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 20px;
  background: var(--cor-destaque-suave);
}

.circulo-escudo img,
.ordenar img,
.link-acao img,
.carregando img {
  display: block;
  flex-shrink: 0;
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

.pilulas {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.pilula {
  padding: 7px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 18px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
  text-decoration: none;
}

.pilula.ativa {
  border-color: var(--cor-destaque-forte);
  background: var(--cor-destaque-forte);
  color: #fff;
}

.tabela-historico {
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
  padding-right: 40px;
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

td {
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  font-size: 14px;
  white-space: nowrap;
  vertical-align: middle;
}

/* 12 px entre o cabeçalho e a primeira linha, como o intervalo do cartão na prancha. */
tbody tr:first-child td {
  padding-top: 21px;
}

td:first-child {
  padding-left: 14px;
}

td:last-child {
  padding-right: 14px;
}

tbody tr:not(.esqueleto-linha) {
  cursor: pointer;
}

tbody tr:not(.esqueleto-linha, .destacada):hover td {
  background: var(--cor-fundo);
}

tr.destacada td {
  background: var(--cor-destaque-suave);
}

/* Registros destacados em sequência formam um bloco só, sem a linha entre eles (HA-07). */
tr.destacada:has(+ tr.destacada) td {
  border-bottom-color: transparent;
}

/* Nas linhas destacadas (HA-07), avatar e selo ficam sem fundo próprio. */
tr.destacada .avatar,
tr.destacada :deep(.selo-origem) {
  background: transparent;
}

.pessoa {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.pessoa--autor {
  gap: 10px;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-weight: 500;
}

.avatar--associado {
  width: 35px;
  height: 35px;
  font-size: 11.9px;
}

.avatar--autor {
  width: 32px;
  height: 32px;
  font-size: 10.88px;
}

.avatar.neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.nome-associado,
.alteracao {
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

.complemento {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.cortado {
  overflow: hidden;
  text-overflow: ellipsis;
}

.col-acoes {
  text-align: right;
}

.link-acao {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.esqueleto-linha td {
  padding: 17px 8px;
}

.esqueleto-linha:first-child td {
  padding-top: 29px;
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

.rodape-historico {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}
</style>
