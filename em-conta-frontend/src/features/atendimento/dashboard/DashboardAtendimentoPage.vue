<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import alvo24 from '@/shared/assets/figma/alvo-24-destaque.svg'
import arquivo24 from '@/shared/assets/figma/arquivo-24-destaque.svg'
import atualizar17 from '@/shared/assets/figma/atualizar-17-texto2.svg'
import baixar24 from '@/shared/assets/figma/baixar-24-destaque.svg'
import busca17 from '@/shared/assets/figma/busca-17-texto2.svg'
import calendario18 from '@/shared/assets/figma/calendario-18-texto.svg'
import checkCirculo24 from '@/shared/assets/figma/check-circulo-24-destaque.svg'
import conversa24 from '@/shared/assets/figma/conversa-24-destaque.svg'
import fone24 from '@/shared/assets/figma/fone-24-destaque.svg'
import moeda24 from '@/shared/assets/figma/moeda-24-destaque.svg'
import pessoas24 from '@/shared/assets/figma/pessoas-24-destaque.svg'
import ponto10 from '@/shared/assets/figma/ponto-10-destaque.svg'
import ponto12 from '@/shared/assets/figma/ponto-12-destaque.svg'
import ponto12Cinza from '@/shared/assets/figma/ponto-12-cinza.svg'
import ponto8 from '@/shared/assets/figma/ponto-8-destaque.svg'
import ponto8Cinza from '@/shared/assets/figma/ponto-8-texto3.svg'
import relogio24 from '@/shared/assets/figma/relogio-24-destaque.svg'
import responder24 from '@/shared/assets/figma/responder-24-destaque.svg'
import seta17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import setaDireita17 from '@/shared/assets/figma/seta-direita-17-destaque.svg'
import setaEsquerda24 from '@/shared/assets/figma/seta-esquerda-24-texto.svg'
import tendencia24 from '@/shared/assets/figma/tendencia-24-destaque.svg'
import AbasLinha from '@/shared/components/AbasLinha.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'

import { iniciais, ROTULO_PRESENCA } from '../atendimento-api'
import { listarCadastro } from '../classificacoes-api'
import BarrasVolume from './BarrasVolume.vue'
import CartaoEstatistica from './CartaoEstatistica.vue'
import {
  obterResultadoComercial,
  ROTULO_ORIGEM_COMERCIAL,
  type RecorteComercial,
} from '@/features/funil/comercial-api'
import { opcoesInstituicoes } from '@/features/usinas/usinas-api'

import { arredondar, MESES, mesCorrente, porcento, reais } from './dashboard-formatos'
import {
  barras,
  chavesIndicadores,
  duracao,
  indicadoresAoVivo,
  indicadoresPeriodo,
  marcas,
  periodoPadrao,
} from './indicadores-api'
import GraficoLinha from './GraficoLinha.vue'
import JanelaExportarDashboard from './JanelaExportarDashboard.vue'
import ListaRanking from './ListaRanking.vue'

/**
 * Dashboard de atendimento (📊 DA-01..DA-04, lidos pelo MCP figma), aberto por "Ver opções" no
 * Atendimento. Quatro abas na URL (?aba=): Visão geral, Ao vivo, Dados históricos e Comercial;
 * filtros de setor e período; Exportar abre o modal de exportação. Ao vivo e Dados históricos vêm
 * de GET /atendimento/indicadores (ver indicadores-api.ts para as definições de espera, 1ª resposta e
 * duração). O bloco Comercial vem de GET /comercial/resultado (M13): contratos assinados, recebido
 * na 1ª cobrança (principal, sem juros e multa), meta da equipe nesse indicador, rankings e as
 * comissões do mês com o percentual vigente. O filtro de instituição do protótipo não se aplica ao atendimento (decisão
 * pendente) e não aparece.
 */
type Aba = 'visao-geral' | 'ao-vivo' | 'historico' | 'comercial'
const ABAS: { valor: Aba; rotulo: string }[] = [
  { valor: 'visao-geral', rotulo: 'Visão geral' },
  { valor: 'ao-vivo', rotulo: 'Ao vivo' },
  { valor: 'historico', rotulo: 'Dados históricos' },
  { valor: 'comercial', rotulo: 'Comercial' },
]
const EXPORTACOES: Record<Aba, { titulo: string; arquivo: string; registros: number }> = {
  'visao-geral': {
    titulo: 'Exportar dados de atendimento gerais',
    arquivo: 'dados-atendimentos-gerais',
    registros: 128,
  },
  'ao-vivo': {
    titulo: 'Exportar dados de atendimento ao vivo',
    arquivo: 'dados-atendimentos-ao-vivo',
    registros: 15,
  },
  historico: {
    titulo: 'Exportar dados históricos de atendimento',
    arquivo: 'dados-atendimentos-historicos',
    registros: 248,
  },
  comercial: {
    titulo: 'Exportar dados comerciais',
    arquivo: 'dados-comerciais',
    registros: 129,
  },
}

const route = useRoute()
const http = useHttpClient()
const aba = computed<Aba>(() =>
  ABAS.some((a) => a.valor === route.query.aba) ? (route.query.aba as Aba) : 'visao-geral',
)
const abas = computed(() =>
  ABAS.map((a) => ({
    rotulo: a.rotulo,
    para: { name: 'atendimento-dashboard', query: { aba: a.valor } },
    ativa: a.valor === aba.value,
  })),
)

