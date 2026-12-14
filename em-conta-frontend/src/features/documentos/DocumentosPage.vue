<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import alerta33 from '@/shared/assets/figma/alerta-33-erro.svg'
import check12 from '@/shared/assets/figma/check-circulo-12-destaque-forte.svg'
import check12Alerta from '@/shared/assets/figma/check-circulo-12-alerta.svg'
import docs18 from '@/shared/assets/figma/docs-18-info.svg'
import editar18 from '@/shared/assets/figma/editar-19-texto.svg'
import historico18 from '@/shared/assets/figma/historico-19-texto.svg'
import informacao14 from '@/shared/assets/figma/informacao-14-texto2.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import mensagem33 from '@/shared/assets/figma/mensagem-33-destaque.svg'
import olho18 from '@/shared/assets/figma/olho-18-texto.svg'
import reticencias19 from '@/shared/assets/figma/reticencias-19-texto2.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoBuscaTabela from '@/shared/components/CampoBuscaTabela.vue'
import ChipsFiltro from '@/shared/components/ChipsFiltro.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PaginacaoTabela from '@/shared/components/PaginacaoTabela.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import PopoverFiltros from '@/shared/components/PopoverFiltros.vue'
import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import { avisar } from '@/shared/components/use-avisos'

import {
  chavesDocumentos,
  criarModelo,
  disponivel,
  listarModelos,
  obterModelo,
  rascunho,
  renomearModelo,
  type Modelo,
  type TipoAviso,
  type TipoContrato,
} from './documentos-api'
import JanelasModelo, { type JanelaModelo } from './JanelasModelo.vue'

