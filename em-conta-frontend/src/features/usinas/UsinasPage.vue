<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'
import busca31 from '@/shared/assets/figma/busca-31-destaque.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import solar18 from '@/shared/assets/figma/solar-18-destaque-forte.svg'

import JanelaNovaUsina from './JanelaNovaUsina.vue'
import MenuUsina from './MenuUsina.vue'
import {
  chavesUsinas,
  listarEquipe,
  listarInstituicoes,
  listarLocalidades,
  listarUsinas,
  localizacao,
  nomeInstituicao,
  potenciaFormatada,
  UFS,
  type FiltroUsinas,
  type OrdenacaoUsinas,
  type UcsVinculadasFiltro,
} from './usinas-api'

const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const { data: sessao } = useSessao()

const TAMANHOS = [10, 20, 50] as const
const TAMANHO_PADRAO = 10

/**
 * Listagem (prancha "⚡ Usinas — Listagem", UL-01 a UL-05, com os overlays OV-U01, OV-U02, OV-U04
 * a OV-U08 e OV-U14, lidos pelo MCP figma). A tabela rola na horizontal dentro do cartão
 * (arrastando ou com Shift + rolagem). Filtro na URL: ao abrir uma usina e voltar, a lista reaparece
 * igual. A API filtra por busca, UF, cidade, responsável, instituição (a efetiva: da fazenda ou da
 * própria usina) e UCs vinculadas. `?nova=1` (ou /usinas/nova) abre a janela "Nova usina".
 */
function filtroDaUrl(query: LocationQuery): FiltroUsinas {
  const texto = (valor: unknown) => (typeof valor === 'string' ? valor : '')
  const inteiro = (valor: unknown, padrao: number) => {
    const n = Number(texto(valor))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const id = (valor: unknown) => {
    const n = inteiro(valor, 0)
    return n > 0 ? n : null
  }
  const ordenacao = texto(query.ordenacao)
  const tamanho = inteiro(query.tamanho, TAMANHO_PADRAO)
  const uf = texto(query.uf)
  const ucs = texto(query.ucs)
  return {
    busca: texto(query.busca).slice(0, 100),
    uf: (UFS as readonly string[]).includes(uf) ? uf : '',
    cidade: texto(query.cidade).slice(0, 100),
    responsavelId: id(query.responsavel),
    instituicaoId: id(query.instituicao),
    ucsVinculadas: ucs === 'COM' || ucs === 'SEM' ? ucs : '',
    ordenacao: (['NOME', 'CADASTRO_RECENTE', 'UCS_VINCULADAS'] as const).includes(
      ordenacao as OrdenacaoUsinas,
    )
      ? (ordenacao as OrdenacaoUsinas)
      : 'NOME',
    pagina: inteiro(query.pagina, 0),
    tamanho: (TAMANHOS as readonly number[]).includes(tamanho) ? tamanho : TAMANHO_PADRAO,
  }
}

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (valor) => (busca.value = valor),
)

function aplicar(mudancas: Partial<FiltroUsinas>) {
  const novo = { ...filtro.value, pagina: 0, ...mudancas }
  void router.push({
    query: {
      ...(novo.busca ? { busca: novo.busca } : {}),
      ...(novo.uf ? { uf: novo.uf } : {}),
      ...(novo.cidade ? { cidade: novo.cidade } : {}),
      ...(novo.responsavelId ? { responsavel: String(novo.responsavelId) } : {}),
      ...(novo.instituicaoId ? { instituicao: String(novo.instituicaoId) } : {}),
      ...(novo.ucsVinculadas ? { ucs: novo.ucsVinculadas } : {}),
      ...(novo.ordenacao !== 'NOME' ? { ordenacao: novo.ordenacao } : {}),
      ...(novo.pagina ? { pagina: String(novo.pagina) } : {}),
      ...(novo.tamanho !== TAMANHO_PADRAO ? { tamanho: String(novo.tamanho) } : {}),
    },
  })
}

const lista = useQuery({
  queryKey: computed(() => chavesUsinas.lista(filtro.value)),
  queryFn: () => listarUsinas(http, filtro.value),
  placeholderData: keepPreviousData,
})