// ------------------------------------------------------------------ filtros
const setor = ref<number | null>(null)
const setores = useQuery({
  queryKey: ['atendimento', 'indicadores', 'setores'],
  queryFn: () => listarCadastro(http, 'setores', 'TODOS'),
})
const padrao = periodoPadrao()
const de = ref(padrao.de)
const ate = ref(padrao.ate)
const AGORA = mesCorrente()
const mes = ref(AGORA.mes)
const ano = ref(AGORA.ano)
const periodoAberto = ref(false)
const mesAberto = ref(false)
const mesCardAberto = ref(false)
const paraTela = (iso: string) => (iso ? iso.split('-').reverse().join('/') : '—')
const rotuloPeriodo = computed(() => `${paraTela(de.value)} – ${paraTela(ate.value)}`)
const rotuloMes = computed(() => `${MESES[mes.value]} ${ano.value}`)
const mesCurto = computed(() => `${MESES[mes.value]!.slice(0, 3).toLowerCase()}/${ano.value}`)
const mesFuturo = (m: number) => ano.value > AGORA.ano || (ano.value === AGORA.ano && m > AGORA.mes)
function escolherMes(m: number, fechar: () => void) {
  mes.value = m
  fechar()
}
function limparPeriodo() {
  de.value = padrao.de
  ate.value = padrao.ate
  mes.value = AGORA.mes
  ano.value = AGORA.ano
}
const nomeSetor = computed(
  () => setores.data.value?.itens.find((s) => s.id === setor.value)?.nome ?? null,
)
const resumoFiltros = computed(() => (nomeSetor.value ? `Setor: ${nomeSetor.value}` : ''))

const exportando = ref(false)

// ------------------------------------------------------------------ indicadores
const aoVivo = useQuery({
  queryKey: computed(() => chavesIndicadores.aoVivo(setor.value)),
  queryFn: () => indicadoresAoVivo(http, setor.value),
  refetchInterval: 30_000,
  placeholderData: keepPreviousData,
})
const periodo = useQuery({
  queryKey: computed(() => chavesIndicadores.periodo(de.value, ate.value, setor.value)),
  queryFn: () => indicadoresPeriodo(http, de.value, ate.value, setor.value),
  enabled: computed(() => !!de.value && !!ate.value && de.value <= ate.value),
  placeholderData: keepPreviousData,
})
const vivo = computed(() => aoVivo.data.value)
const hist = computed(() => periodo.data.value)
const atualizadoEm = computed(() => {
  const quando = vivo.value?.calculadoEm
  if (!quando) return 'Carregando…'
  const d = new Date(quando)
  const dois = (n: number) => String(n).padStart(2, '0')
  return `Dados atualizados em ${d.toLocaleDateString('pt-BR')} às ${dois(d.getHours())}:${dois(d.getMinutes())}`
})
function atualizar() {
  void aoVivo.refetch()
  void periodo.refetch()
}

// ------------------------------------------------------------------ dados
const HORAS = Array.from({ length: 24 }, (_, i) => `${String(i).padStart(2, '0')}h`)
const porHoraHoje = computed(() => vivo.value?.abertosHojePorHora ?? Array(24).fill(0))
const porHoraPeriodo = computed(() => hist.value?.finalizadosPorHoraDeAbertura ?? Array(24).fill(0))
const filaVisao = ref('espera')
const SEGMENTOS = [
  { valor: 'espera', rotulo: 'Em espera' },
  { valor: 'andamento', rotulo: 'Em andamento' },
]
const barrasFila = computed(() =>
  barras(filaVisao.value === 'espera' ? vivo.value?.esperaPorSetor : vivo.value?.andamentoPorSetor),
)
const sufixoFila = computed(() => (filaVisao.value === 'espera' ? 'em espera' : 'em andamento'))

const buscaEquipe = ref('')
const buscaDesempenho = ref('')
const contem = (nome: string, termo: string) =>
  nome.toLowerCase().includes(termo.trim().toLowerCase())
const equipe = computed(() =>
  (vivo.value?.equipe ?? []).map((a) => ({
    ...a,
    ausente: a.presenca !== 'DISPONIVEL',
    status: ROTULO_PRESENCA[a.presenca],
    tempo: a.maisAntigoDesde
      ? duracao((Date.parse(vivo.value!.calculadoEm) - Date.parse(a.maisAntigoDesde)) / 1000)
      : '—',
  })),
)
const equipeFiltrada = computed(() => equipe.value.filter((p) => contem(p.nome, buscaEquipe.value)))
const desempenhoFiltrado = computed(() =>
  (hist.value?.desempenho ?? []).filter((p) => contem(p.nome, buscaDesempenho.value)),
)
const distribuicao = computed(() => {
  const total = Math.max(1, equipe.value.length)
  return [
    {
      rotulo: 'Disponíveis',
      valor: equipe.value.filter((p) => !p.ausente).length,
      cinza: false,
    },
    {
      rotulo: 'Com atendimento',
      valor: equipe.value.filter((p) => p.emAndamento > 0).length,
      cinza: false,
    },
    {
      rotulo: 'Ocupados',
      valor: equipe.value.filter((p) => p.presenca === 'OCUPADO').length,
      cinza: true,
    },
    {
      rotulo: 'Ausentes',
      valor: equipe.value.filter((p) => p.presenca === 'AUSENTE').length,
      cinza: true,
    },
  ].map((d) => ({ ...d, largura: `${(d.valor / total) * 100}%` }))
})
const registrosExportacao = computed<Record<Aba, number>>(() => ({
  'visao-geral': (vivo.value?.emEspera ?? 0) + (vivo.value?.emAndamento ?? 0),
  'ao-vivo': (vivo.value?.emEspera ?? 0) + (vivo.value?.emAndamento ?? 0),
  historico: hist.value?.finalizados ?? 0,
  comercial: comercial.value.contratos,
}))

