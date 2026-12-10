<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQuery } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { competenciasRecentes } from '@/features/financeiro/faturas/faturas-api'
import { opcoesInstituicoes } from '@/features/usinas/usinas-api'
import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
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
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'

import {
  chavesCobrancasGdash,
  listarCobrancasGdash,
  moeda,
  ROTULOS_SITUACAO_GDASH,
  TAMANHOS_GDASH,
  urlExportacaoGdash,
  type FiltroCobrancasGdash,
  type SituacaoGdash,
} from './cobrancas-gdash-api'
import JanelaCobrancaGdash from './JanelaCobrancaGdash.vue'
import TabelaCobrancasGdash from './TabelaCobrancasGdash.vue'

/**
 * Financeiro — Histórico do GDASH: cobranças importadas do sistema anterior, somente leitura (decisões de
 * 10/12/2026). O financeiro acompanha as em aberto e registra a baixa manual até migrarem para a Solução 360.
 * Busca, filtros e página vivem na URL.
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

const SITUACOES = (Object.keys(ROTULOS_SITUACAO_GDASH) as SituacaoGdash[]).map((valor) => ({
  valor,
  rotulo: ROTULOS_SITUACAO_GDASH[valor],
}))
const PADRAO_TAMANHO = TAMANHOS_GDASH[0]

function filtroDaUrl(q: LocationQuery): FiltroCobrancasGdash {
  const texto = (v: unknown) => (typeof v === 'string' ? v : '')
  const inteiro = (v: unknown, padrao: number) => {
    const n = Number(texto(v))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tamanho = inteiro(q.tamanho, PADRAO_TAMANHO)
  return {
    busca: texto(q.busca).slice(0, 100),
    situacao: texto(q.situacao)
      .split(',')
      .filter((s): s is SituacaoGdash => s in ROTULOS_SITUACAO_GDASH),
    competencia: texto(q.competencia),
    associado: texto(q.associado),
    instituicao: texto(q.investidor),
    baixaManual: texto(q.baixaManual) === '1',
    pagina: inteiro(q.pagina, 0),
    tamanho: (TAMANHOS_GDASH as readonly number[]).includes(tamanho) ? tamanho : PADRAO_TAMANHO,
  }
}
const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)

function consulta(f: FiltroCobrancasGdash) {
  const q: Record<string, string | undefined> = {
    busca: f.busca || undefined,
    situacao: f.situacao.length ? f.situacao.join(',') : undefined,
    competencia: f.competencia || undefined,
    associado: f.associado || undefined,
    investidor: f.instituicao || undefined,
    baixaManual: f.baixaManual ? '1' : undefined,
    pagina: f.pagina ? String(f.pagina) : undefined,
    tamanho: f.tamanho !== PADRAO_TAMANHO ? String(f.tamanho) : undefined,
  }
  return Object.fromEntries(Object.entries(q).filter(([, v]) => v !== undefined)) as Record<
    string,
    string
  >
}
function aplicar(mudancas: Partial<FiltroCobrancasGdash>) {
  void router.push({ query: consulta({ ...filtro.value, pagina: 0, ...mudancas }) })
}

const lista = useQuery({
  queryKey: computed(() => chavesCobrancasGdash.lista(filtro.value)),
  queryFn: () => listarCobrancasGdash(http, filtro.value),
  placeholderData: keepPreviousData,
})
const carregando = computed(
  () => !lista.isError.value && (lista.isPending.value || lista.isPlaceholderData.value),
)
const itens = computed(() => lista.data.value?.itens ?? [])
const totais = computed(() => lista.data.value?.totais)

const instituicoes = useQuery({
  queryKey: ['instituicoes', 'opcoes', true],
  queryFn: () => opcoesInstituicoes(http, true),
  retry: false,
})
const nomeInvestidor = (id: string) =>
  instituicoes.data.value?.find((i) => String(i.id) === id)?.nome ?? `#${id}`

const filtrosAbertos = ref(false)
const rascunho = ref({
  situacao: [] as SituacaoGdash[],
  competencia: '',
  instituicao: '',
  baixaManual: '',
})
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    situacao: [...f.situacao],
    competencia: f.competencia,
    instituicao: f.instituicao,
    baixaManual: f.baixaManual ? '1' : '',
  }
}
function aplicarFiltros() {
  const r = rascunho.value
  aplicar({
    situacao: r.situacao,
    competencia: r.competencia,
    instituicao: r.instituicao,
    baixaManual: r.baixaManual === '1',
  })
}
const limparFiltros = () =>
  aplicar({
    busca: '',
    situacao: [],
    competencia: '',
    associado: '',
    instituicao: '',
    baixaManual: false,
  })

const opcoesCompetencia = [
  { valor: '', rotulo: 'Todas' },
  ...competenciasRecentes().map((v) => ({ valor: v, rotulo: v })),
]
const opcoesInvestidor = computed(() => [
  { valor: '', rotulo: 'Todos' },
  ...(instituicoes.data.value ?? []).map((i) => ({ valor: String(i.id), rotulo: i.nome })),
])

const filtrosAtivos = computed(() => {
  const f = filtro.value
  const ativos: { chave: string; rotulo: string }[] = []
  if (f.situacao.length)
    ativos.push({
      chave: 'situacao',
      rotulo: `Situação: ${f.situacao.map((s) => ROTULOS_SITUACAO_GDASH[s]).join(', ')}`,
    })
  if (f.competencia) ativos.push({ chave: 'competencia', rotulo: `Competência: ${f.competencia}` })
  if (f.associado)
    ativos.push({
      chave: 'associado',
      rotulo: `Associado: ${itens.value[0]?.associadoNome ?? `#${f.associado}`}`,
    })
  if (f.instituicao)
    ativos.push({ chave: 'instituicao', rotulo: `Investidor: ${nomeInvestidor(f.instituicao)}` })
  if (f.baixaManual) ativos.push({ chave: 'baixaManual', rotulo: 'Com baixa manual' })
  return ativos
})
function removerFiltro(chave: string) {
  const vazio: Partial<FiltroCobrancasGdash> =
    chave === 'situacao'
      ? { situacao: [] }
      : chave === 'baixaManual'
        ? { baixaManual: false }
        : ({ [chave]: '' } as Partial<FiltroCobrancasGdash>)
  aplicar(vazio)
}
const temFiltro = computed(() => !!(filtro.value.busca || filtrosAtivos.value.length))

function exportar() {
  window.location.assign(urlExportacaoGdash(filtro.value))
}

const aberta = ref<number | null>(null)
</script>

<template>
  <main class="pagina-gdash">
    <CabecalhoPagina
      titulo="Histórico do GDASH"
      subtitulo="Cobranças importadas do sistema anterior. Somente leitura: não vão à Solução 360, não notificam e não geram comissão."
    >
      <template #acoes>
        <BotaoAcao :icone="planilha19" @click="exportar">Exportar</BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Financeiro"
      :abas="[
        { rotulo: 'Faturas', para: { name: 'faturas' }, ativa: false },
        { rotulo: 'Cobranças', para: { name: 'cobrancas' }, ativa: false },
        { rotulo: 'Links de renegociação', para: { name: 'links' }, ativa: false },
        {
          rotulo: 'Histórico do GDASH',
          contagem: lista.data.value?.totalItens,
          para: { name: 'cobrancas-gdash' },
          ativa: true,
        },
      ]"
    />

    <section class="indicadores" aria-label="Totais do filtro">
      <CartaoValor
        rotulo="Valor total"
        :valor="totais ? moeda(totais.total) : '—'"
        legenda="Cobranças do filtro"
      />
      <CartaoValor
        rotulo="Pago"
        :valor="totais ? moeda(totais.pago) : '—'"
        legenda="No GDASH ou por baixa manual"
      />
      <CartaoValor
        rotulo="Em aberto"
        :valor="totais ? moeda(totais.aberto) : '—'"
        legenda="Vencidas e aguardando pagamento"
      />
      <CartaoValor
        rotulo="dos quais vencido"
        prefixo="↳"
        tom="erro"
        :valor="totais ? moeda(totais.vencido) : '—'"
        legenda="Parte do aberto — não somar"
      />
    </section>

    <section class="cartao" aria-label="Cobranças do GDASH">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar cobranças do GDASH"
          placeholder="Buscar por associado, UC ou id do GDASH…"
          :largura="520"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros do histórico do GDASH"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por situação, competência, investidor e baixa manual"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro v-model="rascunho.situacao" rotulo="Situação" :opcoes="SITUACOES" />
          <CampoEscolhaFiltro
            v-model="rascunho.competencia"
            rotulo="Competência"
            :icone="calendario19"
            :opcoes="opcoesCompetencia"
          />
          <CampoEscolhaFiltro
            v-if="instituicoes.data.value?.length"
            v-model="rascunho.instituicao"
            rotulo="Investidor"
            :icone="usina19"
            :opcoes="opcoesInvestidor"
          />
          <CampoEscolhaFiltro
            v-model="rascunho.baixaManual"
            rotulo="Baixa manual"
            :icone="informacao14"
            :opcoes="[
              { valor: '', rotulo: 'Todas' },
              { valor: '1', rotulo: 'Só com baixa manual' },
            ]"
          />
        </PopoverFiltros>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <TabelaCobrancasGdash
        v-if="!lista.isError.value && (carregando || itens.length)"
        :itens
        :carregando
        @abrir="aberta = $event.id"
      />
      <span class="visualmente-oculto" role="status">{{
        carregando ? 'Carregando cobranças do GDASH…' : ''
      }}</span>

      <div v-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar o histórico do GDASH"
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
          v-if="temFiltro"
          titulo="Nenhuma cobrança encontrada"
          texto="Nenhuma cobrança do GDASH corresponde à busca e aos filtros."
          :icone="mensagem33"
          acao="Limpar filtros"
          @acao="limparFiltros"
        />
        <EstadoSemResultados
          v-else
          titulo="Nenhuma cobrança importada"
          texto="O histórico do GDASH aparece aqui depois da importação (docs/importacao-gdash.md)."
          :icone="mensagem33"
        />
      </div>
      <PaginacaoTabela
        v-else-if="lista.data.value && !carregando"
        :pagina="filtro.pagina"
        :total-paginas="lista.data.value.totalPaginas"
        :total-itens="lista.data.value.totalItens"
        :itens-na-pagina="itens.length"
        :tamanho="filtro.tamanho"
        :tamanhos="TAMANHOS_GDASH"
        rotulo="cobranças"
        @ir="router.push({ query: consulta({ ...filtro, pagina: $event }) })"
        @tamanho="aplicar({ tamanho: $event })"
      />
    </section>

    <JanelaCobrancaGdash :id="aberta" @fechar="aberta = null" />
  </main>
</template>

<style scoped>
.pagina-gdash {
  display: flex;
  flex-direction: column;
  gap: 16px;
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
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}
.barra {
  display: flex;
  gap: 8px;
  align-items: center;
}
.espaco {
  flex: 1;
}
.estado {
  padding: 24px 0;
}
</style>
