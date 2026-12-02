<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQuery } from 'vue-router'

import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import ponto8Alerta from '@/shared/assets/figma/ponto-8-alerta-forte.svg'
import ponto8Destaque from '@/shared/assets/figma/ponto-8-destaque.svg'
import ponto8Erro from '@/shared/assets/figma/ponto-8-erro.svg'
import ponto8Info from '@/shared/assets/figma/ponto-8-info.svg'
import ponto8Roxo from '@/shared/assets/figma/ponto-8-roxo.svg'
import ponto8Texto2 from '@/shared/assets/figma/ponto-8-texto2.svg'
import reticencias17 from '@/shared/assets/figma/reticencias-17-texto2.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'

import CardOportunidade from './CardOportunidade.vue'
import {
  abertas,
  chavesFunil,
  concluirEnvio,
  concluirTarefa,
  contagem,
  ETAPAS,
  gerarContrato,
  iniciarNegociacao,
  listarOportunidades,
  marcarPerdido,
  motivoBloqueio,
  obterOportunidade,
  ocultosDe,
  ORIGENS,
  registrarAssinatura,
  registrarNaoEncaixa,
  RESPONSAVEIS_FUNIL,
  salvarTarefa,
  type Etapa,
  type FiltroOportunidades,
  type Oportunidade,
  type Origem,
} from './funil.mock'
import JanelaNovaOportunidade from './JanelaNovaOportunidade.vue'
import JanelasEtapa, { type JanelaEtapa } from './JanelasEtapa.vue'
import PainelOportunidade from './PainelOportunidade.vue'