// ------------------------------------------------------------------ comercial (M13)
const competencia = computed(() => `${ano.value}-${String(mes.value + 1).padStart(2, '0')}`)
// Recorte por origem (Em Conta ou histórico do GDASH) e investidor, aceitos por /comercial/resultado.
const recorte = ref<RecorteComercial>({ origem: '', instituicaoId: '' })
const investidores = useQuery({
  queryKey: ['instituicoes', 'opcoes', true],
  queryFn: () => opcoesInstituicoes(http, true),
})
const resultado = useQuery({
  queryKey: computed(() => ['comercial', 'resultado', competencia.value, { ...recorte.value }]),
  queryFn: () => obterResultadoComercial(http, competencia.value, recorte.value),
  placeholderData: keepPreviousData,
})
const comercial = computed(() => {
  const r = resultado.data.value
  return {
    contratos: r?.contratos ?? 0,
    valor: r?.recebido ?? 0,
    meta: r?.meta ?? null,
    percentual: r?.percentualComissao ?? null,
    rankingValor: (r?.rankingValor ?? []).map((x) => ({ nome: x.pessoa.nome, valor: x.valor })),
    rankingQuantidade: (r?.rankingQuantidade ?? []).map((x) => ({
      nome: x.pessoa.nome,
      valor: x.valor,
    })),
  }
})
const reaisOu = (v: number | null) => (v == null ? '—' : reais(v))
const falta = computed(() =>
  comercial.value.meta == null
    ? null
    : arredondar(Math.max(0, comercial.value.meta - comercial.value.valor)),
)
const atingido = computed(() =>
  comercial.value.meta ? porcento(comercial.value.valor, comercial.value.meta) : '—',
)
const larguraMeta = computed(() =>
  comercial.value.meta
    ? `${Math.min(100, (comercial.value.valor / comercial.value.meta) * 100)}%`
    : '0%',
)
const faltaDaMeta = computed(() =>
  comercial.value.meta ? `${porcento(falta.value ?? 0, comercial.value.meta)} da meta` : 'sem meta',
)
const rotuloPercentual = computed(() =>
  comercial.value.percentual == null ? 'percentual não definido' : `${comercial.value.percentual}%`,
)
const comissoes = computed(() =>
  (resultado.data.value?.comissoes ?? []).map((c) => ({
    nome: c.vendedor.nome,
    associados: c.associados,
    recebido: c.recebido,
    comissao: c.comissao,
  })),
)
const totalComissoes = computed(() =>
  arredondar(comissoes.value.reduce((s, c) => s + c.comissao, 0)),
)
const totalRecebido = computed(() =>
  arredondar(comissoes.value.reduce((s, c) => s + c.recebido, 0)),
)
const totalAssociados = computed(() => comissoes.value.reduce((s, c) => s + c.associados, 0))
const totalQuantidade = computed(() =>
  comercial.value.rankingQuantidade.reduce((s, r) => s + r.valor, 0),
)
</script>

