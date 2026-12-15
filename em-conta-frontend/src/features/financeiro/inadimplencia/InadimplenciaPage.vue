<script setup lang="ts">
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { listarUsinas, opcoesInstituicoes } from '@/features/usinas/usinas-api'
import { describeApiError } from '@/shared/api/errors'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'

import { useArrasteQuadro } from './arraste-quadro'
import CartaoCasoConteudo from './CartaoCasoConteudo.vue'
import {
  chavesInadimplencia,
  COLUNAS,
  consultaDoFiltro,
  filtroDaUrl,
  FILTRO_VAZIO,
  moeda,
  obterQuadro,
  ordemColuna,
  parametrosQuadro,
  ROTULO_COLUNA,
  ROTULO_ORIGEM,
  ROTULO_RECORTE,
  sincronizarInadimplencia,
  urlExportacaoInadimplencia,
  type Cartao,
  type Coluna,
  type FiltroQuadro,
  type Origem,
  type Recorte,
} from './inadimplencia-api'
import JanelaCasoInadimplencia from './JanelaCasoInadimplencia.vue'

/**
 * Financeiro — Inadimplência: o quadro da régua, uma coluna por etapa (1 a 9) com a quantidade e o valor, e
 * um cartão por caso aberto. Busca, filtros e recortes vivem na URL; a exportação usa o mesmo filtro. O cartão
 * abre o caso (JanelaCasoInadimplencia). Regras em docs/inadimplencia.md do backend.
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()
const cliente = useQueryClient()
const { data: sessao } = useSessao()
const podeTratar = computed(() => temPermissao(sessao.value, 'inadimplencia:tratar'))

const RECORTES = (Object.keys(ROTULO_RECORTE) as Recorte[]).map((valor) => ({
  valor,
  rotulo: ROTULO_RECORTE[valor],
}))
const inteiro = (v: string) => (/^\d{1,5}$/.test(v) ? v : '')
const decimal = (v: string) => (/^\d{1,9}([.,]\d{1,2})?$/.test(v) ? v : '')

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)

const consulta = consultaDoFiltro
const aplicar = (m: Partial<FiltroQuadro>) =>
  void router.push({ query: consulta({ ...filtro.value, ...m }) })

const quadro = useQuery({
  queryKey: computed(() => chavesInadimplencia.quadro(filtro.value)),
  queryFn: () => obterQuadro(http, parametrosQuadro(filtro.value)),
  placeholderData: keepPreviousData,
})
const cartoes = computed(() => quadro.data.value?.cartoes ?? [])
const porColuna = computed(() =>
  COLUNAS.map((coluna) => ({
    coluna,
    total: quadro.data.value?.totais.find((t) => t.coluna === coluna),
    cartoes: cartoes.value
      .filter((k) => k.coluna === coluna)
      .sort((a, b) => b.dias - a.dias || b.totalVencido - a.totalVencido),
  })),
)
const resumo = computed(() => ({
  casos: cartoes.value.length,
  vencido: cartoes.value.reduce((s, k) => s + k.totalVencido, 0),
  contatar: cartoes.value.filter((k) => k.contatarHoje).length,
  atrasados: cartoes.value.filter((k) => k.atrasadoNaRegua).length,
}))

const instituicoes = useQuery({
  queryKey: ['instituicoes', 'opcoes', true],
  queryFn: () => opcoesInstituicoes(http, true),
  retry: false,
})
const equipe = useQuery({ queryKey: ['equipe'], queryFn: () => listarEquipe(http), retry: false })
// Lista completa de usinas (consulta de usinas, todas as páginas, por nome).
const usinas = useQuery({
  queryKey: ['usinas', 'todas'],
  queryFn: async () => {
    const todas: [number, string][] = []
    for (let pagina = 0; ; pagina++) {
      const p = await listarUsinas(http, {
        busca: '',
        uf: '',
        ordenacao: 'NOME',
        pagina,
        tamanho: 100,
      })
      p.itens.forEach((u) => todas.push([u.id, u.nome]))
      if (pagina + 1 >= p.totalPaginas) return todas
    }
  },
  retry: false,
})
const usinasConhecidas = computed(() => usinas.data.value ?? [])
const nomeDe = (lista: { id: number; nome: string }[] | undefined, id: string) =>
  lista?.find((x) => String(x.id) === id)?.nome ?? `#${id}`

const opcoesInvestidor = computed(() => [
  { valor: '', rotulo: 'Todos' },
  ...(instituicoes.data.value ?? []).map((i) => ({ valor: String(i.id), rotulo: i.nome })),
])
const opcoesUsina = computed(() => [
  { valor: '', rotulo: 'Todas' },
  ...usinasConhecidas.value.map(([id, nome]) => ({ valor: String(id), rotulo: nome })),
])
const opcoesResponsavel = computed(() => [
  { valor: '', rotulo: 'Todos' },
  { valor: 'sem', rotulo: 'Sem responsável' },
  ...(equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome })),
])
const opcoesOrigem = [
  { valor: '', rotulo: 'Todas' },
  ...(Object.keys(ROTULO_ORIGEM) as Origem[]).map((o) => ({ valor: o, rotulo: ROTULO_ORIGEM[o] })),
]

const filtrosAbertos = ref(false)
const rascunho = ref<FiltroQuadro>({ ...FILTRO_VAZIO })
function abrirFiltros() {
  rascunho.value = { ...filtro.value, recortes: [...filtro.value.recortes] }
}
function aplicarFiltros() {
  const r = rascunho.value
  const limpo = {
    ...r,
    diasMinimo: inteiro(r.diasMinimo.trim()),
    diasMaximo: inteiro(r.diasMaximo.trim()),
    valorMinimo: decimal(r.valorMinimo.trim()),
    valorMaximo: decimal(r.valorMaximo.trim()),
  }
  aplicar({ ...limpo, busca: filtro.value.busca })
}
const limparFiltros = () => aplicar({ ...FILTRO_VAZIO })

const filtrosAtivos = computed(() => {
  const f = filtro.value
  const a: { chave: keyof FiltroQuadro | 'dias' | 'valor'; rotulo: string }[] = []
  if (f.instituicaoId)
    a.push({
      chave: 'instituicaoId',
      rotulo: `Investidor: ${nomeDe(instituicoes.data.value, f.instituicaoId)}`,
    })
  if (f.usinaId)
    a.push({
      chave: 'usinaId',
      rotulo: `Usina: ${usinasConhecidas.value.find(([id]) => String(id) === f.usinaId)?.[1] ?? `#${f.usinaId}`}`,
    })
  if (f.responsavel)
    a.push({
      chave: 'responsavel',
      rotulo:
        f.responsavel === 'sem'
          ? 'Sem responsável'
          : `Responsável: ${nomeDe(equipe.data.value, f.responsavel)}`,
    })
  if (f.diasMinimo || f.diasMaximo)
    a.push({
      chave: 'dias',
      rotulo: `Dias: ${f.diasMinimo || '0'} a ${f.diasMaximo || '…'}`,
    })
  if (f.valorMinimo || f.valorMaximo)
    a.push({
      chave: 'valor',
      rotulo: `Valor: ${f.valorMinimo || '0'} a ${f.valorMaximo || '…'}`,
    })
  if (f.origem) a.push({ chave: 'origem', rotulo: `Origem: ${ROTULO_ORIGEM[f.origem]}` })
  f.recortes.forEach((r) => a.push({ chave: 'recortes', rotulo: ROTULO_RECORTE[r] }))
  return a.map((x, i) => ({ ...x, chave: `${x.chave}:${i}` }))
})
function removerFiltro(chave: string) {
  const [campo, indice] = chave.split(':')
  if (campo === 'dias') aplicar({ diasMinimo: '', diasMaximo: '' })
  else if (campo === 'valor') aplicar({ valorMinimo: '', valorMaximo: '' })
  else if (campo === 'recortes') {
    const rotulo = filtrosAtivos.value[Number(indice)]?.rotulo
    aplicar({ recortes: filtro.value.recortes.filter((r) => ROTULO_RECORTE[r] !== rotulo) })
  } else aplicar({ [campo!]: '' } as Partial<FiltroQuadro>)
}
const alternarRecorte = (r: Recorte) =>
  aplicar({
    recortes: filtro.value.recortes.includes(r)
      ? filtro.value.recortes.filter((x) => x !== r)
      : [...filtro.value.recortes, r],
  })

function exportar() {
  window.location.assign(urlExportacaoInadimplencia(filtro.value))
}

const sincronizacao = useMutation({
  mutationFn: () => sincronizarInadimplencia(http),
  onSuccess: (s) => {
    void cliente.invalidateQueries({ queryKey: chavesInadimplencia.todas })
    avisar(
      'Quadro conferido',
      `${s.abertos} caso(s) aberto(s), ${s.atualizados} atualizado(s), ${s.regularizados} regularizado(s).`,
      undefined,
      'info',
    )
  },
})

const aberto = ref<number | null>(null)
/** Coluna em que o cartão foi solto: o modal abre no movimento com ela. */
const destino = ref<Coluna | null>(null)
function abrir(id: number) {
  destino.value = null
  aberto.value = id
}
function fechar() {
  aberto.value = null
  destino.value = null
  if (route.query.caso !== undefined) {
    const resto = { ...route.query }
    delete resto.caso
    void router.replace({ query: resto })
  }
}
// Aberto pela notificação do sino: /financeiro/inadimplencia?caso=ID.
watch(
  () => route.query.caso,
  (v) => {
    if (typeof v === 'string' && /^\d{1,18}$/.test(v)) abrir(Number(v))
  },
  { immediate: true },
)

