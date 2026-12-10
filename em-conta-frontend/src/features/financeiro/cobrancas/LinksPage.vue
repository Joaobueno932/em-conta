<script setup lang="ts">
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQuery } from 'vue-router'

import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-destaque.svg'
import copiar19Apagado from '@/shared/assets/figma/copiar-19-destaque-apagado.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import link16 from '@/shared/assets/figma/link-16-texto2.svg'
import link19 from '@/shared/assets/figma/link-19-texto.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import pix16 from '@/shared/assets/figma/pix-16-texto.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import renegociar16 from '@/shared/assets/figma/renegociar-16-texto.svg'
import renegociar19 from '@/shared/assets/figma/renegociar-19-branco.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import JanelaExportacao from '@/shared/components/JanelaExportacao.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { avisar } from '@/shared/components/use-avisos'
import { useHttpClient } from '@/app/injection'

import JanelaCriarLink from './JanelaCriarLink.vue'
import {
  chavesLinks,
  listarLinks,
  type Finalidade,
  type FiltroLinks,
  type Link,
  type SituacaoLink,
} from './links-api'
import SeloLink from './SeloLink.vue'

/**
 * Links de renegociação (LK-01 lido pelo MCP figma; LK-02 e LK-03 pelo PDF), com o popover de
 * filtros (OV-F08), a exportação (OV-F09), "Criar link" (OV-F13) e o aviso de link copiado (OV-F15).
 * A situação do link não indica pagamento; os links não somam aos indicadores de Cobranças. Dados da API
 * (/links, M12); só Pix (cartão fora do escopo atual). Busca, filtros e página vivem na URL; `destaque` fixa no topo o link
 * recém-criado (LK-03).
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()
const TAMANHOS = [10, 20, 50] as const

const FINALIDADES: { valor: Finalidade; rotulo: string }[] = [
  { valor: 'RENEGOCIACAO', rotulo: 'Renegociação' },
  { valor: 'AVULSA', rotulo: 'Cobrança avulsa' },
]
const SITUACOES: { valor: SituacaoLink; rotulo: string }[] = [
  { valor: 'ATIVO', rotulo: 'Ativo' },
  { valor: 'EXPIRADO', rotulo: 'Expirado' },
  { valor: 'FALHA', rotulo: 'Falha na criação' },
]
const PAGAMENTOS: { valor: 'NAO_CONFIRMADO' | 'PAGO'; rotulo: string }[] = [
  { valor: 'NAO_CONFIRMADO', rotulo: 'Não confirmado' },
  { valor: 'PAGO', rotulo: 'Pago' },
]
/** Meses de criação: o atual e os 5 anteriores (aaaa-mm). */
const PERIODOS_CRIACAO = [
  { valor: '', rotulo: 'Todos os períodos' },
  ...Array.from({ length: 6 }, (_, i) => {
    const d = new Date(new Date().getFullYear(), new Date().getMonth() - i, 1)
    const mm = String(d.getMonth() + 1).padStart(2, '0')
    return { valor: `${d.getFullYear()}-${mm}`, rotulo: `${mm}/${d.getFullYear()}` }
  }),
]

function filtroDaUrl(q: LocationQuery): FiltroLinks & { criado: string } {
  const texto = (v: unknown) => (typeof v === 'string' ? v : '')
  const lista = <T extends string>(v: unknown, validos: readonly { valor: T }[]) =>
    texto(v)
      .split(',')
      .filter((x): x is T => validos.some((o) => o.valor === x))
  const inteiro = (v: unknown, padrao: number) => {
    const n = Number(texto(v))
    return Number.isInteger(n) && n >= 0 ? n : padrao
  }
  const tamanho = inteiro(q.tamanho, TAMANHOS[0])
  return {
    busca: texto(q.busca).slice(0, 100),
    finalidade: lista(q.finalidade, FINALIDADES),
    situacao: lista(q.situacao, SITUACOES),
    pagamento: lista(q.pagamento, PAGAMENTOS),
    criado: PERIODOS_CRIACAO.some((p) => p.valor === texto(q.criado)) ? texto(q.criado) : '',
    pagina: inteiro(q.pagina, 0),
    tamanho: (TAMANHOS as readonly number[]).includes(tamanho) ? tamanho : TAMANHOS[0],
  }
}
type Filtro = ReturnType<typeof filtroDaUrl>