/**
 * Funil de vendas — Oportunidades (OP-01 lido pelo MCP figma; OP-02 a OP-11 pelo PDF): quadro com
 * as etapas abertas e os resultados, busca, filtros (OV-V11), arraste com as regras de movimentação
 * (OV-V09, OV-V10), o painel de detalhes (DO) e as janelas de etapa. Busca, filtros e o painel
 * aberto (`op`) vivem na URL. Dados de demonstração (funil.mock.ts).
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()

const COR: Record<Etapa, { borda: string; ponto: string }> = {
  OPORTUNIDADE: { borda: 'var(--cor-info)', ponto: ponto8Info },
  NEGOCIACAO: { borda: 'var(--cor-alerta)', ponto: ponto8Alerta },
  PENDENTE: { borda: '#7a4cc2', ponto: ponto8Roxo },
  ASSOCIADO: { borda: 'var(--cor-destaque)', ponto: ponto8Destaque },
  PERDIDO: { borda: 'var(--cor-erro)', ponto: ponto8Erro },
  NAO_ENCAIXA: { borda: 'var(--cor-texto-2)', ponto: ponto8Texto2 },
}
const TAREFAS: { valor: 'PENDENTE' | 'VENCIDA'; rotulo: string }[] = [
  { valor: 'PENDENTE', rotulo: 'Com tarefa pendente' },
  { valor: 'VENCIDA', rotulo: 'Com tarefa vencida' },
]

function filtroDaUrl(q: LocationQuery): FiltroOportunidades {
  const texto = (v: unknown) => (typeof v === 'string' ? v : '')
  const lista = <T extends string>(v: unknown, validos: readonly T[]) =>
    texto(v)
      .split(',')
      .filter((x): x is T => (validos as readonly string[]).includes(x))
  return {
    busca: texto(q.busca).slice(0, 100),
    etapas: lista(
      q.etapas,
      ETAPAS.map((e) => e.valor),
    ),
    origens: lista(q.origens, ORIGENS),
    responsaveis: lista(q.responsaveis, [...RESPONSAVEIS_FUNIL, 'Sem responsável']),
    tarefas: lista(q.tarefas, ['PENDENTE', 'VENCIDA'] as const),
  }
}
const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)
function aplicar(m: Partial<FiltroOportunidades>) {
  const f = { ...filtro.value, ...m }
  const q: Record<string, string> = {}
  if (f.busca) q.busca = f.busca
  for (const k of ['etapas', 'origens', 'responsaveis', 'tarefas'] as const)
    if (f[k].length) q[k] = f[k].join(',')
  if (route.query.op) q.op = String(route.query.op)
  void router.push({ query: q })
}

const lista = useQuery({
  queryKey: computed(() => chavesFunil.lista(filtro.value)),
  queryFn: () => listarOportunidades(filtro.value),
})
const carregando = computed(() => lista.isPending.value)
const doFiltro = (e: Etapa) => !filtro.value.etapas.length || filtro.value.etapas.includes(e)
const colunas = computed(() =>
  ETAPAS.map((e) => {
    const cards = (lista.data.value ?? []).filter((o) => o.etapa === e.valor)
    const comFiltro = !!(
      filtro.value.busca ||
      filtro.value.origens.length ||
      filtro.value.responsaveis.length ||
      filtro.value.tarefas.length
    )
    return {
      ...e,
      cards,
      total: !doFiltro(e.valor) ? 0 : comFiltro ? cards.length : contagem(e.valor),
      ocultos: !doFiltro(e.valor) || comFiltro ? 0 : ocultosDe(e.valor),
    }
  }),
)
const semResultado = computed(
  () => !!filtro.value.busca && !carregando.value && !(lista.data.value ?? []).length,
)

// OV-V11.
const filtrosAbertos = ref(false)
const rascunho = ref<Omit<FiltroOportunidades, 'busca'>>({
  etapas: [],
  origens: [],
  responsaveis: [],
  tarefas: [],
})
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    etapas: [...f.etapas],
    origens: [...f.origens],
    responsaveis: [...f.responsaveis],
    tarefas: [...f.tarefas],
  }
}
const limparFiltros = () =>
  aplicar({ busca: '', etapas: [], origens: [], responsaveis: [], tarefas: [] })
const filtrosAtivos = computed(() => {
  const f = filtro.value
  const a: { chave: string; rotulo: string }[] = []
  if (f.etapas.length)
    a.push({
      chave: 'etapas',
      rotulo: `Etapa: ${f.etapas.map((e) => ETAPAS.find((x) => x.valor === e)!.rotulo).join(', ')}`,
    })
  if (f.origens.length) a.push({ chave: 'origens', rotulo: `Origem: ${f.origens.join(', ')}` })
  if (f.responsaveis.length)
    a.push({ chave: 'responsaveis', rotulo: `Responsável: ${f.responsaveis.join(', ')}` })
  if (f.tarefas.length)
    a.push({
      chave: 'tarefas',
      rotulo: `Tarefas: ${f.tarefas.map((t) => TAREFAS.find((x) => x.valor === t)!.rotulo.toLowerCase()).join(', ')}`,
    })
  return a
})

// Painel e janelas.
const versao = ref(0)
const aberta = computed<Oportunidade | null>(() => {
  void versao.value
  const id = Number(route.query.op)
  return id ? (obterOportunidade(id) ?? null) : null
})
function abrir(o: Oportunidade) {
  void router.push({ query: { ...route.query, op: String(o.id) } })
}
function fecharPainel() {
  void router.push({
    query: Object.fromEntries(Object.entries(route.query).filter(([k]) => k !== 'op')),
  })
}
const novaAberta = ref(false)
const janela = ref<JanelaEtapa | null>(null)
const alvo = ref<Oportunidade | null>(null)
const destino = ref<Etapa | undefined>()
const bloqueio = ref<string | null>(null)

async function recarregar() {
  versao.value++
  await queryClient.invalidateQueries({ queryKey: chavesFunil.todas })
}
function abrirJanela(j: JanelaEtapa, o: Oportunidade) {
  alvo.value = o
  janela.value = j
}

/** Arraste e "Mover para": cada destino abre a janela que ele exige ou o bloqueio (OV-V10). */
function mover(o: Oportunidade, para: Etapa) {
  if (para === o.etapa) return
  const motivo = motivoBloqueio(o, para)
  destino.value = para
  if (motivo) {
    bloqueio.value = motivo
    return abrirJanela('bloqueio', o)
  }
  const j: Partial<Record<Etapa, JanelaEtapa>> = {
    NEGOCIACAO: 'atribuir',
    PENDENTE: 'contrato',
    PERDIDO: 'perdido',
    NAO_ENCAIXA: 'nao-encaixa',
  }
  if (j[para]) abrirJanela(j[para]!, o)
}
/** "Mover para" do painel: a próxima etapa do funil, com o que ela exige. */
function moverDoPainel(o: Oportunidade) {
  const proxima: Partial<Record<Etapa, Etapa>> = {
    OPORTUNIDADE: 'NEGOCIACAO',
    NEGOCIACAO: 'PENDENTE',
    PENDENTE: 'ASSOCIADO',
  }
  if (proxima[o.etapa]) mover(o, proxima[o.etapa]!)
}
function soltar(e: DragEvent, para: Etapa) {
  const id = Number(e.dataTransfer?.getData('text/oportunidade'))
  const o = id ? obterOportunidade(id) : undefined
  if (o) mover(o, para)
}