// Arrastar e soltar (só com inadimplencia:tratar), por ponteiro: o cartão levanta e acompanha o ponteiro, um espaço
// reservado marca o destino e os outros cartões abrem espaço. Solto noutra coluna, o cartão fica lá enquanto o modal
// do movimento está aberto; cancelar o devolve à origem, animado. Pelo teclado, o "Mover" do modal continua valendo.
const arraste = useArrasteQuadro({
  podeTratar,
  aoSoltar: (k, coluna) => {
    destino.value = coluna
    aberto.value = k.id
  },
})
function clicar(id: number) {
  if (!arraste.deveIgnorarClique()) abrir(id)
}
function aoFecharModal() {
  void arraste.desfazer()
  fechar()
}
// Depois do movimento gravado, o cartão pendente sai quando o quadro recarrega.
watch(
  () => quadro.dataUpdatedAt.value,
  () => arraste.concluir(),
)

type ItemColuna = { tipo: 'cartao'; k: Cartao } | { tipo: 'vaga' }
/** Cartões de cada coluna com o arraste em curso (espaço reservado) e o cartão solto aguardando o modal. */
const listas = computed(() => {
  const p = arraste.pendente.value
  const emArraste = arraste.estado.ativo ? arraste.estado.cartao : null
  const vaga = arraste.vaga.value
  const mapa = new Map<Coluna, ItemColuna[]>()
  for (const col of porColuna.value) {
    const itens: ItemColuna[] = col.cartoes
      .filter((k) => k.id !== emArraste?.id && !(p && k.id === p.id && p.destino !== col.coluna))
      .map((k) => ({ tipo: 'cartao', k }))
    if (p && p.destino === col.coluna) {
      const k = cartoes.value.find((c) => c.id === p.id)
      if (k && !itens.some((i) => i.tipo === 'cartao' && i.k.id === k.id))
        itens.splice(Math.min(p.indice, itens.length), 0, { tipo: 'cartao', k })
    }
    if (vaga && vaga.coluna === col.coluna)
      itens.splice(Math.min(vaga.indice, itens.length), 0, { tipo: 'vaga' })
    mapa.set(col.coluna, itens)
  }
  return mapa
})
const estiloFlutuante = computed(() => ({
  left: `${arraste.estado.x}px`,
  top: `${arraste.estado.y}px`,
  width: `${arraste.estado.largura}px`,
}))
</script>

