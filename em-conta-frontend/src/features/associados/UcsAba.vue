<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import SeloContorno from '@/shared/components/SeloContorno.vue'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'

import { chaves, listarUcs, type Associado, type UnidadeConsumidora } from './associados-api'
import {
  complementoDaUc,
  SELO_SITUACAO_UC,
  type ComplementoUc,
  type SituacaoUc,
} from './detalhe/ucs-demo.mock'
import { normalizar } from './simulacao.mock'
import { useVinculosUsina } from './vinculos-usina'

/**
 * Aba "Unidades consumidoras" do associado (AD-02, AD-22 a AD-24, OV-D13 e a exportação de UCs,
 * lidos pelo MCP figma): cartão com título de 17 px, Exportar e Vincular UC; a barra com a busca de
 * 560 px, o filtro e a dica de rolagem em itálico; a tabela de 16 colunas (2364 px) que rola na
 * horizontal, com os filtros aplicados acima e o rodapé de 12 px. As UCs vêm da API (número,
 * denominação, endereço, concessionária) e a geradora vem do vínculo vigente; situação, tipo,
 * modalidade, consumo, desconto, contrato, economia, vencimento e saldo vêm do complemento
 * demonstrativo (ucs-demo.mock.ts). Clicar na linha abre a edição da UC.
 */
const props = defineProps<{ associado: Associado; podeCadastrar: boolean }>()
const emit = defineEmits<{ vincular: [] }>()

const http = useHttpClient()
const router = useRouter()
const { data: sessao } = useSessao()
const podeEditar = computed(() => temPermissao(sessao.value, 'ucs:editar'))

const ucs = useQuery({
  queryKey: computed(() => chaves.ucs(props.associado.id)),
  queryFn: () => listarUcs(http, props.associado.id),
})
const { vigentePorUc } = useVinculosUsina(computed(() => props.associado.id))

interface LinhaUc {
  uc: UnidadeConsumidora
  extra: ComplementoUc | undefined
  geradora: string
}

const linhas = computed<LinhaUc[]>(() =>
  (ucs.data.value ?? []).map((uc) => {
    const extra = complementoDaUc(uc.numero)
    return {
      uc,
      extra,
      geradora: vigentePorUc.value.get(uc.id)?.usina.nome ?? extra?.geradora ?? '',
    }
  }),
)

const busca = ref('')
const buscaAplicada = ref('')
const filtros = ref({
  situacao: '',
  tipo: '',
  geradora: '',
  concessionaria: '',
  conexao: '',
  modalidade: '',
})
type ChaveFiltro = keyof typeof filtros.value

const filtradas = computed(() => {
  const termo = normalizar(buscaAplicada.value.trim())
  const f = filtros.value
  return linhas.value.filter(({ uc, extra, geradora }) => {
    const texto = normalizar(
      [uc.numero, extra?.novoNumero, uc.endereco, uc.denominacao, geradora]
        .filter(Boolean)
        .join(' '),
    )
    return (
      (!termo || texto.includes(termo)) &&
      (!f.situacao || extra?.situacao === f.situacao) &&
      (!f.tipo || extra?.tipo === f.tipo) &&
      (!f.geradora || geradora === f.geradora) &&
      (!f.concessionaria || uc.concessionariaNome === f.concessionaria) &&
      (!f.conexao || extra?.conexao === f.conexao) &&
      (!f.modalidade || extra?.modalidade === f.modalidade)
    )
  })
})

// Popover "Filtros de UCs" (OV-D13): uma escolha por grupo, aplicada ao confirmar.
const filtrosAbertos = ref(false)
const rascunho = ref({ ...filtros.value })
const opcoes = (lista: string[]) => lista.map((v) => ({ valor: v, rotulo: v }))
const distintos = (valores: (string | undefined)[]) =>
  [...new Set(valores.filter((v): v is string => Boolean(v)))].sort((a, b) => a.localeCompare(b))
