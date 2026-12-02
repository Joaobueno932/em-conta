<script setup lang="ts">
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

import { iniciais } from '../atendimento-api'
import BarrasVolume from './BarrasVolume.vue'
import CartaoEstatistica from './CartaoEstatistica.vue'
import {
  AO_VIVO,
  arredondar,
  ATUALIZADO_EM,
  COMERCIAL,
  EQUIPE_AO_VIVO,
  EQUIPES,
  HISTORICO,
  INSTITUICOES,
  MAIOR_ESPERA,
  MES_DEMO,
  MESES,
  PERIODO_DEMO,
  porcento,
  reais,
} from './dashboard.mock'
import FiltroMarcacao from './FiltroMarcacao.vue'
import GraficoLinha from './GraficoLinha.vue'
import JanelaExportarDashboard from './JanelaExportarDashboard.vue'
import ListaRanking from './ListaRanking.vue'

/**
 * Dashboard de atendimento (📊 DA-01..DA-04, lidos pelo MCP figma), aberto por "Ver opções" no
 * Atendimento. Quatro abas na URL (?aba=): Visão geral, Ao vivo, Dados históricos e Comercial;
 * filtros de instituição, equipe e período em popovers; Exportar abre o modal de exportação. Sem
 * endpoint de indicadores, metas e comissões: os números são ilustrativos (dashboard.mock.ts).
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
const instituicoes = ref<string[]>([])
const equipes = ref<string[]>([])
const de = ref(PERIODO_DEMO.de)
const ate = ref(PERIODO_DEMO.ate)
const mes = ref(MES_DEMO.mes)
const ano = ref(MES_DEMO.ano)
const periodoAberto = ref(false)
const mesAberto = ref(false)
const mesCardAberto = ref(false)
const paraTela = (iso: string) => (iso ? iso.split('-').reverse().join('/') : '—')
const rotuloPeriodo = computed(() => `${paraTela(de.value)} – ${paraTela(ate.value)}`)
const rotuloMes = computed(() => `${MESES[mes.value]} ${ano.value}`)
const mesCurto = computed(() => `${MESES[mes.value]!.slice(0, 3).toLowerCase()}/${ano.value}`)
const mesFuturo = (m: number) =>
  ano.value > MES_DEMO.ano || (ano.value === MES_DEMO.ano && m > MES_DEMO.mes)
function escolherMes(m: number, fechar: () => void) {
  mes.value = m
  fechar()
}
function limparPeriodo() {
  de.value = PERIODO_DEMO.de
  ate.value = PERIODO_DEMO.ate
  mes.value = MES_DEMO.mes
  ano.value = MES_DEMO.ano
}
const resumoFiltros = computed(() =>
  [
    instituicoes.value.length ? `Instituição: ${instituicoes.value.join(', ')}` : '',
    equipes.value.length ? `Equipe: ${equipes.value.join(', ')}` : '',
  ]
    .filter(Boolean)
    .join(' · '),
)

const exportando = ref(false)
const atualizadoEm = ref(ATUALIZADO_EM)
function atualizar() {
  const agora = new Date()
  const doisDigitos = (n: number) => String(n).padStart(2, '0')
  atualizadoEm.value =
    `Dados atualizados em ${agora.toLocaleDateString('pt-BR')} às ` +
    `${doisDigitos(agora.getHours())}:${doisDigitos(agora.getMinutes())}`
}

// ------------------------------------------------------------------ dados
const HORAS = Array.from({ length: 11 }, (_, i) => `${String(8 + i).padStart(2, '0')}h`)
const filaVisao = ref('espera')
const SEGMENTOS = [
  { valor: 'espera', rotulo: 'Em espera' },
  { valor: 'andamento', rotulo: 'Em andamento' },
]
const barrasFila = computed(() =>
  filaVisao.value === 'espera' ? AO_VIVO.porFila.espera : AO_VIVO.porFila.andamento,
)
const sufixoFila = computed(() => (filaVisao.value === 'espera' ? 'em espera' : 'em andamento'))

const buscaEquipe = ref('')
const buscaDesempenho = ref('')
const contem = (nome: string, termo: string) =>
  nome.toLowerCase().includes(termo.trim().toLowerCase())
const equipeFiltrada = computed(() =>
  EQUIPE_AO_VIVO.filter((p) => contem(p.nome, buscaEquipe.value)),
)
const desempenhoFiltrado = computed(() =>
  HISTORICO.desempenho.filter((p) => contem(p.nome, buscaDesempenho.value)),
)
const distribuicao = computed(() => {
  const total = EQUIPE_AO_VIVO.length
  const conta = (s: string) => EQUIPE_AO_VIVO.filter((p) => p.status === s).length
  return [
    { rotulo: 'Disponíveis', valor: conta('Disponível'), cinza: false },
    { rotulo: 'Em atendimento', valor: conta('Em atendimento'), cinza: false },
    { rotulo: 'Ausentes', valor: conta('Ausente'), cinza: true },
  ].map((d) => ({ ...d, largura: `${(d.valor / total) * 100}%` }))
})

const falta = arredondar(COMERCIAL.meta - COMERCIAL.valor)
const atingido = porcento(COMERCIAL.valor, COMERCIAL.meta)
const comissoes = COMERCIAL.comissoes.map((c) => ({
  ...c,
  comissao: arredondar(c.recebido * COMERCIAL.taxaComissao),
}))
const totalComissoes = arredondar(comissoes.reduce((s, c) => s + c.comissao, 0))
const totalRecebido = arredondar(comissoes.reduce((s, c) => s + c.recebido, 0))
const totalAssociados = comissoes.reduce((s, c) => s + c.associados, 0)
const totalQuantidade = COMERCIAL.rankingQuantidade.reduce((s, r) => s + r.valor, 0)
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
        <FiltroMarcacao v-model="instituicoes" rotulo="Instituição" :opcoes="INSTITUICOES" />
        <FiltroMarcacao v-model="equipes" rotulo="Equipe" :opcoes="EQUIPES" />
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
    <p class="dados-ilustrativos">Dados ilustrativos</p>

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
          <span class="nota">Tempos calculados sobre os atendimentos em andamento.</span>
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="pessoas24"
            rotulo="Em espera"
            :valor="AO_VIVO.emEspera"
            detalhe="conversas na fila"
          />
          <CartaoEstatistica
            :icone="fone24"
            rotulo="Em andamento"
            :valor="AO_VIVO.emAndamento"
            detalhe="atendimentos ativos"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="AO_VIVO.esperaMedia"
            detalhe="tempo na fila"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="AO_VIVO.primeiraResposta"
            detalhe="até a primeira resposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="AO_VIVO.atendimentoMedio"
            detalhe="duração do atendimento"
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
              :valores="AO_VIVO.porHora"
              :horas="HORAS"
              :marcas="[0, 8, 15, 23, 30]"
              :passo="2"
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
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="arquivo24"
            rotulo="Contratos assinados"
            :valor="COMERCIAL.contratos"
            detalhe="no mês"
          />
          <CartaoEstatistica
            :icone="moeda24"
            rotulo="Valor em contratos"
            :valor="reais(COMERCIAL.valor)"
            detalhe="Base: fatura de locação"
          />
          <CartaoEstatistica
            :icone="alvo24"
            rotulo="Meta do mês"
            :valor="reais(COMERCIAL.meta)"
            detalhe="definida no sistema"
          />
          <CartaoEstatistica
            :icone="tendencia24"
            rotulo="Falta para a meta"
            :valor="reais(falta)"
            :detalhe="`${porcento(falta, COMERCIAL.meta)} da meta`"
          />
        </div>
        <div class="cartao-interno meta">
          <div class="meta-linha">
            <h3>Meta de {{ MESES[mes] }}</h3>
            <span class="trilha-meta" aria-hidden="true">
              <span :style="{ width: atingido.replace(',', '.') }" />
            </span>
            <strong>{{ atingido }} atingido</strong>
          </div>
          <div class="legenda">
            <span
              ><img :src="ponto12" alt="" /> <span class="nota">Realizado</span>
              {{ reais(COMERCIAL.valor) }}</span
            >
            <span
              ><img :src="ponto12Cinza" alt="" /> <span class="nota">Restante</span>
              {{ reais(falta) }}</span
            >
          </div>
        </div>
        <div class="linha">
          <ListaRanking
            titulo="Ranking por valor de contratos"
            :subtitulo="`Participação no valor de ${mesCurto} — total ${reais(COMERCIAL.valor)}`"
            :itens="COMERCIAL.rankingValor"
            :formatar="reais"
            :largura-valor="86"
          />
          <ListaRanking
            titulo="Ranking por quantidade de contratos"
            :subtitulo="`Participação em contratos de ${mesCurto} — total ${totalQuantidade}`"
            :itens="COMERCIAL.rankingQuantidade"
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
          <p class="nota">12% sobre a primeira fatura recebida no mês</p>
          <table class="tabela-dash">
            <thead>
              <tr>
                <th scope="col">Vendedor</th>
                <th scope="col">Associados</th>
                <th scope="col">Recebido na 1ª fatura</th>
                <th scope="col">Comissão (12%)</th>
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
            :valor="AO_VIVO.emEspera"
            detalhe="conversas na fila"
          />
          <CartaoEstatistica
            :icone="fone24"
            rotulo="Em andamento"
            :valor="AO_VIVO.emAndamento"
            detalhe="atendimentos ativos"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="AO_VIVO.esperaMedia"
            :detalhe="`Máxima: ${AO_VIVO.esperaMaxima}`"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="AO_VIVO.primeiraResposta"
            detalhe="até a primeira resposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="AO_VIVO.atendimentoMedio"
            detalhe="duração do atendimento"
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
            :barras="AO_VIVO.porEtiqueta"
            sufixo-total="conversas em espera"
          />
        </div>
      </section>
      <section class="cartao-interno" aria-labelledby="t-hora-vivo">
        <h3 id="t-hora-vivo" class="maior">Atendimentos por hora · Hoje</h3>
        <p class="nota">Abertos hoje</p>
        <GraficoLinha
          rotulo="Atendimentos abertos por hora hoje"
          :valores="AO_VIVO.porHora"
          :horas="HORAS"
          :marcas="[0, 8, 15, 23, 30]"
          :passo="2"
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
              <th scope="col">Setor</th>
              <th scope="col">Status</th>
              <th scope="col">Em andamento</th>
              <th scope="col">Tempo no atendimento</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="p in equipeFiltrada" :key="p.nome">
              <td>
                <span class="pessoa">
                  <span class="avatar-dash" aria-hidden="true">{{ iniciais(p.nome) }}</span>
                  {{ p.nome }}
                </span>
              </td>
              <td>{{ p.setor }}</td>
              <td>
                <span class="status" :class="{ ausente: p.status === 'Ausente' }">
                  <img :src="p.status === 'Ausente' ? ponto8Cinza : ponto8" alt="" />
                  {{ p.status }}
                </span>
              </td>
              <td>{{ p.emAndamento }}</td>
              <td>{{ p.tempo }}</td>
            </tr>
            <tr v-if="!equipeFiltrada.length">
              <td colspan="5" class="nota">Nenhum atendente encontrado.</td>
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
              <tr v-for="c in MAIOR_ESPERA" :key="c.contato">
                <td>{{ c.contato }}</td>
                <td>{{ c.fila }}</td>
                <td>{{ c.espera }}</td>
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
          <p class="nota">{{ EQUIPE_AO_VIVO.length }} atendentes na equipe</p>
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
            :valor="HISTORICO.finalizados"
            detalhe="atendimentos no período"
          />
          <CartaoEstatistica
            :icone="conversa24"
            rotulo="Resposta média"
            :valor="HISTORICO.respostaMedia"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Espera média"
            :valor="HISTORICO.esperaMedia"
          />
          <CartaoEstatistica
            :icone="responder24"
            rotulo="1ª resposta média"
            :valor="HISTORICO.primeiraResposta"
          />
          <CartaoEstatistica
            :icone="relogio24"
            rotulo="Atendimento médio"
            :valor="HISTORICO.atendimentoMedio"
          />
        </div>
        <section class="cartao-interno" aria-labelledby="t-hora-historico">
          <h3 id="t-hora-historico" class="maior">Atendimentos abertos por hora</h3>
          <p class="nota">
            Distribuição dos atendimentos finalizados no período pela hora de abertura
          </p>
          <GraficoLinha
            rotulo="Atendimentos finalizados no período pela hora de abertura"
            :valores="HISTORICO.porHora"
            :horas="HORAS"
            :marcas="[0, 10, 20, 30, 40]"
            :altura="110"
          />
        </section>
      </section>
      <div class="linha">
        <BarrasVolume
          class="flexivel"
          titulo="Volume por fila"
          :barras="HISTORICO.porFila"
          sufixo-total="atendimentos"
        />
        <BarrasVolume
          class="flexivel"
          titulo="Volume por etiqueta"
          :barras="HISTORICO.porEtiqueta"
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
            <tr v-for="p in desempenhoFiltrado" :key="p.nome">
              <td>
                <span class="pessoa">
                  <span class="avatar-dash" aria-hidden="true">{{ iniciais(p.nome) }}</span>
                  {{ p.nome }}
                </span>
              </td>
              <td>{{ p.finalizados }}</td>
              <td>{{ p.espera }}</td>
              <td>{{ p.primeira }}</td>
              <td>{{ p.resposta }}</td>
              <td>{{ p.medio }}</td>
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
        </div>
        <div class="indicadores">
          <CartaoEstatistica
            :icone="arquivo24"
            rotulo="Contratos assinados"
            :valor="COMERCIAL.contratos"
            detalhe="no mês"
          />
          <CartaoEstatistica
            :icone="moeda24"
            rotulo="Valor em contratos"
            :valor="reais(COMERCIAL.valor)"
            detalhe="Base: fatura de locação"
          />
          <CartaoEstatistica
            :icone="alvo24"
            rotulo="Meta do mês"
            :valor="reais(COMERCIAL.meta)"
            detalhe="Meta da equipe"
          />
          <CartaoEstatistica
            :icone="tendencia24"
            rotulo="Falta para a meta"
            :valor="reais(falta)"
            :detalhe="`${porcento(falta, COMERCIAL.meta)} da meta`"
          />
        </div>
        <div class="cartao-interno meta">
          <div class="meta-linha">
            <h3>Meta de {{ MESES[mes]!.toLowerCase() }}</h3>
            <span class="trilha-meta" aria-hidden="true">
              <span :style="{ width: atingido.replace(',', '.') }" />
            </span>
            <strong>{{ atingido }} atingido</strong>
          </div>
          <div class="legenda">
            <span
              ><img :src="ponto12" alt="" /> <span class="nota">Realizado</span>
              {{ reais(COMERCIAL.valor) }}</span
            >
            <span
              ><img :src="ponto12Cinza" alt="" /> <span class="nota">Restante</span>
              {{ reais(falta) }}</span
            >
          </div>
        </div>
        <div class="linha">
          <ListaRanking
            titulo="Ranking por valor de contratos"
            :subtitulo="`Total  ${reais(COMERCIAL.valor)}`"
            :itens="COMERCIAL.rankingValor"
            :formatar="reais"
            :largura-valor="86"
            avatar
          />
          <ListaRanking
            titulo="Ranking por quantidade de contratos"
            :subtitulo="`Total  ${totalQuantidade}`"
            :itens="COMERCIAL.rankingQuantidade"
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
        <p class="nota">12% sobre o valor recebido da primeira fatura no mês.</p>
        <table class="tabela-dash">
          <thead>
            <tr>
              <th scope="col">Vendedor</th>
              <th scope="col">Associados</th>
              <th scope="col">Recebido na 1ª fatura</th>
              <th scope="col">Comissão (12%)</th>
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
      :registros="EXPORTACOES[aba].registros"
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

.dados-ilustrativos {
  margin: -8px 0 0 16px;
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
</style>