const hora = () => new Date().toTimeString().slice(0, 5)
async function concluir(feito: () => void, titulo: string, texto: string) {
  feito()
  janela.value = null
  await recarregar()
  avisar(titulo, texto)
}
const aoAtribuir = (r: string) =>
  concluir(
    () => iniciarNegociacao(alvo.value!.id, r),
    'Negociação iniciada',
    `Responsável: ${r} · registrado por João Lucas em 19/10/2026 ${hora()}.`,
  )
const aoContrato = (modelo: string) =>
  concluir(
    () => {
      const id = alvo.value!.id
      gerarContrato(id, modelo)
      setTimeout(() => {
        concluirEnvio(id, false)
        void recarregar()
      }, 2500)
    },
    'Contrato gerado',
    `${modelo.replace(' PF · ', ' ')} criado. Envio para assinatura em processamento.`,
  )
const aoPerdido = (m: string, obs: string) =>
  concluir(
    () => marcarPerdido(alvo.value!.id, m, obs),
    'Oportunidade perdida',
    'Motivo registrado. Propostas e histórico preservados.',
  )
const aoNaoEncaixa = (c: string, m: string) =>
  concluir(
    () => registrarNaoEncaixa(alvo.value!.id, c, m),
    'Encerrada: não se encaixa',
    'Critério, motivo e evidência registrados. Contato preservado.',
  )
const aoTarefa = (t: { titulo: string; responsavel: string; prazo: string; descricao: string }) =>
  concluir(
    () => salvarTarefa(alvo.value!.id, t),
    'Tarefa salva',
    'Responsável e prazo registrados no histórico.',
  )
async function aoCriar(o: Oportunidade) {
  await recarregar()
  abrir(o)
  avisar(
    'Oportunidade criada',
    `${o.codigo} · ${o.nome}. Ainda não é associada — aparece em Associados só após a assinatura.`,
  )
}
async function reenviar(o: Oportunidade) {
  concluirEnvio(o.id, false)
  await recarregar()
  avisar('Envio refeito', 'Mesmo documento reenviado — nenhum contrato novo foi gerado.')
}
async function atualizarEnvio(o: Oportunidade) {
  concluirEnvio(o.id, false)
  await recarregar()
}
async function assinar(o: Oportunidade) {
  const x = registrarAssinatura(o.id)
  await recarregar()
  if (x?.etapa === 'ASSOCIADO')
    avisar(
      `${x.nome.split(' ')[0]} agora é ${x.feminino ? 'associada' : 'associado'}`,
      'Assinaturas concluídas. Cadastro criado em Associados — situação aguardando 1ª fatura.',
    )
}
async function aoConcluirTarefa(id: number) {
  if (!aberta.value) return
  concluirTarefa(aberta.value.id, id)
  await recarregar()
}
function carregarMais() {
  avisar(
    'Lista ilustrativa',
    'Os demais cards da contagem dependem do backend do funil.',
    undefined,
    'info',
  )
}
</script>