const podeCadastrar = computed(() => temPermissao(sessao.value, 'usinas:cadastrar'))
const podeEditar = computed(() => temPermissao(sessao.value, 'usinas:editar'))
const podeVincular = computed(() => temPermissao(sessao.value, 'vinculos-usina:criar'))
const podeVerEquipe = computed(() => temPermissao(sessao.value, 'equipe:consultar'))
const podeVerInstituicoes = computed(() => temPermissao(sessao.value, 'instituicoes:consultar'))
const temFiltro = computed(() => {
  const f = filtro.value
  return !!(f.busca || f.uf || f.cidade || f.responsavelId || f.instituicaoId || f.ucsVinculadas)
})

// Popover de filtros (OV-U01). UFs e cidades vêm das usinas cadastradas; responsáveis, da equipe;
// instituições, do cadastro (inclusive inativas, que podem ainda ter usinas).
const filtrosAbertos = ref(false)
const rascunho = ref({ uf: '', cidade: '', responsavel: '', instituicao: '', ucs: '' })
const localidades = useQuery({
  queryKey: chavesUsinas.localidades,
  queryFn: () => listarLocalidades(http),
  enabled: filtrosAbertos,
})
const equipe = useQuery({
  queryKey: ['equipe'],
  queryFn: () => listarEquipe(http),
  enabled: computed(
    () => podeVerEquipe.value && (filtrosAbertos.value || !!filtro.value.responsavelId),
  ),
})
const instituicoes = useQuery({
  queryKey: [...chavesUsinas.instituicoes, 'todas'],
  queryFn: () => listarInstituicoes(http, { situacao: 'TODAS', tamanho: 100 }),
  enabled: computed(
    () => podeVerInstituicoes.value && (filtrosAbertos.value || !!filtro.value.instituicaoId),
  ),
})
const distintos = (valores: (string | null | undefined)[]) =>
  [...new Set(valores.filter((v): v is string => !!v))]
    .sort((a, b) => a.localeCompare(b, 'pt-BR'))
    .map((v) => ({ valor: v, rotulo: v }))
const ufsCadastradas = computed(() => {
  const ufs = distintos((localidades.data.value ?? []).map((l) => l.uf))
  return filtro.value.uf && !ufs.some((u) => u.valor === filtro.value.uf)
    ? [{ valor: filtro.value.uf, rotulo: filtro.value.uf }, ...ufs]
    : ufs
})
/** Cidades da UF escolhida no rascunho (todas, sem UF). */
const cidadesCadastradas = computed(() =>
  distintos(
    (localidades.data.value ?? [])
      .filter((l) => !rascunho.value.uf || l.uf === rascunho.value.uf)
      .map((l) => l.cidade),
  ),
)
const RESPONSAVEIS = computed(() =>
  (equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome })),
)
const INSTITUICOES = computed(() =>
  (instituicoes.data.value?.itens ?? []).map((i) => ({
    valor: String(i.id),
    rotulo: i.ativa ? i.nome : `${i.nome} (inativa)`,
  })),
)
const VINCULOS = [
  { valor: 'COM', rotulo: 'Com UCs vinculadas' },
  { valor: 'SEM', rotulo: 'Sem UCs vinculadas' },
]
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    uf: f.uf,
    cidade: f.cidade ?? '',
    responsavel: f.responsavelId ? String(f.responsavelId) : '',
    instituicao: f.instituicaoId ? String(f.instituicaoId) : '',
    ucs: f.ucsVinculadas ?? '',
  }
}
function aplicarFiltros() {
  const r = rascunho.value
  aplicar({
    uf: r.uf,
    cidade: r.cidade,
    responsavelId: r.responsavel ? Number(r.responsavel) : null,
    instituicaoId: r.instituicao ? Number(r.instituicao) : null,
    ucsVinculadas: r.ucs as UcsVinculadasFiltro,
  })
}
const SEM_FILTROS: Partial<FiltroUsinas> = {
  uf: '',
  cidade: '',
  responsavelId: null,
  instituicaoId: null,
  ucsVinculadas: '',
}
const limparFiltros = () => aplicar({ busca: '', ...SEM_FILTROS })
const filtrosAtivos = computed(() => {
  const f = filtro.value
  const nomeDe = (opcoes: { valor: string; rotulo: string }[], id: number) =>
    opcoes.find((o) => o.valor === String(id))?.rotulo ?? `#${id}`
  return [
    ...(f.uf ? [{ chave: 'uf', rotulo: `UF: ${f.uf}` }] : []),
    ...(f.cidade ? [{ chave: 'cidade', rotulo: `Cidade: ${f.cidade}` }] : []),
    ...(f.responsavelId
      ? [
          {
            chave: 'responsavel',
            rotulo: `Responsável: ${nomeDe(RESPONSAVEIS.value, f.responsavelId)}`,
          },
        ]
      : []),
    ...(f.instituicaoId
      ? [
          {
            chave: 'instituicao',
            rotulo: `Instituição: ${nomeDe(INSTITUICOES.value, f.instituicaoId)}`,
          },
        ]
      : []),
    ...(f.ucsVinculadas
      ? [
          {
            chave: 'ucs',
            rotulo: f.ucsVinculadas === 'COM' ? 'Com UCs vinculadas' : 'Sem UCs vinculadas',
          },
        ]
      : []),
  ]
})
function removerFiltro(chave: string) {
  const mudanca: Record<string, Partial<FiltroUsinas>> = {
    uf: { uf: '' },
    cidade: { cidade: '' },
    responsavel: { responsavelId: null },
    instituicao: { instituicaoId: null },
    ucs: { ucsVinculadas: '' },
  }
  aplicar(mudanca[chave] ?? {})
}