<template>
  <main class="pagina-inadimplencia">
    <CabecalhoPagina
      titulo="Inadimplência"
      subtitulo="Um caso por associado com cobrança vencida, na coluna da régua (D+n em dias corridos desde o vencimento mais antigo). A coluna mostra o que foi feito; o selo, o que falta fazer."
    >
      <template #acoes>
        <BotaoAcao
          v-if="podeTratar"
          :desabilitado="sincronizacao.isPending.value"
          @click="sincronizacao.mutate()"
        >
          Conferir agora
        </BotaoAcao>
        <BotaoAcao :icone="planilha19" @click="exportar">Exportar</BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Inadimplência"
      :abas="[
        { rotulo: 'Quadro', para: { name: 'inadimplencia', query: route.query }, ativa: true },
        {
          rotulo: 'Indicadores',
          para: { name: 'inadimplencia-indicadores', query: consultaDoFiltro(filtro) },
          ativa: false,
        },
      ]"
    />

    <section class="indicadores" aria-label="Totais do filtro">
      <CartaoValor rotulo="Casos abertos" :valor="resumo.casos" legenda="No filtro" />
      <CartaoValor
        rotulo="Total vencido"
        :valor="moeda(resumo.vencido)"
        legenda="Em Conta e GDASH"
      />
      <CartaoValor
        rotulo="Contatar hoje"
        :valor="resumo.contatar"
        :legenda="
          quadro.data.value && !quadro.data.value.diaUtil
            ? 'Hoje não é dia útil'
            : 'Colunas 1 a 6, sem contato hoje'
        "
      />
      <CartaoValor
        rotulo="Atrasados na régua"
        tom="erro"
        :valor="resumo.atrasados"
        legenda="A coluna sugerida pelos dias está à frente"
      />
    </section>

    <section class="cartao" aria-label="Quadro de inadimplência">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar casos"
          placeholder="Buscar por associado ou UC…"
          :largura="420"
          @buscar="aplicar({ busca: $event })"
        />
        <div class="recortes" role="group" aria-label="Recortes rápidos">
          <button
            v-for="r in RECORTES"
            :key="r.valor"
            type="button"
            class="recorte"
            :aria-pressed="filtro.recortes.includes(r.valor)"
            @click="alternarRecorte(r.valor)"
          >
            {{ r.rotulo }}
          </button>
        </div>
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros do quadro de inadimplência"
          :largura="380"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por investidor, usina, responsável, dias, valor, origem e recortes"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <CampoEscolhaFiltro
            v-model="rascunho.instituicaoId"
            rotulo="Investidor"
            :opcoes="opcoesInvestidor"
          />
          <CampoEscolhaFiltro v-model="rascunho.usinaId" rotulo="Usina" :opcoes="opcoesUsina" />
          <CampoEscolhaFiltro
            v-model="rascunho.responsavel"
            rotulo="Responsável"
            :opcoes="opcoesResponsavel"
          />
          <div class="faixa">
            <CampoEntrada v-model="rascunho.diasMinimo" rotulo="Dias de" placeholder="0" />
            <CampoEntrada v-model="rascunho.diasMaximo" rotulo="até" placeholder="…" />
          </div>
          <div class="faixa">
            <CampoEntrada
              v-model="rascunho.valorMinimo"
              rotulo="Valor de (R$)"
              placeholder="0,00"
            />
            <CampoEntrada v-model="rascunho.valorMaximo" rotulo="até (R$)" placeholder="…" />
          </div>
          <CampoEscolhaFiltro v-model="rascunho.origem" rotulo="Origem" :opcoes="opcoesOrigem" />
          <ChipsFiltro v-model="rascunho.recortes" rotulo="Recortes" :opcoes="RECORTES" />
        </PopoverFiltros>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />
      <AlertaMensagem v-if="sincronizacao.isError.value" tipo="erro">{{
        describeApiError(sincronizacao.error.value)
      }}</AlertaMensagem>

      <p v-if="quadro.isPending.value" role="status">Carregando o quadro…</p>
      <AlertaMensagem v-else-if="quadro.isError.value" tipo="erro">{{
        describeApiError(quadro.error.value)
      }}</AlertaMensagem>
      <div v-else class="quadro">
        <section
          v-for="col in porColuna"
          :key="col.coluna"
          class="coluna"
          :class="{ 'coluna--alvo': arraste.estado.ativo && arraste.estado.alvo === col.coluna }"
          :aria-label="ROTULO_COLUNA[col.coluna]"
          :data-coluna="col.coluna"
        >
          <header class="cabeca-coluna">
            <h2>{{ ordemColuna(col.coluna) }}. {{ ROTULO_COLUNA[col.coluna] }}</h2>
            <span class="total-coluna">
              {{ col.total?.quantidade ?? 0 }} · {{ moeda(col.total?.valor ?? 0) }}
            </span>
          </header>
          <p v-if="!listas.get(col.coluna)?.length" class="vazia">Nenhum caso</p>
          <TransitionGroup tag="div" name="cartao" class="lista-cartoes">
            <template
              v-for="(item, i) in listas.get(col.coluna)"
              :key="item.tipo === 'vaga' ? 'vaga' : item.k.id"
            >
              <div
                v-if="item.tipo === 'vaga'"
                class="vaga"
                data-vaga
                aria-hidden="true"
                :style="{ height: `${arraste.estado.altura}px` }"
              />
              <button
                v-else
                type="button"
                class="cartao-caso"
                :class="{ 'cartao-caso--pendente': arraste.pendente.value?.id === item.k.id }"
                :data-cartao="item.k.id"
                :aria-label="`${item.k.associadoNome}, D+${item.k.dias}, ${moeda(item.k.totalVencido)}`"
                @click="clicar(item.k.id)"
                @pointerdown="arraste.aoPressionar($event, item.k, i)"
              >
                <CartaoCasoConteudo :k="item.k" />
              </button>
            </template>
          </TransitionGroup>
        </section>
      </div>
    </section>
    <Teleport to="body">
      <div
        v-if="arraste.estado.ativo && arraste.estado.cartao"
        class="cartao-caso cartao-flutuante"
        data-cartao-flutuante
        aria-hidden="true"
        :style="estiloFlutuante"
      >
        <CartaoCasoConteudo :k="arraste.estado.cartao" />
      </div>
    </Teleport>
    <JanelaCasoInadimplencia
      :id="aberto"
      :destino
      @movido="arraste.confirmar()"
      @fechar="aoFecharModal"
    />
  </main>