<template>
  <main class="pagina-oportunidades">
    <CabecalhoPagina
      titulo="Funil de vendas"
      subtitulo="Oportunidades em andamento e resultados comerciais. Antes da assinatura, o potencial cliente não aparece em Associados."
    />
    <AbasSegmento
      rotulo="Funil de vendas"
      :abas="[
        { rotulo: 'Visão geral', para: { name: 'funil' }, ativa: false },
        {
          rotulo: 'Oportunidades',
          contagem: `${abertas()} abertas`,
          para: { name: 'oportunidades' },
          ativa: true,
        },
      ]"
    />

    <div class="barra">
      <CampoBuscaTabela
        v-model="busca"
        rotulo="Buscar oportunidades"
        placeholder="Buscar por nome, telefone ou identificador…"
        :largura="460"
        @buscar="aplicar({ busca: $event })"
      />
      <PopoverFiltros
        v-model:aberto="filtrosAbertos"
        rotulo="Filtros de oportunidades"
        :largura="380"
        :contagem="filtrosAtivos.length"
        dica="Filtrar por etapa, origem, responsável, tarefas e período"
        @abrir="abrirFiltros"
        @aplicar="aplicar(rascunho)"
        @limpar="limparFiltros"
      >
        <ChipsFiltro v-model="rascunho.etapas" rotulo="Etapa ou resultado" :opcoes="ETAPAS" />
        <ChipsFiltro
          v-model="rascunho.origens"
          rotulo="Origem"
          :opcoes="ORIGENS.map((o: Origem) => ({ valor: o, rotulo: o }))"
        />
        <ChipsFiltro
          v-model="rascunho.responsaveis"
          rotulo="Responsável"
          :opcoes="[...RESPONSAVEIS_FUNIL, 'Sem responsável'].map((r) => ({ valor: r, rotulo: r }))"
        />
        <ChipsFiltro v-model="rascunho.tarefas" rotulo="Tarefas" :opcoes="TAREFAS" />
      </PopoverFiltros>
      <span class="espaco" />
      <span class="dica">Arraste os cards ou use ⋯ › Mover para · role para o lado →</span>
      <BotaoAcao variante="primario" :icone="mais19" @click="novaAberta = true"
        >Nova oportunidade</BotaoAcao
      >
    </div>

    <FiltrosAplicados
      v-if="filtrosAtivos.length"
      :filtros="filtrosAtivos"
      @remover="aplicar({ [$event]: [] })"
      @limpar="limparFiltros"
    />

    <div v-if="semResultado" class="estado">
      <EstadoSemResultados
        titulo="Nenhuma oportunidade encontrada"
        :texto="`Não há resultados para “${filtro.busca}” em nome, telefone ou identificador.`"
        :icone="mensagem33"
        acao="Limpar busca"
        @acao="aplicar({ busca: '' })"
      />
    </div>
    <div v-else class="quadro" role="region" aria-label="Quadro de oportunidades" tabindex="0">
      <section
        v-for="c in colunas"
        :key="c.valor"
        class="coluna"
        :class="{ resultado: c.resultado }"
        :style="{ '--cor-coluna': COR[c.valor].borda }"
        :aria-label="c.rotulo"
        @dragover.prevent
        @drop.prevent="soltar($event, c.valor)"
      >
        <header class="cabeca-coluna">
          <img :src="COR[c.valor].ponto" alt="" width="8" height="8" />
          <h2>{{ c.rotulo }}</h2>
          <span class="contagem">{{ carregando ? '—' : c.total }}</span>
          <span class="espaco" />
          <span v-if="c.resultado" class="rotulo-resultado">Resultado</span>
          <img v-else :src="reticencias17" alt="" width="16.8" height="16.8" />
        </header>
        <template v-if="carregando">
          <div v-for="n in 3" :key="n" class="esqueleto" aria-hidden="true" />
        </template>
        <template v-else>
          <p v-if="!c.cards.length && !c.ocultos" class="vazia">Nenhum card com este filtro</p>
          <CardOportunidade
            v-for="o in c.cards"
            :key="o.id"
            :oportunidade="o"
            @abrir="abrir(o)"
            @tarefa="abrirJanela('tarefa', o)"
            @mover="mover(o, $event)"
          />
          <button v-if="c.ocultos" type="button" class="mais" @click="carregarMais">
            + {{ c.ocultos }} cards · carregar mais
          </button>
        </template>
      </section>
    </div>
    <span class="visualmente-oculto" role="status">{{
      carregando ? 'Carregando oportunidades…' : ''
    }}</span>

    <footer class="rodape">
      <img :src="informacao14" alt="" width="14.4" height="14.4" />
      <p>
        Associados, Perdido e Não se encaixa são resultados finais. Cards em Associados são
        referências históricas da conversão — o cadastro fica em Associados.
      </p>
      <span class="espaco" />
      <span class="nota-dados">Dados ilustrativos</span>
    </footer>

    <JanelaNovaOportunidade v-model:aberta="novaAberta" @criada="aoCriar" />
    <PainelOportunidade
      :oportunidade="janela ? null : aberta"
      @fechar="fecharPainel"
      @atribuir="aberta && abrirJanela('atribuir', aberta)"
      @contrato="aberta && abrirJanela('contrato', aberta)"
      @tarefa="aberta && abrirJanela('tarefa', aberta)"
      @mover="aberta && moverDoPainel(aberta)"
      @reenviar="aberta && reenviar(aberta)"
      @atualizar="aberta && atualizarEnvio(aberta)"
      @assinar="aberta && assinar(aberta)"
      @concluir-tarefa="aoConcluirTarefa"
    />
    <JanelasEtapa
      :janela="janela"
      :oportunidade="alvo"
      :destino="destino"
      :motivo="bloqueio"
      @fechar="janela = null"
      @atribuir="aoAtribuir"
      @contrato="aoContrato"
      @perdido="aoPerdido"
      @nao-encaixa="aoNaoEncaixa"
      @tarefa="aoTarefa"
      @gerar-contrato="alvo && abrirJanela('contrato', alvo)"
    />
  </main>