// Menu da linha (OV-U05), exportação (OV-U04, OV-U14) e "Nova usina" (OV-U06 a OV-U08).
const menuAberto = ref<number | null>(null)
const exportarAberta = ref(false)
const escopo = ref('atuais')
const ESCOPOS = [
  { valor: 'atuais', titulo: 'Resultados atuais', descricao: 'Respeita busca e filtros aplicados' },
  { valor: 'todos', titulo: 'Todos os registros autorizados', descricao: 'Sem filtros' },
]
function abrirExportacao() {
  escopo.value = 'atuais'
  exportarAberta.value = true
}
function exportado() {
  avisar('Exportação gerada', 'Arquivo demonstrativo — nenhum arquivo real é gerado no protótipo.')
}

const novaAberta = computed({
  get: () => route.query.nova === '1' && podeCadastrar.value,
  set: (valor: boolean) => {
    const resto = { ...route.query }
    delete resto.nova
    void router.replace({ query: valor ? { ...resto, nova: '1' } : resto })
  },
})

// "Mais colunas → arraste a tabela": arrastar com o mouse rola a tabela na horizontal.
const rolagem = ref<HTMLElement | null>(null)
let arraste: { x: number; inicio: number } | null = null
function comecarArraste(evento: PointerEvent) {
  if (evento.pointerType !== 'mouse' || (evento.target as HTMLElement).closest('a, button')) return
  arraste = { x: evento.clientX, inicio: rolagem.value?.scrollLeft ?? 0 }
}
function arrastar(evento: PointerEvent) {
  if (arraste && rolagem.value)
    rolagem.value.scrollLeft = arraste.inicio - (evento.clientX - arraste.x)
}
const soltar = () => (arraste = null)
</script>