const filtro = computed(() => filtroDaUrl(route.query))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)
function consulta(f: Filtro) {
  const juntar = (v: string[]) => (v.length ? v.join(',') : undefined)
  const q: Record<string, string | undefined> = {
    busca: f.busca || undefined,
    finalidade: juntar(f.finalidade),
    situacao: juntar(f.situacao),
    pagamento: juntar(f.pagamento),
    criado: f.criado || undefined,
    pagina: f.pagina ? String(f.pagina) : undefined,
    tamanho: f.tamanho !== TAMANHOS[0] ? String(f.tamanho) : undefined,
  }
  return Object.fromEntries(Object.entries(q).filter(([, v]) => v !== undefined)) as Record<
    string,
    string
  >
}
function aplicar(mudancas: Partial<Filtro>) {
  void router.push({ query: consulta({ ...filtro.value, pagina: 0, ...mudancas }) })
}

const destaque = computed(() => Number(route.query.destaque) || null)
const lista = useQuery({
  queryKey: computed(() => chavesLinks.lista(filtro.value)),
  queryFn: () => listarLinks(http, filtro.value),
  placeholderData: keepPreviousData,
})
const carregando = computed(
  () => !lista.isError.value && (lista.isPending.value || lista.isPlaceholderData.value),
)
// A data de criação filtra aqui (a API filtra busca e finalidade).
const itens = computed(() =>
  (lista.data.value?.itens ?? []).filter(
    (l) =>
      !filtro.value.criado ||
      l.criado.split('/').reverse().join('-').startsWith(filtro.value.criado),
  ),
)
const resumo = computed(() => lista.data.value?.resumo)

const filtrosAbertos = ref(false)
const rascunho = ref({
  finalidade: [] as Finalidade[],
  situacao: [] as SituacaoLink[],
  pagamento: [] as ('PAGO' | 'NAO_CONFIRMADO')[],
  criado: '',
})
function abrirFiltros() {
  const f = filtro.value
  rascunho.value = {
    finalidade: [...f.finalidade],
    situacao: [...f.situacao],
    pagamento: [...f.pagamento],
    criado: f.criado,
  }
}
const aplicarFiltros = () => aplicar({ ...rascunho.value })
const limparFiltros = () =>
  aplicar({ busca: '', finalidade: [], situacao: [], pagamento: [], criado: '' })

const rotulosDe = <T extends string>(v: T[], opcoes: { valor: T; rotulo: string }[]) =>
  v.map((x) => opcoes.find((o) => o.valor === x)?.rotulo ?? x).join(', ')
const filtrosAtivos = computed(() => {
  const f = filtro.value
  const ativos: { chave: string; rotulo: string }[] = []
  if (f.finalidade.length)
    ativos.push({
      chave: 'finalidade',
      rotulo: `Finalidade: ${rotulosDe(f.finalidade, FINALIDADES)}`,
    })
  if (f.situacao.length)
    ativos.push({ chave: 'situacao', rotulo: `Situação: ${rotulosDe(f.situacao, SITUACOES)}` })
  if (f.pagamento.length)
    ativos.push({ chave: 'pagamento', rotulo: `Pagamento: ${rotulosDe(f.pagamento, PAGAMENTOS)}` })
  if (f.criado)
    ativos.push({
      chave: 'criado',
      rotulo: `Criado em: ${PERIODOS_CRIACAO.find((p) => p.valor === f.criado)?.rotulo}`,
    })
  return ativos
})
function removerFiltro(chave: string) {
  aplicar({ [chave]: chave === 'criado' ? '' : [] } as Partial<Filtro>)
}
const temFiltro = computed(() => !!(filtro.value.busca || filtrosAtivos.value.length))