<template>
  <main class="pagina pagina--area-util dashboard">
    <header class="cabecalho-dash">
      <RouterLink
        :to="{ name: 'atendimento' }"
        class="voltar"
        aria-label="Voltar ao atendimento"
        title="Voltar ao atendimento"
      >
        <img :src="setaEsquerda24" alt="" width="24" height="24" />
      </RouterLink>
      <div class="titulos">
        <h1>Dashboard de atendimento</h1>
        <p>Acompanhe a operação e os resultados da equipe.</p>
      </div>
      <div class="filtros-dash">
        <label class="seletor-dash">
          <span class="visualmente-oculto">Setor</span>
          <select v-model="setor" class="select-dash" aria-label="Setor">
            <option :value="null">Todos os setores</option>
            <option v-for="s in setores.data.value?.itens ?? []" :key="s.id" :value="s.id">
              {{ s.nome }}
            </option>
          </select>
        </label>
        <span v-if="aba === 'ao-vivo'" class="seletor-dash tempo-real">
          <img :src="ponto10" alt="" width="10" height="10" />
          Tempo real
        </span>
        <PainelFlutuante
          v-else-if="aba === 'comercial'"
          v-model:aberto="mesAberto"
          rotulo="Filtro por período"
          :largura="224"
          :espaco="10"
        >
          <template #gatilho>
            <button
              type="button"
              class="seletor-dash"
              aria-haspopup="dialog"
              :aria-expanded="mesAberto"
              @click="mesAberto = !mesAberto"
            >
              <img :src="calendario18" alt="" width="18" height="18" />
              {{ rotuloMes }}
              <img :src="seta17" alt="" width="17" height="17" />
            </button>
          </template>
          <template #default="{ fechar }">
            <label class="campo-popover">
              <span>Ano</span>
              <select v-model.number="ano">
                <option :value="2025">2025</option>
                <option :value="2026">2026</option>
              </select>
            </label>
            <div class="meses">
              <button
                v-for="(m, i) in MESES"
                :key="m"
                type="button"
                :aria-pressed="i === mes"
                :disabled="mesFuturo(i)"
                @click="escolherMes(i, fechar)"
              >
                {{ m }}
              </button>
            </div>
            <div class="rodape-popover">
              <button type="button" class="limpar" @click="limparPeriodo">Limpar filtros</button>
            </div>
          </template>
        </PainelFlutuante>
        <PainelFlutuante
          v-else
          v-model:aberto="periodoAberto"
          rotulo="Filtro por período"
          :largura="358"
          :espaco="10"
        >
          <template #gatilho>
            <button
              type="button"
              class="seletor-dash"
              aria-haspopup="dialog"
              :aria-expanded="periodoAberto"
              @click="periodoAberto = !periodoAberto"
            >
              <img :src="calendario18" alt="" width="18" height="18" />
              {{ rotuloPeriodo }}
              <img :src="seta17" alt="" width="17" height="17" />
            </button>
          </template>
          <div class="de-ate">
            <label class="campo-popover">
              <span>De</span>
              <input v-model="de" type="date" :max="ate || undefined" />
            </label>
            <label class="campo-popover">
              <span>Até</span>
              <input v-model="ate" type="date" :min="de || undefined" />
            </label>
          </div>
          <div class="rodape-popover">
            <button type="button" class="limpar" @click="limparPeriodo">Limpar filtros</button>
          </div>
        </PainelFlutuante>
        <button type="button" class="exportar" @click="exportando = true">
          <img :src="baixar24" alt="" width="24" height="24" />
          Exportar
        </button>
      </div>
    </header>

    <AbasLinha rotulo="Visões do dashboard" :abas class="subabas" />
    <AlertaMensagem v-if="aoVivo.isError.value" tipo="erro">
      {{ describeApiError(aoVivo.error.value) }}
    </AlertaMensagem>
    <AlertaMensagem v-if="periodo.isError.value && aba === 'historico'" tipo="erro">
      {{ describeApiError(periodo.error.value) }}
    </AlertaMensagem>

    <!-- DA-01 · Visão geral -->
    <template v-if="aba === 'visao-geral'">
      <section class="cartao-dash" aria-labelledby="t-ao-vivo">
        <div class="titulo-cartao">
          <h2 id="t-ao-vivo">Atendimento ao vivo</h2>
          <img :src="ponto8" alt="" width="8" height="8" />
          <span class="nota">{{ atualizadoEm }}</span>
          <button type="button" class="icone-acao" aria-label="Atualizar dados" @click="atualizar">
            <img :src="atualizar17" alt="" width="17" height="17" />
          </button>
          <span class="espaco" />
          <span class="nota"
            >Espera de quem está na fila agora; demais tempos, dos encerrados hoje.</span
          >
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="pessoas24"
            rotulo="Em espera"
            :valor="vivo?.emEspera ?? '—'"
            detalhe="conversas na fila"
          />
          <CartaoEstatistica
            :icone="fone24"
            rotulo="Em andamento"
            :valor="vivo?.emAndamento ?? '—'"
            detalhe="atendimentos ativos"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="duracao(vivo?.esperaMedia)"
            detalhe="tempo na fila"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="duracao(vivo?.hoje.primeiraRespostaMedia)"
            detalhe="encerrados hoje, até a 1ª resposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="duracao(vivo?.hoje.duracaoMedia)"
            detalhe="encerrados hoje, da atribuição ao fim"
          />
        </div>
        <div class="linha">
          <BarrasVolume
            v-model:segmento="filaVisao"
            class="largura-fila"
            titulo="Volume por fila"
            :barras="barrasFila"
            :sufixo-total="sufixoFila"
            :segmentos="SEGMENTOS"
          />
          <section class="cartao-interno flexivel" aria-labelledby="t-hora-hoje">
            <h3 id="t-hora-hoje">Atendimentos por hora · Hoje</h3>
            <p class="nota">Abertos hoje</p>
            <GraficoLinha
              rotulo="Atendimentos abertos por hora hoje"
              :valores="porHoraHoje"
              :horas="HORAS"
              :marcas="marcas(porHoraHoje)"
              :passo="3"
            />
          </section>
        </div>
      </section>

      <section class="cartao-dash" aria-labelledby="t-comercial">
        <div class="titulo-cartao">
          <h2 id="t-comercial">Resultado comercial</h2>
          <PainelFlutuante
            v-model:aberto="mesCardAberto"
            rotulo="Mês do resultado comercial"
            :largura="224"
            :espaco="10"
            alinhamento="esquerda"
          >
            <template #gatilho>
              <button
                type="button"
                class="seletor-dash"
                aria-haspopup="dialog"
                :aria-expanded="mesCardAberto"
                @click="mesCardAberto = !mesCardAberto"
              >
                <img :src="calendario18" alt="" width="18" height="18" />
                {{ rotuloMes }}
                <img :src="seta17" alt="" width="17" height="17" />
              </button>
            </template>
            <template #default="{ fechar }">
              <div class="meses">
                <button
                  v-for="(m, i) in MESES"
                  :key="m"
                  type="button"
                  :aria-pressed="i === mes"
                  :disabled="mesFuturo(i)"
                  @click="escolherMes(i, fechar)"
                >
                  {{ m }}
                </button>
              </div>
            </template>
          </PainelFlutuante>
          <select
            v-model="recorte.origem"
            class="seletor-dash filtro-comercial"
            aria-label="Origem do resultado comercial"
          >
            <option value="">Todas as origens</option>
            <option v-for="(r, v) in ROTULO_ORIGEM_COMERCIAL" :key="v" :value="v">{{ r }}</option>
          </select>
          <select
            v-model="recorte.instituicaoId"
            class="seletor-dash filtro-comercial"
            aria-label="Investidor do resultado comercial"
          >
            <option value="">Todos os investidores</option>
            <option v-for="i in investidores.data.value ?? []" :key="i.id" :value="String(i.id)">
              {{ i.nome }}
            </option>
          </select>
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="arquivo24"
            rotulo="Contratos assinados"
            :valor="comercial.contratos"
            detalhe="no mês"
          />
          <CartaoEstatistica
            :icone="moeda24"
            rotulo="Recebido na 1ª cobrança"
            :valor="reais(comercial.valor)"
            detalhe="Principal, sem juros e multa"
          />
          <CartaoEstatistica
            :icone="alvo24"
            rotulo="Meta do mês"
            :valor="reaisOu(comercial.meta)"
            :detalhe="comercial.meta == null ? 'não cadastrada' : 'Meta da equipe'"
          />
          <CartaoEstatistica
            :icone="tendencia24"
            rotulo="Falta para a meta"
            :valor="reaisOu(falta)"
            :detalhe="faltaDaMeta"
          />
        </div>
        <div class="cartao-interno meta">
          <div class="meta-linha">
            <h3>Meta de {{ MESES[mes] }}</h3>
            <span class="trilha-meta" aria-hidden="true">
              <span :style="{ width: larguraMeta }" />
            </span>
            <strong>{{ atingido }} atingido</strong>
          </div>
          <div class="legenda">
            <span
              ><img :src="ponto12" alt="" /> <span class="nota">Realizado</span>
              {{ reais(comercial.valor) }}</span
            >
            <span
              ><img :src="ponto12Cinza" alt="" /> <span class="nota">Restante</span>
              {{ reaisOu(falta) }}</span
            >
          </div>
        </div>
        <div class="linha">
          <ListaRanking
            titulo="Ranking por recebido na 1ª cobrança"
            :subtitulo="`Participação no recebido de ${mesCurto} — total ${reais(comercial.valor)}`"
            :itens="comercial.rankingValor"
            :formatar="reais"
            :largura-valor="86"
          />
          <ListaRanking
            titulo="Ranking por quantidade de contratos"
            :subtitulo="`Participação em contratos de ${mesCurto} — total ${totalQuantidade}`"
            :itens="comercial.rankingQuantidade"
            :formatar="String"
            :largura-valor="30"
          />
        </div>
        <section class="cartao-interno" aria-labelledby="t-comissoes-vg">
          <div class="titulo-cartao">
            <h3 id="t-comissoes-vg" class="maior">Comissões dos vendedores</h3>
            <span class="espaco" />
            <span class="total-destaque">
              <span>Total de comissões</span>
              <strong>{{ reais(totalComissoes) }}</strong>
            </span>
          </div>
          <p class="nota">
            {{ rotuloPercentual }} sobre o recebido na 1ª cobrança paga, no mês da baixa
          </p>
          <table class="tabela-dash">
            <thead>
              <tr>
                <th scope="col">Vendedor</th>
                <th scope="col">Associados</th>
                <th scope="col">Recebido na 1ª cobrança</th>
                <th scope="col">Comissão ({{ rotuloPercentual }})</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="c in comissoes" :key="c.nome">
                <td>{{ c.nome }}</td>
                <td>{{ c.associados }}</td>
                <td>{{ reais(c.recebido) }}</td>
                <td>{{ reais(c.comissao) }}</td>
              </tr>
            </tbody>
          </table>
        </section>
      </section>
    </template>

    <!-- DA-02 · Ao vivo -->
    <template v-else-if="aba === 'ao-vivo'">
      <section class="cartao-dash" aria-labelledby="t-monitoramento">
        <div class="titulo-cartao">
          <h2 id="t-monitoramento">Monitoramento ao vivo</h2>
          <img :src="ponto8" alt="" width="8" height="8" />
          <span class="nota">{{ atualizadoEm }}</span>
          <button type="button" class="icone-acao" aria-label="Atualizar dados" @click="atualizar">
            <img :src="atualizar17" alt="" width="17" height="17" />
          </button>
          <span class="espaco" />
          <span class="nota">Indicadores dos atendimentos abertos neste momento.</span>
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="pessoas24"
            rotulo="Em espera"
            :valor="vivo?.emEspera ?? '—'"
            detalhe="conversas na fila"
          />
          <CartaoEstatistica
            :icone="fone24"
            rotulo="Em andamento"
            :valor="vivo?.emAndamento ?? '—'"
            detalhe="atendimentos ativos"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="duracao(vivo?.esperaMedia)"
            :detalhe="`Máxima: ${duracao(vivo?.esperaMaxima)}`"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="duracao(vivo?.hoje.primeiraRespostaMedia)"
            detalhe="encerrados hoje, até a 1ª resposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="duracao(vivo?.hoje.duracaoMedia)"
            detalhe="encerrados hoje, da atribuição ao fim"
          />
        </div>
        <div class="linha">
          <BarrasVolume
            v-model:segmento="filaVisao"
            class="largura-fila"
            titulo="Volume por fila"
            :barras="barrasFila"
            :sufixo-total="`conversas ${sufixoFila}`"
            :segmentos="SEGMENTOS"
          />
          <BarrasVolume
            class="flexivel"
            titulo="Volume por etiqueta"
            :barras="barras(vivo?.abertosPorEtiqueta)"
            sufixo-total="conversas abertas"
          />
        </div>
      </section>
      <section class="cartao-interno" aria-labelledby="t-hora-vivo">
        <h3 id="t-hora-vivo" class="maior">Atendimentos por hora · Hoje</h3>
        <p class="nota">Abertos hoje</p>
        <GraficoLinha
          rotulo="Atendimentos abertos por hora hoje"
          :valores="porHoraHoje"
          :horas="HORAS"
          :marcas="marcas(porHoraHoje)"
          :passo="3"
        />
      </section>
      <section class="cartao-interno" aria-labelledby="t-equipe">
        <div class="titulo-cartao">
          <h3 id="t-equipe" class="maior">Equipe em tempo real</h3>
          <span class="espaco" />
          <label class="buscar-atendente">
            <img :src="busca17" alt="" width="17" height="17" />
            <span class="visualmente-oculto">Buscar atendente</span>
            <input v-model="buscaEquipe" type="search" placeholder="Buscar atendente" />
          </label>
        </div>
        <table class="tabela-dash">
          <thead>
            <tr>
              <th scope="col">Atendente</th>
              <th scope="col">Status</th>
              <th scope="col">Em andamento</th>
              <th scope="col">Tempo no atendimento mais antigo</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="p in equipeFiltrada" :key="p.id">
              <td>
                <span class="pessoa">
                  <span class="avatar-dash" aria-hidden="true">{{ iniciais(p.nome) }}</span>
                  {{ p.nome }}
                </span>
              </td>
              <td>
                <span class="status" :class="{ ausente: p.ausente }">
                  <img :src="p.ausente ? ponto8Cinza : ponto8" alt="" />
                  {{ p.status }}
                </span>
              </td>
              <td>{{ p.emAndamento }}</td>
              <td>{{ p.tempo }}</td>
            </tr>
            <tr v-if="!equipeFiltrada.length">
              <td colspan="4" class="nota">Nenhum atendente encontrado.</td>
            </tr>
          </tbody>
        </table>
      </section>
      <div class="linha">
        <section class="cartao-interno flexivel" aria-labelledby="t-maior-espera">
          <h3 id="t-maior-espera">Conversas com maior espera</h3>
          <table class="tabela-dash">
            <thead>
              <tr>
                <th scope="col">Contato</th>
                <th scope="col">Fila</th>
                <th scope="col">Espera</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="c in vivo?.maiorEspera ?? []" :key="c.atendimentoId">
                <td>{{ c.contato }}</td>
                <td>{{ c.setor ?? 'Sem setor' }}</td>
                <td>{{ duracao(c.esperaSegundos) }}</td>
              </tr>
              <tr v-if="!vivo?.maiorEspera.length">
                <td colspan="3" class="nota">Ninguém na fila agora.</td>
              </tr>
            </tbody>
          </table>
          <RouterLink
            :to="{ name: 'atendimento', query: { visao: 'aguardando' } }"
            class="link-destaque"
          >
            Ver fila <img :src="setaDireita17" alt="" width="17" height="17" />
          </RouterLink>
        </section>
        <section class="cartao-interno flexivel" aria-labelledby="t-distribuicao">
          <h3 id="t-distribuicao">Distribuição da equipe</h3>
          <div class="distribuicao">
            <div v-for="d in distribuicao" :key="d.rotulo">
              <span>{{ d.rotulo }}</span>
              <strong>{{ d.valor }}</strong>
              <span class="trilha-meta pequena" aria-hidden="true">
                <span :class="{ cinza: d.cinza }" :style="{ width: d.largura }" />
              </span>
            </div>
          </div>
          <p class="nota">{{ equipe.length }} atendentes na equipe</p>
        </section>
      </div>
    </template>

    <!-- DA-03 · Dados históricos -->
    <template v-else-if="aba === 'historico'">
      <section class="cartao-dash" aria-labelledby="t-finalizados">
        <div class="titulo-cartao">
          <h2 id="t-finalizados">Atendimentos finalizados no período</h2>
          <span class="nota">{{ atualizadoEm }}</span>
          <button type="button" class="icone-acao" aria-label="Atualizar dados" @click="atualizar">
            <img :src="atualizar17" alt="" width="17" height="17" />
          </button>
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="checkCirculo24"
            rotulo="Finalizados"
            :valor="hist?.finalizados ?? '—'"
            detalhe="atendimentos no período"
          />
          <CartaoEstatistica
            :icone="conversa24"
            rotulo="Resposta média"
            :valor="duracao(hist?.tempos.respostaMedia)"
            detalhe="cliente → próxima resposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="duracao(hist?.tempos.esperaMedia)"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="duracao(hist?.tempos.primeiraRespostaMedia)"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="duracao(hist?.tempos.duracaoMedia)"
          />
        </div>
        <section class="cartao-interno" aria-labelledby="t-hora-historico">
          <h3 id="t-hora-historico" class="maior">Atendimentos abertos por hora</h3>
          <p class="nota">
            Distribuição dos atendimentos finalizados no período pela hora de abertura
          </p>
          <GraficoLinha
            rotulo="Atendimentos finalizados no período pela hora de abertura"
            :valores="porHoraPeriodo"
            :horas="HORAS"
            :marcas="marcas(porHoraPeriodo)"
            :passo="3"
            :altura="110"
          />
        </section>
      </section>
      <div class="linha">
        <BarrasVolume
          class="flexivel"
          titulo="Volume por fila"
          :barras="barras(hist?.porSetor)"
          sufixo-total="atendimentos"
        />
        <BarrasVolume
          class="flexivel"
          titulo="Volume por etiqueta"
          :barras="barras(hist?.porEtiqueta)"
          sufixo-total="atendimentos"
        />
      </div>
      <section class="cartao-interno" aria-labelledby="t-desempenho">
        <div class="titulo-cartao">
          <h3 id="t-desempenho" class="maior">Desempenho por atendente</h3>
          <span class="espaco" />
          <label class="buscar-atendente">
            <img :src="busca17" alt="" width="17" height="17" />
            <span class="visualmente-oculto">Buscar atendente</span>
            <input v-model="buscaDesempenho" type="search" placeholder="Buscar atendente" />
          </label>
        </div>
        <table class="tabela-dash">
          <thead>
            <tr>
              <th scope="col">Atendente</th>
              <th scope="col">Finalizados</th>
              <th scope="col">Espera média</th>
              <th scope="col">1ª resposta média</th>
              <th scope="col">Resposta média</th>
              <th scope="col">Atendimento médio</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="p in desempenhoFiltrado" :key="p.atendenteId">
              <td>
                <span class="pessoa">
                  <span class="avatar-dash" aria-hidden="true">{{ iniciais(p.nome) }}</span>
                  {{ p.nome }}
                </span>
              </td>
              <td>{{ p.finalizados }}</td>
              <td>{{ duracao(p.tempos.esperaMedia) }}</td>
              <td>{{ duracao(p.tempos.primeiraRespostaMedia) }}</td>
              <td>{{ duracao(p.tempos.respostaMedia) }}</td>
              <td>{{ duracao(p.tempos.duracaoMedia) }}</td>
            </tr>
            <tr v-if="!desempenhoFiltrado.length">
              <td colspan="6" class="nota">Nenhum atendente encontrado.</td>
            </tr>
          </tbody>
        </table>
        <RouterLink :to="{ name: 'atendimento-historico' }" class="link-destaque">
          Ver histórico de conversas →
        </RouterLink>
      </section>
    </template>

    <!-- DA-04 · Comercial -->
    <template v-else>
      <section class="cartao-dash" aria-labelledby="t-vendas">
        <div class="titulo-cartao">
          <h2 id="t-vendas">Gestão de vendas</h2>
          <span class="nota">{{ atualizadoEm }}</span>
          <button type="button" class="icone-acao" aria-label="Atualizar dados" @click="atualizar">
            <img :src="atualizar17" alt="" width="17" height="17" />
          </button>
          <span class="espaco" />
          <span class="nota">Contratos assinados, metas e comissões da equipe.</span>
          <select
            v-model="recorte.origem"
            class="seletor-dash filtro-comercial"
            aria-label="Origem do resultado comercial"
          >
            <option value="">Todas as origens</option>
            <option v-for="(r, v) in ROTULO_ORIGEM_COMERCIAL" :key="v" :value="v">{{ r }}</option>
          </select>
          <select
            v-model="recorte.instituicaoId"
            class="seletor-dash filtro-comercial"
            aria-label="Investidor do resultado comercial"
          >
            <option value="">Todos os investidores</option>
            <option v-for="i in investidores.data.value ?? []" :key="i.id" :value="String(i.id)">
              {{ i.nome }}
            </option>
          </select>
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="arquivo24"
            rotulo="Contratos assinados"
            :valor="comercial.contratos"
            detalhe="no mês"
          />
          <CartaoEstatistica
            :icone="moeda24"
            rotulo="Recebido na 1ª cobrança"
            :valor="reais(comercial.valor)"
            detalhe="Principal, sem juros e multa"
          />
          <CartaoEstatistica
            :icone="alvo24"
            rotulo="Meta do mês"
            :valor="reaisOu(comercial.meta)"
            detalhe="Meta da equipe"
          />
          <CartaoEstatistica
            :icone="tendencia24"
            rotulo="Falta para a meta"
            :valor="reaisOu(falta)"
            :detalhe="faltaDaMeta"
          />
        </div>
        <div class="cartao-interno meta">
          <div class="meta-linha">
            <h3>Meta de {{ MESES[mes]!.toLowerCase() }}</h3>
            <span class="trilha-meta" aria-hidden="true">
              <span :style="{ width: larguraMeta }" />
            </span>
            <strong>{{ atingido }} atingido</strong>
          </div>
          <div class="legenda">
            <span
              ><img :src="ponto12" alt="" /> <span class="nota">Realizado</span>
              {{ reais(comercial.valor) }}</span
            >
            <span
              ><img :src="ponto12Cinza" alt="" /> <span class="nota">Restante</span>
              {{ reaisOu(falta) }}</span
            >
          </div>
        </div>
        <div class="linha">
          <ListaRanking
            titulo="Ranking por recebido na 1ª cobrança"
            :subtitulo="`Total  ${reais(comercial.valor)}`"
            :itens="comercial.rankingValor"
            :formatar="reais"
            :largura-valor="86"
            avatar
          />
          <ListaRanking
            titulo="Ranking por quantidade de contratos"
            :subtitulo="`Total  ${totalQuantidade}`"
            :itens="comercial.rankingQuantidade"
            :formatar="String"
            :largura-valor="30"
            avatar
          />
        </div>
      </section>
      <section class="cartao-interno" aria-labelledby="t-comissoes">
        <div class="titulo-cartao">
          <h3 id="t-comissoes" class="maior">Comissões dos vendedores</h3>
          <span class="espaco" />
          <span class="total-destaque grande">
            <span>Comissão total</span>
            <strong>{{ reais(totalComissoes) }}</strong>
          </span>
        </div>
        <p class="nota">
          {{ rotuloPercentual }} sobre o recebido na 1ª cobrança paga (principal), no mês da baixa.
        </p>
        <table class="tabela-dash">
          <thead>
            <tr>
              <th scope="col">Vendedor</th>
              <th scope="col">Associados</th>
              <th scope="col">Recebido na 1ª cobrança</th>
              <th scope="col">Comissão ({{ rotuloPercentual }})</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in comissoes" :key="c.nome">
              <td>
                <span class="pessoa">
                  <span class="avatar-dash" aria-hidden="true">{{ iniciais(c.nome) }}</span>
                  {{ c.nome }}
                </span>
              </td>
              <td>{{ c.associados }}</td>
              <td>{{ reais(c.recebido) }}</td>
              <td>{{ reais(c.comissao) }}</td>
            </tr>
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">TOTAL</th>
              <td>{{ totalAssociados }}</td>
              <td>{{ reais(totalRecebido) }}</td>
              <td>{{ reais(totalComissoes) }}</td>
            </tr>
          </tfoot>
        </table>
        <p class="nota">Contratos e comissões possuem bases de apuração diferentes.</p>
      </section>
    </template>

    <JanelaExportarDashboard
      v-model:aberta="exportando"
      :titulo="EXPORTACOES[aba].titulo"
      :arquivo="EXPORTACOES[aba].arquivo"
      :registros="registrosExportacao[aba]"
      :filtros="resumoFiltros"
    />
  </main>