const GRUPOS = computed(() => [
  {
    chave: 'situacao' as const,
    rotulo: 'Status',
    opcoes: (Object.keys(SELO_SITUACAO_UC) as SituacaoUc[]).map((s) => ({
      valor: s,
      rotulo: SELO_SITUACAO_UC[s].rotulo,
    })),
  },
  { chave: 'tipo' as const, rotulo: 'Tipo', opcoes: opcoes(['Recebedora', 'Geradora']) },
  {
    chave: 'geradora' as const,
    rotulo: 'Geradora',
    opcoes: opcoes(distintos(linhas.value.map((l) => l.geradora))),
  },
  {
    chave: 'concessionaria' as const,
    rotulo: 'Concessionária',
    opcoes: opcoes(distintos(linhas.value.map((l) => l.uc.concessionariaNome))),
  },
  {
    chave: 'conexao' as const,
    rotulo: 'Tipo de conexão',
    opcoes: opcoes(['Monofásico', 'Bifásico', 'Trifásico']),
  },
  {
    chave: 'modalidade' as const,
    rotulo: 'Modalidade tarifária',
    opcoes: opcoes(distintos(linhas.value.map((l) => l.extra?.modalidade))),
  },
])
const filtrosAtivos = computed(() =>
  GRUPOS.value
    .filter((g) => filtros.value[g.chave])
    .map((g) => ({
      chave: g.chave,
      rotulo: `${g.rotulo}: ${g.opcoes.find((o) => o.valor === filtros.value[g.chave])?.rotulo ?? filtros.value[g.chave]}`,
    })),
)
function abrirFiltros() {
  rascunho.value = { ...filtros.value }
}
function aplicarFiltros() {
  filtros.value = { ...rascunho.value }
}
function limparFiltros() {
  filtros.value = {
    situacao: '',
    tipo: '',
    geradora: '',
    concessionaria: '',
    conexao: '',
    modalidade: '',
  }
  rascunho.value = { ...filtros.value }
}
function removerFiltro(chave: string) {
  filtros.value = { ...filtros.value, [chave as ChaveFiltro]: '' }
}