<template>
  <main class="pagina-conteudo pagina-usinas">
    <CabecalhoPagina
      variante="modulo"
      titulo="Usinas"
      subtitulo="Cadastro e consulta das usinas e de seus vínculos cadastrais com unidades consumidoras."
    >
      <template #acoes>
        <BotaoAcao v-if="podeVerInstituicoes" :para="{ name: 'instituicoes' }">
          Instituições
        </BotaoAcao>
        <BotaoAcao :para="{ name: 'fazendas' }">Fazendas</BotaoAcao>
        <BotaoAcao
          v-if="podeCadastrar"
          variante="primario"
          :icone="mais19"
          @click="novaAberta = true"
        >
          Nova usina
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <section class="cartao-lista" aria-labelledby="titulo-usinas">
      <h2 id="titulo-usinas" class="visualmente-oculto">Usinas cadastradas</h2>
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar usinas"
          placeholder="Buscar por nome ou identificador…"
          :largura="480"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <span class="dica-rolagem">Mais colunas → arraste a tabela ou use Shift + rolagem</span>
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de usinas"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por localização, responsável e vínculos"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro v-model="rascunho.uf" rotulo="UF" :opcoes="ufsCadastradas" />
          <ChipsFiltro v-model="rascunho.cidade" rotulo="Cidade" :opcoes="cidadesCadastradas" />
          <ChipsFiltro
            v-if="podeVerEquipe"
            v-model="rascunho.responsavel"
            rotulo="Responsável"
            :opcoes="RESPONSAVEIS"
          />
          <ChipsFiltro
            v-if="podeVerInstituicoes"
            v-model="rascunho.instituicao"
            rotulo="Instituição"
            :opcoes="INSTITUICOES"
          />
          <ChipsFiltro v-model="rascunho.ucs" rotulo="Unidades consumidoras" :opcoes="VINCULOS" />
        </PopoverFiltros>
        <BotaoAcao :icone="planilha19" @click="abrirExportacao">Exportar</BotaoAcao>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div v-if="lista.isError.value" class="erro-lista">
        <AlertaMensagem tipo="erro">{{ describeApiError(lista.error.value) }}</AlertaMensagem>
        <BotaoAcao @click="lista.refetch()">Tentar novamente</BotaoAcao>
      </div>
      <template v-else>
        <div
          ref="rolagem"
          class="rolagem"
          @pointerdown="comecarArraste"
          @pointermove="arrastar"
          @pointerup="soltar"
          @pointerleave="soltar"
        >
          <table class="tabela-usinas">
            <colgroup>
              <col style="width: 300px" />
              <col style="width: 120px" />
              <col style="width: 210px" />
              <col style="width: 200px" />
              <col style="width: 190px" />
              <col style="width: 140px" />
              <col style="width: 170px" />
              <col style="width: 130px" />
              <col style="width: 190px" />
              <col style="width: 150px" />
              <col />
            </colgroup>
            <thead>
              <tr>
                <th scope="col">Usina</th>
                <th scope="col">Identificador</th>
                <th scope="col">Localização</th>
                <th scope="col">Instituição</th>
                <th scope="col">Responsável</th>
                <th scope="col">UCs vinculadas</th>
                <th scope="col">Associados distintos</th>
                <th scope="col">Potência</th>
                <th scope="col">Marca dos inversores</th>
                <th scope="col">Qtd. de inversores</th>
                <th scope="col" class="col-acoes">Ações</th>
              </tr>
            </thead>
            <tbody v-if="lista.isPending.value" aria-hidden="true">
              <tr v-for="n in 7" :key="n" class="esqueleto-linha">
                <td colspan="11">
                  <span
                    v-for="(largura, i) in [180, 40, 130, 60, 110, 150, 120, 110]"
                    :key="i"
                    :style="{ width: `${largura}px` }"
                  />
                </td>
              </tr>
            </tbody>
            <tbody v-else-if="lista.data.value?.totalItens" :aria-busy="lista.isFetching.value">
              <tr v-for="usina in lista.data.value.itens" :key="usina.id">
                <td>
                  <span class="nome">
                    <span class="icone"><img :src="solar18" alt="" /></span>
                    <RouterLink :to="{ name: 'usina', params: { id: usina.id } }">
                      {{ usina.nome }}
                    </RouterLink>
                  </span>
                </td>
                <td class="secundario">{{ usina.codigo }}</td>
                <td>{{ localizacao(usina.cidade, usina.uf) }}</td>
                <td :class="{ secundario: !usina.instituicao }">
                  {{ nomeInstituicao(usina.instituicao) }}
                </td>
                <td>{{ usina.responsavel?.nome ?? '—' }}</td>
                <td class="forte">{{ usina.ucsVinculadas }}</td>
                <td>{{ usina.associadosDistintos }}</td>
                <td>{{ potenciaFormatada(usina.potenciaKwp) }}</td>
                <td>{{ usina.marcaInversores || '—' }}</td>
                <td>{{ usina.quantidadeInversores ?? '—' }}</td>
                <td class="col-acoes">
                  <span class="acoes">
                    <RouterLink
                      class="ver"
                      :to="{ name: 'usina', params: { id: usina.id } }"
                      :aria-label="`Ver ${usina.nome}`"
                    >
                      Ver
                    </RouterLink>
                    <MenuUsina
                      :usina
                      :pode-editar="podeEditar"
                      :pode-vincular="podeVincular"
                      :aberto="menuAberto === usina.id"
                      @update:aberto="menuAberto = $event ? usina.id : null"
                    />
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <span class="visualmente-oculto" role="status">
          {{ lista.isPending.value ? 'Carregando usinas…' : '' }}
        </span>

        <div v-if="lista.data.value && !lista.data.value.totalItens" class="vazio">
          <EstadoSemResultados
            v-if="temFiltro"
            titulo="Nenhuma usina encontrada"
            :texto="
              filtro.busca
                ? `Não há usinas com “${filtro.busca}” no nome ou identificador.`
                : 'Nenhuma usina corresponde aos filtros aplicados.'
            "
            :icone="busca31"
            :escala="0.8"
            :acao="filtro.busca ? 'Limpar busca' : 'Limpar filtros'"
            @acao="filtro.busca ? aplicar({ busca: '' }) : limparFiltros()"
          />
          <EstadoSemResultados
            v-else
            titulo="Nenhuma usina cadastrada ainda"
            texto="As usinas aparecem aqui assim que forem cadastradas."
            :icone="busca31"
            :escala="0.8"
          />
        </div>
        <PaginacaoTabela
          v-else-if="lista.data.value"
          :pagina="filtro.pagina"
          :total-paginas="lista.data.value.totalPaginas"
          :total-itens="lista.data.value.totalItens"
          :itens-na-pagina="lista.data.value.itens.length"
          :tamanho="filtro.tamanho"
          :tamanhos="TAMANHOS"
          rotulo="usinas"
          @ir="aplicar({ pagina: $event })"
          @tamanho="aplicar({ tamanho: $event })"
        />
      </template>
    </section>

    <p class="nota-vinculos">
      <img :src="informacao14" alt="" />
      Vínculos cadastrais (RN-CLI-05/06): não comprovam rateio efetivado, disponibilidade de energia
      ou ativação. Uma pessoa pode ter várias UCs.
    </p>

    <JanelaNovaUsina v-model:aberta="novaAberta" />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar"
      :escopos="ESCOPOS"
      rotulo-escopo="Registros"
      :largura="500"
      :espaco-formato="14"
      :topo="110"
      @exportar="exportado"
    />
  </main>