</template>

<style scoped>
/* Content (21:3365): 12 px entre blocos, 14/16 px de respiro; cartões de raio 12 com 14/16 px. */
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.cabecalho-dash {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-left: 12px;
}

.voltar {
  display: inline-flex;
}

.titulos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

h1 {
  margin: 0;
  font-size: 36px;
  font-weight: 700;
  letter-spacing: -0.72px;
  line-height: normal;
}

.titulos p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 16px;
}

.filtros-dash {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.seletor-dash {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px 8px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
}

.tempo-real {
  cursor: default;
}

.exportar {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 10px 16px;
  border: 1px solid var(--cor-destaque);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-destaque);
  font-size: 15px;
  font-weight: 500;
}

.subabas {
  padding-left: 16px;
}

.select-dash {
  border: none;
  background: none;
  color: inherit;
  font: inherit;
}

.dados-ilustrativos {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 12px;
  font-style: italic;
}

.campo-popover {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.campo-popover input,
.campo-popover select {
  width: 100%;
  box-sizing: border-box;
  padding: 12px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 400;
}

.de-ate {
  display: grid;
  grid-template-columns: 155px 155px;
  gap: 10px;
}

.meses {
  display: flex;
  flex-direction: column;
  max-height: 159px;
  overflow-y: auto;
}

.meses button {
  padding: 9px 16px 9px 12px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 400;
  text-align: left;
}

.meses button:hover:not(:disabled),
.meses button[aria-pressed='true'] {
  background: var(--cor-superficie-2);
}

.meses button:disabled {
  opacity: 0.35;
}

.rodape-popover {
  padding-top: 10px;
  border-top: 1px solid var(--cor-borda);
}

.limpar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
}