</template>

<style scoped>
.pagina-inadimplencia {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
  padding: 22px 32px 20px;
}
.indicadores {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.cartao {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}
.barra {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.espaco {
  flex: 1;
}
.recortes {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.recorte {
  padding: 6px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 999px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.recorte[aria-pressed='true'] {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque);
  color: #fff;
}
.faixa {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.quadro {
  display: grid;
  grid-auto-columns: minmax(250px, 1fr);
  grid-auto-flow: column;
  gap: 12px;
  overflow-x: auto;
  padding-bottom: 8px;
}
.coluna {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 200px;
  padding: 10px;
  border-radius: 10px;
  background: var(--cor-superficie-2);
}
.coluna {
  transition:
    background-color 160ms ease,
    box-shadow 160ms ease;
}
.coluna--alvo {
  background: color-mix(in srgb, var(--cor-destaque) 12%, var(--cor-superficie-2));
  box-shadow: inset 0 0 0 2px var(--cor-destaque);
}
.lista-cartoes {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
/* Os outros cartões abrem espaço e fecham a lacuna com transição. */
.cartao-move {
  transition: transform 220ms cubic-bezier(0.2, 0.8, 0.2, 1);
}
.cartao-enter-active,
.cartao-leave-active {
  transition:
    opacity 160ms ease,
    transform 160ms ease;
}
.cartao-enter-from,
.cartao-leave-to {
  opacity: 0;
  transform: scale(0.97);
}
.vaga {
  box-sizing: border-box;
  border: 2px dashed var(--cor-destaque);
  border-radius: 8px;
  background: color-mix(in srgb, var(--cor-destaque) 8%, transparent);
}
.cartao-caso--pendente {
  border-color: var(--cor-destaque);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--cor-destaque) 35%, transparent);
}
/* O cartão levantado acompanha o ponteiro. */
.cartao-flutuante {
  position: fixed;
  z-index: 1000;
  box-sizing: border-box;
  margin: 0;
  pointer-events: none;
  box-shadow:
    0 14px 28px rgb(0 0 0 / 18%),
    0 4px 10px rgb(0 0 0 / 12%);
  cursor: grabbing;
  transform: rotate(2deg) scale(1.03);
  transform-origin: center;
}
.cartao-caso {
  touch-action: none;
  user-select: none;
}
@media (prefers-reduced-motion: reduce) {
  .coluna,
  .cartao-move,
  .cartao-enter-active,
  .cartao-leave-active {
    transition: none;
  }
  .cartao-flutuante {
    transform: none;
  }
}
.cabeca-coluna h2 {
  margin: 0;
  font-size: 14px;
}
.total-coluna {
  color: var(--cor-texto-2);
  font-size: 12px;
}
.vazia {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 13px;
}
.cartao-caso {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.cartao-caso:hover,
.cartao-caso:focus-visible {
  border-color: var(--cor-destaque);
}
.nome {
  font-size: 14px;
}
.linha-valor {
  font-size: 13px;
}
.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}
.selos {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
</style>