// Exportar UCs (924:72957) e "Exportação pronta" (930:73013).
const exportarAberta = ref(false)
const escopo = ref('todas')
const escopos = computed(() => [
  {
    valor: 'todas',
    titulo: 'Todas as Unidades Consumidoras',
    descricao: `${linhas.value.length} ${linhas.value.length === 1 ? 'UC' : 'UCs'}`,
  },
  {
    valor: 'atuais',
    titulo: 'Resultados da busca e dos filtros atuais',
    descricao: `${filtradas.value.length} ${filtradas.value.length === 1 ? 'UC encontrada' : 'UCs encontradas'} — inclui todas as páginas, não apenas a exibida`,
    desabilitado: !buscaAplicada.value && !filtrosAtivos.value.length,
  },
])
function prontaMensagem(formato: 'csv' | 'xlsx') {
  const registros = escopo.value === 'todas' ? linhas.value.length : filtradas.value.length
  const nome = normalizar(props.associado.nome)
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
  const hoje = new Date().toLocaleDateString('pt-BR').replace(/\//g, '-')
  return `Arquivo “ucs-${nome}-${hoje}.${formato}” gerado com ${registros} registros. Download demonstrativo — nenhum arquivo real é baixado no protótipo.`
}

function abrir(uc: UnidadeConsumidora) {
  if (!podeEditar.value) return
  void router.push({ name: 'uc-editar', params: { id: props.associado.id, ucId: uc.id } })
}

// "Mais colunas → arraste a tabela": arrastar com o mouse rola a tabela na horizontal.
const rolagem = ref<HTMLElement | null>(null)
let arraste: { x: number; inicio: number } | null = null
function comecarArraste(evento: PointerEvent) {
  if (evento.pointerType !== 'mouse') return
  arraste = { x: evento.clientX, inicio: rolagem.value?.scrollLeft ?? 0 }
}
function arrastar(evento: PointerEvent) {
  if (arraste && rolagem.value)
    rolagem.value.scrollLeft = arraste.inicio - (evento.clientX - arraste.x)
}
const soltar = () => (arraste = null)

const CABECALHOS: [string, number][] = [
  ['Status', 160],
  ['Geradora', 130],
  ['Concessionária', 130],
  ['Nº UC', 110],
  ['Novo nº UC', 110],
  ['Endereço completo', 330],
  ['Tipo', 120],
  ['Modalidade tarifária', 170],
  ['Tipo de conexão', 130],
  ['Média de consumo', 140],
  ['Desconto', 100],
  ['Início do contrato', 130],
  ['Economia total', 130],
  ['Economia do último mês', 170],
  ['Vencimento da fatura', 160],
  ['Saldo', 120],
]
const traco = (valor: string | undefined) => valor || '—'
</script>

<template>
  <section class="cartao-aba" aria-labelledby="titulo-ucs">
    <div class="titulo">
      <h2 id="titulo-ucs">Unidades consumidoras</h2>
      <span class="complemento">
        {{ linhas.length }} {{ linhas.length === 1 ? 'UC' : 'UCs' }}
      </span>
      <span class="espaco" />
      <BotaoAcao :icone="baixar19" :desabilitado="!linhas.length" @click="exportarAberta = true">
        Exportar
      </BotaoAcao>
      <BotaoAcao variante="primario" :icone="mais19" @click="emit('vincular')"
        >Vincular UC</BotaoAcao
      >
    </div>

    <div class="barra">
      <CampoBuscaTabela
        v-model="busca"
        rotulo="Buscar UCs do associado"
        placeholder="Buscar por nº da UC, novo nº, endereço ou geradora…"
        :largura="560"
        @buscar="buscaAplicada = $event"
      />
      <span class="espaco" />
      <PopoverFiltros
        v-model:aberto="filtrosAbertos"
        rotulo="Filtros de UCs"
        titulo="Filtros de UCs"
        :largura="360"
        :contagem="filtrosAtivos.length"
        @abrir="abrirFiltros"
        @aplicar="aplicarFiltros"
        @limpar="limparFiltros"
      >
        <ChipsFiltro
          v-for="g in GRUPOS"
          :key="g.chave"
          v-model="rascunho[g.chave]"
          :rotulo="g.rotulo"
          :opcoes="g.opcoes"
        />
      </PopoverFiltros>
      <span class="dica-rolagem">Mais colunas → arraste a tabela ou use Shift + rolagem</span>
    </div>

    <FiltrosAplicados
      v-if="filtrosAtivos.length"
      :filtros="filtrosAtivos"
      @remover="removerFiltro"
      @limpar="limparFiltros"
    />

    <div v-if="ucs.isError.value" class="erro">
      <AlertaMensagem tipo="erro">{{ describeApiError(ucs.error.value) }}</AlertaMensagem>
      <BotaoAcao @click="ucs.refetch()">Tentar novamente</BotaoAcao>
    </div>
    <p v-else-if="ucs.isPending.value" class="carregando" role="status">
      Carregando unidades consumidoras…
    </p>
    <template v-else>
      <div
        ref="rolagem"
        class="rolagem"
        @pointerdown="comecarArraste"
        @pointermove="arrastar"
        @pointerup="soltar"
        @pointerleave="soltar"
      >
        <table class="tabela-ucs">
          <colgroup>
            <col
              v-for="[rotulo, largura] in CABECALHOS"
              :key="rotulo"
              :style="{ width: `${largura}px` }"
            />
          </colgroup>
          <thead>
            <tr>
              <th v-for="[rotulo] in CABECALHOS" :key="rotulo" scope="col">{{ rotulo }}</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="{ uc, extra, geradora } in filtradas"
              :key="uc.id"
              :tabindex="podeEditar ? 0 : undefined"
              :class="{ clicavel: podeEditar }"
              :aria-label="`UC ${uc.numero}`"
              @click="abrir(uc)"
              @keydown.enter="abrir(uc)"
            >
              <td>
                <SeloContorno
                  v-if="extra"
                  :rotulo="SELO_SITUACAO_UC[extra.situacao].rotulo"
                  :tom="SELO_SITUACAO_UC[extra.situacao].tom"
                />
                <span v-else class="sem-dado">—</span>
              </td>
              <td>{{ traco(geradora) }}</td>
              <td>{{ uc.concessionariaNome }}</td>
              <td class="forte">{{ uc.numero }}</td>
              <td :class="{ 'sem-dado': !extra?.novoNumero }">{{ traco(extra?.novoNumero) }}</td>
              <td class="endereco">{{ traco(uc.endereco) }}</td>
              <td>
                <span v-if="extra" class="tipo" :class="{ geradora: extra.tipo === 'Geradora' }">
                  {{ extra.tipo }}
                </span>
                <span v-else class="sem-dado">—</span>
              </td>
              <td>{{ traco(extra?.modalidade) }}</td>
              <td>{{ traco(extra?.conexao) }}</td>
              <td>{{ traco(extra?.consumo) }}</td>
              <td>{{ traco(extra?.desconto) }}</td>
              <td>{{ traco(extra?.inicio) }}</td>
              <td>{{ traco(extra?.economiaTotal) }}</td>
              <td>{{ traco(extra?.economiaMes) }}</td>
              <td>{{ traco(extra?.vencimento) }}</td>
              <td>{{ traco(extra?.saldo) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="!linhas.length" class="vazio">
        Nenhuma unidade consumidora cadastrada para este associado.
      </p>
      <div class="rodape">
        <span>
          Mostrando {{ filtradas.length }} de {{ linhas.length }} UCs ·
          {{ CABECALHOS.length }} colunas
        </span>
        <span class="espaco" />
        <span>Economia e saldo conforme faturas processadas · saldo de créditos em kWh</span>
      </div>
    </template>

    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar UCs"
      :escopos="escopos"
      :largura="520"
      :espaco="14"
      rotulo-escopo="Registros"
      :pronta="prontaMensagem"
    />
  </section>
</template>

<style scoped>
/* Card — Unidades consumidoras (AD-02): 18 / 20 / 16 px de respiro e 12 px entre os blocos. */
.cartao-aba {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.titulo,
.barra {
  display: flex;
  gap: 10px;
  align-items: center;
  line-height: normal;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 17px;
  font-weight: 600;
  line-height: normal;
}

.complemento {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.espaco {
  flex: 1 0 0;
}

.dica-rolagem {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-style: italic;
  white-space: nowrap;
}

.rolagem {
  overflow-x: auto;
  cursor: grab;
}

@supports not selector(::-webkit-scrollbar) {
  .rolagem {
    scrollbar-color: #c9cfca var(--cor-superficie-2);
  }
}

.rolagem::-webkit-scrollbar {
  height: 8px;
}

.rolagem::-webkit-scrollbar-track {
  border-radius: 4px;
  background: var(--cor-superficie-2);
}

.rolagem::-webkit-scrollbar-thumb {
  border-radius: 4px;
  background: #c9cfca;
}

.tabela-ucs {
  width: 2364px;
  margin-bottom: 12px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

th {
  padding: 10px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child,
td:first-child {
  padding-left: 12px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

td {
  height: 33px;
  padding: 10px 12px 10px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  text-overflow: ellipsis;
  white-space: nowrap;
}

td.endereco {
  white-space: normal;
}

.clicavel {
  cursor: pointer;
}

.clicavel:hover td {
  background: var(--cor-fundo);
}

.forte {
  font-weight: 600;
}

.sem-dado {
  color: var(--cor-texto-3);
}

.tipo {
  display: inline-flex;
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font-size: 12px;
  font-weight: 500;
}

.tipo.geradora {
  background: var(--cor-info-fundo);
  color: var(--cor-info);
}

.rodape {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.vazio,
.carregando {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.erro {
  display: flex;
  flex-direction: column;
  gap: 12px;
  align-items: flex-start;
}
</style>