/**
 * Documentos — Listagem de modelos (DC-01 lido pelo MCP figma; DC-02 a DC-07 pelo PDF), com o
 * popover de filtros (OD-10), o menu do modelo (OD-12), novo modelo, renomear e o histórico de
 * versões (OD-01 a OD-04). Os modelos vêm da API (documentos-api.ts); quem não tem
 * `documentos:editar` vê a lista só para consulta (DC-06). Nenhum texto oficial vem pronto: a Em
 * Conta cadastra os modelos.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()
const { data: sessao } = useSessao()

const TIPOS: { valor: TipoContrato; rotulo: string }[] = [
  { valor: 'Adesão', rotulo: 'Adesão' },
  { valor: 'Aditivo', rotulo: 'Aditivo' },
  { valor: 'Cancelamento', rotulo: 'Cancelamento' },
  { valor: 'Aviso de inadimplência', rotulo: 'Aviso de inadimplência' },
]
const SITUACOES = [
  { valor: 'DISPONIVEL', rotulo: 'Com versão disponível' },
  { valor: 'RASCUNHO', rotulo: 'Com rascunho em edição' },
  { valor: 'SEM_DISPONIVEL', rotulo: 'Sem versão disponível' },
]
const texto = (v: unknown) => (typeof v === 'string' ? v : '')
const filtro = computed(() => ({
  busca: texto(route.query.busca),
  tipos: texto(route.query.tipos)
    .split(',')
    .filter((t): t is TipoContrato => TIPOS.some((x) => x.valor === t)),
  situacao: SITUACOES.some((s) => s.valor === texto(route.query.situacao))
    ? texto(route.query.situacao)
    : '',
}))
const busca = ref(filtro.value.busca)
watch(
  () => filtro.value.busca,
  (v) => (busca.value = v),
)
function aplicar(m: Partial<typeof filtro.value>) {
  const f = { ...filtro.value, ...m }
  void router.push({
    query: Object.fromEntries(
      Object.entries({ busca: f.busca, tipos: f.tipos.join(','), situacao: f.situacao }).filter(
        ([, v]) => v,
      ),
    ),
  })
}
const somenteLeitura = computed(() => !temPermissao(sessao.value, 'documentos:editar'))

const lista = useQuery({
  queryKey: computed(() => chavesDocumentos.lista(filtro.value)),
  queryFn: () => listarModelos(http, filtro.value),
})
const itens = computed(() => lista.data.value ?? [])
const destaque = computed(() => Number(route.query.destaque) || null)

const filtrosAbertos = ref(false)
const rascunhoFiltro = ref({ tipos: [] as TipoContrato[], situacao: '' })
const filtrosAtivos = computed(() => {
  const a: { chave: string; rotulo: string }[] = []
  if (filtro.value.tipos.length)
    a.push({ chave: 'tipos', rotulo: `Tipo: ${filtro.value.tipos.join(', ')}` })
  if (filtro.value.situacao)
    a.push({
      chave: 'situacao',
      rotulo: SITUACOES.find((s) => s.valor === filtro.value.situacao)!.rotulo,
    })
  return a
})
const limpar = () => aplicar({ busca: '', tipos: [], situacao: '' })

const menuAberto = ref<number | null>(null)
const janela = ref<JanelaModelo | null>(null)
const alvo = ref<Modelo | null>(null)
async function abrirJanela(j: JanelaModelo, m: Modelo | null) {
  menuAberto.value = null
  criar.reset()
  renomear.reset()
  // O histórico precisa de todas as versões; a lista só traz os números.
  alvo.value = m && j === 'historico' ? await obterModelo(http, m.id) : m
  janela.value = j
}
const criar = useMutation({
  mutationFn: (dados: { nome: string; tipo: TipoContrato; tipoAviso?: TipoAviso }) =>
    criarModelo(http, dados.nome, dados.tipo, dados.tipoAviso),
  onSuccess: async (m) => {
    janela.value = null
    await queryClient.invalidateQueries({ queryKey: chavesDocumentos.todas })
    void router.push({ name: 'editor-modelo', params: { id: m.id } })
  },
})
const renomear = useMutation({
  mutationFn: (dados: { nome: string; tipoAviso?: TipoAviso }) =>
    renomearModelo(http, alvo.value!.id, alvo.value!.versao, dados.nome, dados.tipoAviso),
  onSuccess: async (m) => {
    janela.value = null
    await queryClient.invalidateQueries({ queryKey: chavesDocumentos.todas })
    avisar('Modelo renomeado', m.nome)
  },
})
const erroJanela = computed(() => {
  const erro = criar.error.value ?? renomear.error.value
  if (!erro) return ''
  return codigoDoErro(erro) === 'MODELO_JA_CADASTRADO'
    ? 'Já existe um modelo com esse nome.'
    : describeApiError(erro)
})
const aoCriar = (nome: string, tipo: TipoContrato, tipoAviso?: TipoAviso) =>
  criar.mutate({ nome, tipo, tipoAviso })
const aoRenomear = (nome: string, tipoAviso?: TipoAviso) => renomear.mutate({ nome, tipoAviso })
function abrirVersao(numero: number) {
  if (!alvo.value) return
  janela.value = null
  void router.push({
    name: 'editor-modelo',
    params: { id: alvo.value.id },
    query: { versao: String(numero) },
  })
}
function abrir(m: Modelo) {
  void router.push({ name: 'editor-modelo', params: { id: m.id } })
}
</script>

<template>
  <main class="pagina-documentos">
    <CabecalhoPagina titulo="Documentos" subtitulo="Crie e gerencie modelos de contratos.">
      <template v-if="!somenteLeitura" #acoes>
        <BotaoAcao variante="primario" :icone="mais19" @click="abrirJanela('novo', null)"
          >Novo modelo</BotaoAcao
        >
      </template>
    </CabecalhoPagina>

    <AvisoCaixa v-if="somenteLeitura" tom="info" compacto>
      Seu perfil pode consultar e visualizar os modelos, mas não criar nem editar.
    </AvisoCaixa>

    <section class="cartao" aria-label="Modelos">
      <div class="barra">
        <CampoBuscaTabela
          v-model="busca"
          rotulo="Buscar modelos"
          placeholder="Buscar modelo por nome…"
          :largura="480"
          @buscar="aplicar({ busca: $event })"
        />
        <span class="espaco" />
        <PopoverFiltros
          v-model:aberto="filtrosAbertos"
          rotulo="Filtros de modelos"
          :largura="340"
          :contagem="filtrosAtivos.length"
          dica="Filtrar por tipo de contrato e versão"
          @abrir="rascunhoFiltro = { tipos: [...filtro.tipos], situacao: filtro.situacao }"
          @aplicar="aplicar(rascunhoFiltro)"
          @limpar="limpar"
        >
          <ChipsFiltro v-model="rascunhoFiltro.tipos" rotulo="Tipo de contrato" :opcoes="TIPOS" />
          <ChipsFiltro v-model="rascunhoFiltro.situacao" rotulo="Versão" :opcoes="SITUACOES" />
        </PopoverFiltros>
      </div>
      <FiltrosAplicados
        v-if="filtrosAtivos.length"
        :filtros="filtrosAtivos"
        @remover="aplicar({ [$event]: $event === 'tipos' ? [] : '' })"
        @limpar="limpar"
      />

      <table class="tabela">
        <colgroup>
          <col style="width: 344px" />
          <col style="width: 170px" />
          <col style="width: 180px" />
          <col style="width: 170px" />
          <col style="width: 170px" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col">Modelo</th>
            <th scope="col">Tipo de contrato</th>
            <th scope="col">Versão disponível</th>
            <th scope="col">Última atualização</th>
            <th scope="col">Atualizado por</th>
            <th scope="col" class="col-acoes">Ações</th>
          </tr>
        </thead>
        <tbody v-if="lista.isPending.value" aria-hidden="true">
          <tr v-for="n in 5" :key="n" class="esqueleto">
            <td colspan="6"><span /></td>
          </tr>
        </tbody>
        <tbody v-else>
          <tr
            v-for="m in itens"
            :key="m.id"
            :class="{ marcada: destaque === m.id }"
            @click="abrir(m)"
          >
            <td>
              <span class="nome">
                <span class="icone"><img :src="docs18" alt="" width="18" height="18" /></span>
                <span>
                  <strong>{{ m.nome }}</strong>
                  <small
                    >Docs{{
                      rascunho(m) ? ` · rascunho v${rascunho(m)!.numero} em edição` : ''
                    }}</small
                  >
                </span>
              </span>
            </td>
            <td>{{ m.tipo }}</td>
            <td>
              <span v-if="disponivel(m)" class="versao">
                <img :src="check12" alt="" width="12" height="12" />
                v{{ disponivel(m)!.numero }} disponível
              </span>
              <span v-else class="versao versao--sem">
                <img :src="check12Alerta" alt="" width="12" height="12" />
                Sem versão disponível
              </span>
            </td>
            <td>{{ m.atualizado }}</td>
            <td>{{ m.autor }}</td>
            <td class="col-acoes" @click.stop>
              <span class="acoes">
                <button type="button" class="abrir" @click="abrir(m)">Abrir</button>
                <PainelFlutuante
                  :aberto="menuAberto === m.id"
                  :rotulo="`Ações do modelo ${m.nome}`"
                  tipo="menu"
                  :largura="240"
                  :espaco="0"
                  fixo
                  @update:aberto="menuAberto = $event ? m.id : null"
                >
                  <template #gatilho>
                    <button
                      type="button"
                      class="menu"
                      aria-haspopup="menu"
                      :aria-label="`Ações do modelo ${m.nome}`"
                      @click.stop="menuAberto = menuAberto === m.id ? null : m.id"
                    >
                      <img :src="reticencias19" alt="" width="19.2" height="19.2" />
                    </button>
                  </template>
                  <ItemMenu :icone="editar18" @click="abrir(m)">{{
                    somenteLeitura ? 'Abrir' : 'Editar'
                  }}</ItemMenu>
                  <ItemMenu :icone="olho18" :para="{ name: 'previa-modelo', params: { id: m.id } }">
                    Visualizar prévia
                  </ItemMenu>
                  <ItemMenu
                    v-if="!somenteLeitura"
                    :icone="editar18"
                    @click="abrirJanela('renomear', m)"
                  >
                    Renomear
                  </ItemMenu>
                  <ItemMenu :icone="historico18" @click="abrirJanela('historico', m)"
                    >Histórico de versões</ItemMenu
                  >
                </PainelFlutuante>
              </span>
            </td>
          </tr>
        </tbody>
      </table>

      <div v-if="lista.isError.value" class="estado">
        <EstadoSemResultados
          titulo="Não foi possível carregar os modelos"
          texto="Houve uma falha na comunicação com o servidor."
          :icone="alerta33"
          tom="erro"
          acao="Tentar novamente"
          @acao="lista.refetch()"
        />
      </div>
      <div v-else-if="!lista.isPending.value && !itens.length" class="estado">
        <EstadoSemResultados
          v-if="filtro.busca || filtrosAtivos.length"
          titulo="Nenhum modelo encontrado"
          :texto="
            filtro.busca
              ? `Não há modelos para “${filtro.busca}”.`
              : 'Nenhum modelo corresponde aos filtros.'
          "
          :icone="mensagem33"
          :acao="filtro.busca ? 'Limpar busca' : 'Limpar filtros'"
          @acao="limpar"
        />
        <EstadoSemResultados
          v-else
          titulo="Nenhum modelo criado"
          texto="Os textos oficiais são cadastrados pela Em Conta. Crie o primeiro modelo para usar em Contratos e no Funil."
          :icone="mensagem33"
          :acao="somenteLeitura ? undefined : 'Novo modelo'"
          @acao="abrirJanela('novo', null)"
        />
      </div>
      <PaginacaoTabela
        v-else-if="!lista.isPending.value"
        :pagina="0"
        :total-paginas="1"
        :total-itens="itens.length"
        :itens-na-pagina="itens.length"
        :tamanho="10"
        :tamanhos="[10]"
        rotulo="modelos"
      />
    </section>

    <footer class="rodape">
      <img :src="informacao14" alt="" width="14.4" height="14.4" />
      <p>
        Os modelos são reutilizáveis. Contratos de pessoas específicas e assinaturas são gerados em
        Contratos e Oportunidades, com a versão disponível do modelo.
      </p>
    </footer>

    <AvisoCaixa v-if="erroJanela && janela" tom="erro" compacto>{{ erroJanela }}</AvisoCaixa>
    <JanelasModelo
      :janela="janela"
      :modelo="alvo"
      @fechar="janela = null"
      @criar="aoCriar"
      @renomear="aoRenomear"
      @abrir-versao="abrirVersao"
    />
  </main>
</template>

<style scoped>
.pagina-documentos {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.pagina-documentos > :deep(.cabecalho-pagina) {
  margin: 0;
}

.cartao {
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

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
}

th {
  padding: 11px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

th:first-child,
td:first-child {
  padding-left: 14px;
}

th:last-child,
td:last-child {
  padding-right: 14px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

.col-acoes {
  text-align: right;
}

td {
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

tbody tr:not(.esqueleto) {
  cursor: pointer;
}

tbody tr:not(.esqueleto):hover td {
  background: var(--cor-fundo);
}

tr.marcada td {
  background: var(--cor-destaque-suave);
}

.nome {
  display: flex;
  align-items: center;
  gap: 10px;
}

.nome > span:last-child {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.nome strong {
  font-size: 14px;
  font-weight: 600;
}

.nome small {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.icone {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--cor-info-suave);
}

img {
  display: block;
}

.versao {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 9px 3px 8px;
  border-radius: 10px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.versao--sem {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.acoes {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.abrir,
.menu {
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.abrir {
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
}

.esqueleto td {
  padding: 24px 14px;
}

.esqueleto span {
  display: block;
  width: 60%;
  height: 10px;
  border-radius: 5px;
  background: var(--cor-fundo);
}

.estado {
  display: flex;
  justify-content: center;
  padding: 36px 0 44px;
}

.mostrando {
  margin: 0;
  padding-top: 14px;
  color: var(--cor-texto-2);
  font-size: 13px;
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

.nota-dados {
  color: var(--cor-texto-3);
  font-size: 11px;
}
</style>