</template>

<style scoped>
.pagina-oportunidades {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
  padding: 22px 32px 18px;
  line-height: normal;
}

.pagina-oportunidades > :deep(.cabecalho-pagina) {
  margin: 0;
}

.barra {
  display: flex;
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.dica {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-style: italic;
}

.estado {
  display: flex;
  justify-content: center;
  padding: 40px 0;
}

/* Quadro: colunas de 290 px a 16 px, com rolagem horizontal. */
.quadro {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  min-height: 600px;
  padding-bottom: 12px;
  overflow-x: auto;
}

.quadro:focus-visible {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.coluna {
  display: flex;
  flex: 0 0 290px;
  flex-direction: column;
  gap: 10px;
  box-sizing: border-box;
  padding: 12px;
  border: 1px solid var(--cor-coluna);
  border-top-width: 4px;
  border-radius: 12px;
  background: var(--cor-destaque-suave);
}

.coluna.resultado {
  background: var(--cor-superficie-2);
}

.cabeca-coluna {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.cabeca-coluna img {
  display: block;
}

.cabeca-coluna h2 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.contagem {
  padding: 0 8px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 600;
}

.resultado .contagem {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.rotulo-resultado {
  color: var(--cor-texto-2);
  font-size: 11px;
  font-weight: 500;
}

.vazia {
  margin: 0;
  padding: 12px 4px;
  color: var(--cor-texto-2);
  font-size: 12px;
  text-align: center;
}

.esqueleto {
  height: 120px;
  border-radius: 10px;
  background: var(--cor-superficie);
  opacity: 0.7;
}

.mais {
  align-self: flex-start;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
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