.cartao-dash,
.cartao-interno {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
}

.cartao-interno {
  gap: 6px;
  box-shadow: 0 3px 12px rgb(20 64 31 / 5%);
}

.titulo-cartao {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

h2,
h3.maior {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.espaco {
  flex: 1 0 0;
}

.icone-acao {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
}

.indicadores {
  display: flex;
  gap: 10px;
}

.linha {
  display: flex;
  gap: 10px;
  align-items: stretch;
}

.largura-fila {
  flex: 0 0 651px;
}

.flexivel {
  flex: 1 0 0;
  min-width: 0;
}

.meta-linha {
  display: flex;
  align-items: center;
  gap: 20px;
}

.meta-linha h3,
.meta-linha strong {
  font-size: 17px;
  font-weight: 600;
  white-space: nowrap;
}

.meta-linha strong {
  color: var(--cor-destaque);
}

.trilha-meta {
  display: flex;
  flex: 1 0 0;
  height: 16px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
}

.trilha-meta > span {
  border-radius: 8px;
  background: linear-gradient(90deg, #1c8a3a, #34b85a);
}

.trilha-meta.pequena {
  width: 100%;
  height: 12px;
}

.trilha-meta > span.cinza {
  background: var(--cor-texto-3);
}

.legenda {
  display: flex;
  gap: 24px;
}

.legenda > span {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 500;
}

.total-destaque {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 6px 16px;
  border-radius: 8px;
  background: var(--cor-destaque-suave);
}

.total-destaque span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.total-destaque strong {
  color: var(--cor-destaque);
  font-size: 18px;
  font-weight: 700;
}

.total-destaque.grande {
  padding: 8px 24px;
}

.total-destaque.grande span {
  color: var(--cor-destaque-forte);
}

.total-destaque.grande strong {
  color: var(--cor-texto);
  font-size: 22px;
}

.buscar-atendente {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.buscar-atendente input {
  width: 140px;
  padding: 8px 0;
  border: none;
  background: none;
  font-size: 12px;
  outline: none;
}

.tabela-dash {
  width: 100%;
  border-collapse: collapse;
}

.tabela-dash th,
.tabela-dash td {
  padding: 7px 16px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 14px;
  text-align: left;
}

.tabela-dash thead th {
  padding: 8px 16px;
  background: none;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.tabela-dash tbody tr:last-child td {
  border-bottom: none;
}

.tabela-dash tfoot th,
.tabela-dash tfoot td {
  border-top: 1px solid var(--cor-borda);
  border-bottom: none;
  font-weight: 600;
}

.pessoa {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.avatar-dash {
  display: grid;
  place-items: center;
  width: 31px;
  height: 31px;
  border-radius: 15.5px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 10.5px;
  font-weight: 500;
}

.status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px 4px 10px;
  border-radius: 12px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.status.ausente {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.link-destaque {
  display: inline-flex;
  align-items: center;
  align-self: flex-start;
  gap: 6px;
  color: var(--cor-destaque);
  font-size: 14px;
  font-weight: 500;
  text-decoration: none;
}

.distribuicao {
  display: flex;
  gap: 24px;
}

.distribuicao > div {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}

.distribuicao strong {
  font-size: 26px;
  font-weight: 600;
}

@media (max-width: 87.5rem) {
  .indicadores,
  .linha {
    flex-wrap: wrap;
  }

  .largura-fila {
    flex: 1 1 100%;
  }
}

.filtro-comercial {
  max-width: 200px;
  font: inherit;
  font-size: 13px;
}
</style>