const copiavel = (l: Link) => l.situacao === 'ATIVO' && !!l.pixCopiaCola && !l.pago
async function copiar(l: Link) {
  if (!copiavel(l)) return
  await navigator.clipboard?.writeText(l.pixCopiaCola!).catch(() => undefined)
  avisar('Pix copiado', 'Cole o código no canal combinado com o associado.', undefined, 'info')
}

const criarAberta = ref(false)
async function aposCriar(l: Link) {
  await queryClient.invalidateQueries({ queryKey: chavesLinks.todas })
  void router.push({ query: { destaque: String(l.id) } })
  avisar(
    l.finalidade === 'RENEGOCIACAO' ? 'Link de renegociação criado' : 'Link de cobrança criado',
    `${l.codigo} · ${l.associado}. Compartilhe quando quiser.`,
  )
}

const exportarAberta = ref(false)
const escopo = ref('atuais')
const escoposExportacao = computed(() => [
  {
    valor: 'atuais',
    titulo: 'Resultados atuais',
    descricao: `${lista.data.value?.totalItens ?? 0} links — todas as páginas`,
  },
  { valor: 'todos', titulo: 'Todos os links autorizados', descricao: 'Sem filtros' },
])
/** CSV montado aqui com os links lidos da API (sem o código Pix). */
async function exportado() {
  const f =
    escopo.value === 'todos'
      ? {
          ...filtro.value,
          busca: '',
          finalidade: [],
          situacao: [],
          pagamento: [],
          pagina: 0,
          tamanho: 500,
        }
      : { ...filtro.value, pagina: 0, tamanho: 500 }
  const linhas = (await listarLinks(http, f)).itens
  const celula = (t: string) => `"${(/^[=+\-@]/.test(t) ? `'${t}` : t).replace(/"/g, '""')}"`
  const csv = [
    'codigo;associado;finalidade;valor;criado;vencimento;situacao;pago',
    ...linhas.map((l) =>
      [
        l.codigo,
        celula(l.associado),
        l.finalidade,
        String(l.valor).replace('.', ','),
        l.criado,
        l.vencimento,
        l.situacao,
        l.pago ? 'sim' : 'não',
      ].join(';'),
    ),
  ].join('\n')
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = 'links.csv'
  a.click()
  URL.revokeObjectURL(url)
  avisar('Exportação gerada', `${linhas.length} links no arquivo.`, undefined, 'info')
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const LARGURAS_ESQUELETO = [180, 140, 100, 80, 90, 70, 70, 110, 110]
</script>

<template>
  <main class="pagina-links">
    <CabecalhoPagina
      titulo="Links de renegociação"
      subtitulo="Renegociação de débitos e cobranças avulsas por link, processadas pela Solução 360."
    >
      <template #acoes>
        <BotaoAcao :icone="link19" @click="criarAberta = true">Criar link</BotaoAcao>
        <BotaoAcao variante="primario" :icone="renegociar19" :para="{ name: 'renegociacao' }">
          Renegociar débitos
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Financeiro"
      :abas="[
        {
          rotulo: 'Faturas',
          para: { name: 'faturas' },
          ativa: false,
        },
        {
          rotulo: 'Cobranças',
          para: { name: 'cobrancas' },
          ativa: false,
        },
        {
          rotulo: 'Links de renegociação',
          contagem: lista.data.value?.total,
          para: { name: 'links' },
          ativa: true,
        },
        {
          rotulo: 'Histórico do GDASH',
          para: { name: 'cobrancas-gdash' },
          ativa: false,
        },
      ]"
    />

    <section class="indicadores" aria-label="Resumo dos links">
      <CartaoValor
        rotulo="Links ativos"
        :valor="resumo ? resumo.ativos : '—'"
        legenda="Situação do link — não indica pagamento"
        definicao="Links com situação ativa na Solução 360, pagos ou não."
      />
      <CartaoValor
        rotulo="Renegociações aguardando pagamento"
        :valor="resumo ? moeda(resumo.aguardando) : '—'"
        legenda="Já contido no saldo em aberto das cobranças de origem — não somar"
        definicao="Soma dos links de renegociação ativos sem pagamento confirmado."
      />
      <CartaoValor
        rotulo="Pagamentos confirmados em links"
        :valor="resumo ? moeda(resumo.pagos) : '—'"
        legenda="Confirmados pela integração"
        definicao="Pagamentos de links confirmados pela integração."
      />
    </section>

    <section class="cartao-links" aria-label="Links">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar links"
          placeholder="Buscar por nome, identificador ou associado…"
          :largura="520"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de links"
          :largura="360"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por finalidade, situação, pagamento e data"
          @abrir="abrirFiltros"
          @aplicar="aplicarFiltros"
          @limpar="limparFiltros"
        >
          <ChipsFiltro v-model="rascunho.finalidade" rotulo="Finalidade" :opcoes="FINALIDADES" />
          <ChipsFiltro v-model="rascunho.situacao" rotulo="Situação do link" :opcoes="SITUACOES" />
          <ChipsFiltro v-model="rascunho.pagamento" rotulo="Pagamento" :opcoes="PAGAMENTOS" />
          <CampoEscolhaFiltro
            v-model="rascunho.criado"
            rotulo="Criado em"
            :icone="calendario19"
            :opcoes="PERIODOS_CRIACAO"
          />
        </PopoverFiltros>
        <BotaoAcao :icone="planilha19" @click="exportarAberta = true">Exportar</BotaoAcao>
      </div>

      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="removerFiltro"
        @limpar="limparFiltros"
      />

      <div class="tabela-rolavel">
        <table class="tabela-links">
          <colgroup>
            <col style="width: 242px" />
            <col style="width: 190px" />
            <col style="width: 140px" />
            <col style="width: 120px" />
            <col style="width: 140px" />
            <col style="width: 110px" />
            <col style="width: 110px" />
            <col style="width: 150px" />
            <col style="width: 160px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">Nome / identificador</th>
              <th scope="col">Associado</th>
              <th scope="col">Finalidade</th>
              <th scope="col">Valor total</th>
              <th scope="col">Meio de pagamento</th>
              <th scope="col">Criado em</th>
              <th scope="col">Vencimento</th>
              <th scope="col">Situação do link</th>
              <th scope="col">Pagamento</th>
              <th scope="col" class="col-acoes">Ações</th>
            </tr>
          </thead>
          <tbody v-if="carregando" aria-hidden="true">
            <tr v-for="n in 6" :key="n" class="esqueleto-linha">
              <td colspan="10">
                <span
                  v-for="(largura, i) in LARGURAS_ESQUELETO"
                  :key="i"
                  :style="{ width: `${largura}px` }"
                />
              </td>
            </tr>
          </tbody>
          <tbody v-else-if="!lista.isError.value && itens.length">
            <tr
              v-for="l in itens"
              :key="l.id"
              :class="{ marcada: destaque === l.id }"
              @click="router.push({ name: 'link', params: { id: l.id } })"
            >
              <td>
                <span class="nome">
                  <strong>{{ l.nome }}</strong>
                  <span>{{ l.codigo }}</span>
                </span>
              </td>
              <td>{{ l.associado }}</td>
              <td>
                <span class="com-icone">
                  <img
                    :src="l.finalidade === 'RENEGOCIACAO' ? renegociar16 : link16"
                    alt=""
                    width="15.6"
                    height="15.6"
                  />
                  {{ l.finalidade === 'RENEGOCIACAO' ? 'Renegociação' : 'Cobrança avulsa' }}
                </span>
              </td>
              <td class="forte">{{ moeda(l.valor) }}</td>
              <td>
                <span class="com-icone">
                  <img :src="pix16" alt="" width="15.6" height="15.6" />
                  Pix
                </span>
              </td>
              <td>{{ l.criado }}</td>
              <td>{{ l.vencimento ?? '—' }}</td>
              <td><SeloLink :situacao="l.situacao" /></td>
              <td><SeloLink :pago="l.pago" /></td>
              <td class="col-acoes" @click.stop>
                <button
                  type="button"
                  class="copiar"
                  :aria-label="`Copiar link ${l.codigo}`"
                  :aria-disabled="!copiavel(l)"
                  @click="copiar(l)"
                >
                  <img
                    :src="copiavel(l) ? copiar19 : copiar19Apagado"
                    alt=""
                    width="19.2"
                    height="19.2"
                  />
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <span class="visualmente-oculto" role="status">{{
        carregando ? 'Carregando links…' : ''
      }}</span>

      <div v-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar os links"
          texto="Houve uma falha na comunicação com o servidor. Seus dados não foram alterados."
          :icone="alerta33"
          tom="erro"
          acao="Tentar novamente"
          @acao="lista.refetch()"
        />
      </div>
      <div v-else-if="lista.data.value && !itens.length && !carregando" class="estado">
        <EstadoSemResultados
          titulo="Nenhum link encontrado"
          :texto="
            filtro.busca
              ? `Não há links para “${filtro.busca}”.`
              : 'Nenhum link corresponde aos filtros aplicados.'
          "
          :icone="mensagem33"
          :acao="filtro.busca ? 'Limpar busca' : temFiltro ? 'Limpar filtros' : undefined"
          @acao="filtro.busca ? aplicar({ busca: '' }) : limparFiltros()"
        />
      </div>
      <PaginacaoTabela
        v-else-if="lista.data.value && !carregando"
        :pagina="filtro.pagina"
        :total-paginas="lista.data.value.totalPaginas"
        :total-itens="lista.data.value.totalItens"
        :itens-na-pagina="itens.length"
        :tamanho="filtro.tamanho"
        :tamanhos="TAMANHOS"
        rotulo="links"
        @ir="router.push({ query: consulta({ ...filtro, pagina: $event }) })"
        @tamanho="aplicar({ tamanho: $event })"
      />
    </section>

    <footer class="rodape">
      <img :src="informacao14" alt="" width="14.4" height="14.4" />
      <p>
        Situação do link (ativo, expirado, falha) é diferente do pagamento, consultado na Solução
        360 ao abrir o link. Cartão de crédito: fora do escopo atual.
      </p>
    </footer>

    <JanelaCriarLink v-model:aberta="criarAberta" @criado="aposCriar" />
    <JanelaExportacao
      v-model:aberta="exportarAberta"
      v-model:escopo="escopo"
      titulo="Exportar links de renegociação"
      :escopos="escoposExportacao"
      rotulo-escopo="Registros"
      aviso="Os arquivos não incluem tokens, credenciais nem o endereço completo dos links."
      @exportar="exportado"
    />
  </main>