</template>

<style scoped>
/* Cabeçalho, cartão e nota ficam a 16 px um do outro (UL-01). */
.pagina-usinas {
  gap: 16px;
}

.cartao-lista {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.barra {
  display: flex;
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.dica-rolagem {
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
  white-space: nowrap;
}

/* Barra de rolagem do protótipo: trilho de 8 px em superfície-2 e indicador #c9cfca. */
.rolagem {
  overflow-x: auto;
  cursor: grab;
}

/* No Chrome, scrollbar-color desligaria o estilo abaixo; fica só para os outros navegadores. */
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

.tabela-usinas {
  width: 1940px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

th {
  padding: 11px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child {
  padding-left: 14px;
  border-radius: 6px 0 0 6px;
}

th:last-child {
  padding-right: 14px;
  border-radius: 0 6px 6px 0;
}

td {
  padding: 12px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  text-overflow: ellipsis;
  white-space: nowrap;
}

td:first-child {
  padding-left: 14px;
}

td:last-child {
  padding-right: 14px;
}

.col-acoes {
  text-align: right;
}

.nome {
  display: flex;
  align-items: center;
  gap: 10px;
}

.icone {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--cor-destaque-suave);
}

.icone img {
  display: block;
}

.nome a {
  overflow: hidden;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  text-overflow: ellipsis;
}

.nome a:hover {
  text-decoration: underline;
}

.secundario {
  color: var(--cor-texto-2);
}

.forte {
  font-weight: 600;
}

.acoes {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.ver {
  color: var(--cor-destaque);
  font-weight: 600;
  text-decoration: none;
}

.esqueleto-linha td {
  padding: 19px 8px;
}

.esqueleto-linha td span {
  display: inline-block;
  height: 10px;
  margin-right: 24px;
  border-radius: 5px;
  background: var(--cor-fundo);
}

.erro-lista {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.nota-vinculos {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.nota-vinculos img {
  display: block;
  flex-shrink: 0;
}
</style>