</template>

<style scoped>
.pagina-links {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.pagina-links > :deep(.cabecalho-pagina) {
  margin: 0;
}

.indicadores,
.barra {
  display: flex;
  gap: 12px;
}

.barra {
  align-items: center;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}

.cartao-links {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.tabela-rolavel {
  overflow-x: auto;
}

.tabela-links {
  width: 100%;
  min-width: 1420px;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  line-height: normal;
}

th {
  padding: 11px 0;
  border-bottom: 10px solid transparent;
  background: var(--cor-superficie-2);
  background-clip: padding-box;
  color: var(--cor-texto-2);
  font-size: 12px;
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

.col-acoes {
  text-align: right;
}

td {
  padding: 10px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

td:first-child {
  padding-left: 12px;
}

td:last-child {
  padding-right: 12px;
}

tbody tr:last-child td {
  border-bottom: none;
}

tbody tr:not(.esqueleto-linha) {
  cursor: pointer;
}

tbody tr:not(.esqueleto-linha):hover td {
  background: var(--cor-fundo);
}

tr.marcada td,
tr.marcada:hover td {
  background: var(--cor-destaque-suave);
}

.nome {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.nome strong {
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  text-overflow: ellipsis;
}

.nome span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.com-icone {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.com-icone img,
.copiar img {
  display: block;
}

.forte {
  font-weight: 600;
}

.copiar {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.copiar[aria-disabled='true'] {
  cursor: default;
}

.esqueleto-linha td {
  padding: 22px 8px;
  line-height: 0;
}

.esqueleto-linha span {
  display: inline-block;
  height: 10px;
  margin-right: 24px;
  border-radius: 5px;
  background: var(--cor-fundo);
}

.estado {
  display: flex;
  justify-content: center;
  padding: 36px 0 44px;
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
