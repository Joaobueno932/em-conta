<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import alerta18 from '@/shared/assets/figma/alerta-18-erro-aviso.svg'
import busca19 from '@/shared/assets/figma/busca-19-texto2.svg'
import checkCirculo19 from '@/shared/assets/figma/check-circulo-19-branco.svg'
import circulo13 from '@/shared/assets/figma/circulo-13-alerta.svg'
import docs19 from '@/shared/assets/figma/docs-19-info.svg'
import editar14 from '@/shared/assets/figma/editar-14-texto2.svg'
import centro from '@/shared/assets/figma/ed-centro-18-texto.svg'
import desfazer from '@/shared/assets/figma/ed-desfazer-18-texto.svg'
import direita from '@/shared/assets/figma/ed-direita-18-texto.svg'
import esquerda from '@/shared/assets/figma/ed-esquerda-18-texto.svg'
import italico from '@/shared/assets/figma/ed-italico-18-texto.svg'
import justificar from '@/shared/assets/figma/ed-justificar-18-destaque-forte.svg'
import lista from '@/shared/assets/figma/ed-lista-18-texto.svg'
import listaNum from '@/shared/assets/figma/ed-listanum-18-texto.svg'
import negrito from '@/shared/assets/figma/ed-negrito-18-destaque-forte.svg'
import refazer from '@/shared/assets/figma/ed-refazer-18-texto.svg'
import sublinhado from '@/shared/assets/figma/ed-sublinhado-18-texto.svg'
import historico19 from '@/shared/assets/figma/historico-19-texto.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-texto.svg'
import olho19 from '@/shared/assets/figma/olho-19-texto.svg'
import salvar19 from '@/shared/assets/figma/salvar-19-texto.svg'
import setaAbaixo14 from '@/shared/assets/figma/seta-abaixo-14-texto2.svg'
import setaEsquerda24 from '@/shared/assets/figma/seta-esquerda-24-texto.svg'
import variavel17 from '@/shared/assets/figma/variavel-17-branco.svg'
import { useHttpClient } from '@/app/injection'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import { ApiError } from '@/shared/api/http-client'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaDescarte from '@/shared/components/JanelaDescarte.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { useAlteracoesPendentes } from '@/shared/components/use-alteracoes-pendentes'
import { avisar } from '@/shared/components/use-avisos'

import {
  abrirRascunho,
  CAMPOS,
  camposNaoReconhecidos,
  carregarCampos,
  chavesDocumentos,
  disponibilizar,
  disponivel,
  obterModelo,
  rascunho,
  salvarRascunho,
  type Bloco,
} from './documentos-api'
import FolhaModelo from './FolhaModelo.vue'
import JanelasModelo from './JanelasModelo.vue'

/**
 * Documentos — Editor Docs (cabeçalho e barra de formatação de DE-02 lidos pelo MCP figma; DE-01 e
 * DE-03 a DE-08 pelo PDF), em tela cheia: a folha do modelo, a barra de formatação, o painel "Campos
 * dinâmicos" e as janelas de editar a versão disponível (OD-05), disponibilizar (OD-06/OD-07),
 * substituir campo não reconhecido (OD-08) e alterações não salvas (OD-09). Só o rascunho é
 * editável; a versão disponível e as anteriores abrem em leitura (DE-08). Modelo, versões e o
 * catálogo de campos vêm da API (documentos-api.ts).
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()

const id = computed(() => Number(route.params.id))
const versaoPedida = computed(() => Number(route.query.versao) || null)
const consulta = useQuery({
  queryKey: computed(() => chavesDocumentos.modelo(id.value)),
  queryFn: () => obterModelo(http, id.value),
})
const campos = useQuery({ queryKey: chavesDocumentos.campos, queryFn: () => carregarCampos(http) })
const catalogo = computed(() => campos.data.value ?? CAMPOS.value)
const modelo = computed(() => consulta.data.value)
const versao = computed(() => {
  const m = modelo.value
  if (!m) return undefined
  if (versaoPedida.value) return m.versoes.find((v) => v.numero === versaoPedida.value)
  return rascunho(m) ?? disponivel(m)
})
const editavel = computed(() => versao.value?.situacao === 'RASCUNHO')
const base = computed(() => (modelo.value ? disponivel(modelo.value) : undefined))

// A folha só é redesenhada em mudanças externas (campo inserido pelo painel, substituição); a
// digitação fica no DOM e chega por `alterar`, para o cursor não pular.
const folha = ref<InstanceType<typeof FolhaModelo> | null>(null)
const blocosFolha = ref<Bloco[]>([])
const editados = ref<Bloco[]>([])
const chaveFolha = ref(0)
watch(
  versao,
  (v) => {
    blocosFolha.value = (v?.blocos ?? []).map((b) => ({ ...b }))
    editados.value = blocosFolha.value
    chaveFolha.value++
  },
  { immediate: true },
)
const alterado = ref(false)
const salvoAs = ref<string | null>(null)
const falhou = ref(false)
function aoAlterar(b: Bloco[]) {
  editados.value = b
  alterado.value = true
  falhou.value = false
}
const naoReconhecidos = computed(() => camposNaoReconhecidos(editados.value))

const salvando = ref(false)
const erroSalvar = ref('')
async function salvar() {
  const m = modelo.value
  const r = m ? rascunho(m) : undefined
  if (!m || !r) return
  salvando.value = true
  try {
    const atualizado = await salvarRascunho(http, m.id, r.versao, editados.value)
    // Mantém a folha como está (o texto digitado já é o salvo): só a versão do registro muda.
    queryClient.setQueryData(chavesDocumentos.modelo(m.id), atualizado)
    salvoAs.value = new Date().toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
    alterado.value = false
    falhou.value = false
    erroSalvar.value = ''
    void queryClient.invalidateQueries({ queryKey: ['documentos', 'lista'] })
  } catch (erro) {
    falhou.value = true
    erroSalvar.value =
      codigoDoErro(erro) === 'CONFLITO_CONCORRENTE'
        ? 'O rascunho foi alterado por outra pessoa. Recarregue a página para ver a versão atual.'
        : describeApiError(erro)
  } finally {
    salvando.value = false
  }
}

// Painel de campos (DE-03).
const buscaCampo = ref('')
const grupos = computed(() => {
  const termo = buscaCampo.value.trim().toLowerCase()
  const lista = catalogo.value.filter((c) => !termo || c.rotulo.toLowerCase().includes(termo))
  return [...new Set(lista.map((c) => c.grupo))].map((g) => ({
    grupo: g,
    campos: lista.filter((c) => c.grupo === g),
  }))
})
function inserir(chave: string) {
  if (!editavel.value) return
  folha.value?.inserirCampo(chave)
  avisar('Campo inserido', catalogo.value.find((c) => c.chave === chave)?.rotulo, undefined, 'info')
}

// Janelas.
const janela = ref<'editar' | 'disponibilizar' | 'substituir' | 'ucs' | 'historico' | null>(null)
const campoErrado = ref('')
const substituto = ref('nome')
const nota = ref('')
const colunas = ref<string[]>([])
function aoNaoReconhecido(chave: string) {
  if (!editavel.value) return
  campoErrado.value = chave
  janela.value = 'substituir'
}
function substituir() {
  const de = `{{${campoErrado.value}}}`
  const novos = editados.value.map((b) =>
    b.tipo === 'ucs'
      ? { ...b, colunas: b.colunas.map((c) => (c === campoErrado.value ? substituto.value : c)) }
      : { ...b, texto: b.texto.split(de).join(`{{${substituto.value}}}`) },
  )
  blocosFolha.value = novos
  editados.value = novos
  chaveFolha.value++
  alterado.value = true
  janela.value = null
}
function abrirUcs() {
  const b = editados.value.find((x) => x.tipo === 'ucs')
  colunas.value = b && b.tipo === 'ucs' ? [...b.colunas] : []
  janela.value = 'ucs'
}
function aplicarUcs() {
  const novos = editados.value.map((b) =>
    b.tipo === 'ucs' ? { ...b, colunas: [...colunas.value] } : b,
  )
  blocosFolha.value = novos
  editados.value = novos
  chaveFolha.value++
  alterado.value = true
  janela.value = null
}
function alternarColuna(c: string) {
  colunas.value = colunas.value.includes(c)
    ? colunas.value.filter((x) => x !== c)
    : [...colunas.value, c]
}
async function criarRascunho() {
  if (!modelo.value) return
  const atualizado = await abrirRascunho(http, modelo.value.id)
  queryClient.setQueryData(chavesDocumentos.modelo(atualizado.id), atualizado)
  janela.value = null
  await router.replace({ query: {} })
}
const erroDisponibilizar = ref('')
async function confirmarDisponibilizar() {
  if (!modelo.value || !versao.value) return
  if (alterado.value) await salvar()
  if (falhou.value) return
  const m = modelo.value
  const r = rascunho(m)
  if (!r) return
  const numero = r.numero
  try {
    await disponibilizar(http, m.id, r.versao, nota.value.trim())
  } catch (erro) {
    const campos = erro instanceof ApiError ? erro.problem?.campos : undefined
    erroDisponibilizar.value =
      codigoDoErro(erro) === 'CAMPOS_NAO_RECONHECIDOS' && Array.isArray(campos)
        ? `Campos não reconhecidos: ${campos.map((c) => `{{${c}}}`).join(', ')}.`
        : describeApiError(erro)
    return
  }
  janela.value = null
  alterado.value = false
  await queryClient.invalidateQueries({ queryKey: chavesDocumentos.todas })
  await router.push({ name: 'documentos', query: { destaque: String(m.id) } })
  avisar(
    `Versão v${numero} disponibilizada`,
    'Novos contratos passam a usar esta versão. Contratos emitidos não mudam.',
  )
}

// OD-09: alterações não salvas ao sair.
const descarteAberto = ref(false)
let responder: ((ok: boolean) => void) | null = null
useAlteracoesPendentes(alterado, () => {
  descarteAberto.value = true
  return new Promise<boolean>((r) => (responder = r))
})
function responderDescarte(ok: boolean) {
  descarteAberto.value = false
  responder?.(ok)
  responder = null
}

/** `{{chave}}`, como o campo aparece no texto do modelo. */
const marcador = (chave: string) => `{{${chave}}}`
function abrirVersao(n: number) {
  janela.value = null
  void router.push({ query: { versao: String(n) } })
}
function formatar(comando: string) {
  if (!editavel.value) return
  document.execCommand?.(comando)
}
const BARRA = [
  { icone: desfazer, rotulo: 'Desfazer', comando: 'undo' },
  { icone: refazer, rotulo: 'Refazer', comando: 'redo' },
  null,
  { icone: negrito, rotulo: 'Negrito', comando: 'bold', ativo: true },
  { icone: italico, rotulo: 'Itálico', comando: 'italic' },
  { icone: sublinhado, rotulo: 'Sublinhado', comando: 'underline' },
  null,
  { icone: esquerda, rotulo: 'Alinhar à esquerda', comando: 'justifyLeft' },
  { icone: centro, rotulo: 'Centralizar', comando: 'justifyCenter' },
  { icone: direita, rotulo: 'Alinhar à direita', comando: 'justifyRight' },
  { icone: justificar, rotulo: 'Justificar', comando: 'justifyFull', ativo: true },
  null,
  { icone: lista, rotulo: 'Lista com marcadores', comando: 'insertUnorderedList' },
  { icone: listaNum, rotulo: 'Lista numerada', comando: 'insertOrderedList' },
]
</script>

<template>
  <p v-if="consulta.isPending.value" class="nao-encontrado" role="status">Carregando modelo…</p>
  <div v-else-if="!modelo || !versao" class="nao-encontrado">
    Modelo não encontrado.
    <RouterLink :to="{ name: 'documentos' }">Voltar para Documentos</RouterLink>
  </div>
  <div v-else class="editor">
    <header class="cabecalho">
      <RouterLink :to="{ name: 'documentos' }" class="voltar" aria-label="Voltar para Documentos">
        <img :src="setaEsquerda24" alt="" width="24" height="24" />
      </RouterLink>
      <span class="icone-doc"><img :src="docs19" alt="" width="19.2" height="19.2" /></span>
      <div class="identificacao">
        <h1>
          {{ modelo.nome }}
          <img :src="editar14" alt="" width="14.4" height="14.4" />
        </h1>
        <p>
          <span class="selo-versao" :class="`selo-versao--${versao.situacao}`">
            v{{ versao.numero }} ·
            {{
              { RASCUNHO: 'rascunho', DISPONIVEL: 'disponível', ANTERIOR: 'somente leitura' }[
                versao.situacao
              ]
            }}
          </span>
          {{ modelo.tipo
          }}{{ editavel && base ? ` · baseado na v${base.numero} (disponível)` : '' }}
        </p>
      </div>
      <span
        v-if="editavel"
        class="salvamento"
        :class="{ salvo: !alterado && salvoAs, erro: falhou }"
        role="status"
      >
        <img :src="falhou ? alerta18 : circulo13" alt="" width="13.2" height="13.2" />
        {{
          falhou
            ? 'Erro ao salvar'
            : alterado
              ? 'Alterações não salvas'
              : salvoAs
                ? `Rascunho salvo às ${salvoAs}`
                : 'Sem alterações'
        }}
      </span>
      <span class="espaco" />
      <BotaoAcao :icone="historico19" @click="janela = 'historico'">Histórico de versões</BotaoAcao>
      <template v-if="editavel">
        <BotaoAcao
          :icone="salvar19"
          :desabilitado="salvando || (!alterado && !falhou)"
          @click="salvar"
        >
          Salvar rascunho
        </BotaoAcao>
        <BotaoAcao :icone="olho19" :para="{ name: 'previa-modelo', params: { id: modelo.id } }"
          >Visualizar prévia</BotaoAcao
        >
        <BotaoAcao variante="primario" :icone="checkCirculo19" @click="janela = 'disponibilizar'">
          Disponibilizar versão
        </BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao :icone="olho19" :para="{ name: 'previa-modelo', params: { id: modelo.id } }"
          >Visualizar prévia</BotaoAcao
        >
        <BotaoAcao
          v-if="versao.situacao === 'DISPONIVEL'"
          variante="primario"
          @click="janela = 'editar'"
        >
          Editar versão disponível
        </BotaoAcao>
      </template>
    </header>

    <div class="corpo">
      <div class="area">
        <div class="barra" role="toolbar" aria-label="Formatação">
          <template v-for="(b, i) in BARRA" :key="i">
            <span v-if="!b" class="separador" />
            <button
              v-else
              type="button"
              class="ferramenta"
              :class="{ ativo: b.ativo }"
              :aria-label="b.rotulo"
              :disabled="!editavel"
              @mousedown.prevent
              @click="formatar(b.comando)"
            >
              <img :src="b.icone" alt="" width="18" height="18" />
            </button>
          </template>
          <span class="separador" />
          <span class="seletor"
            >Parágrafo <img :src="setaAbaixo14" alt="" width="14.4" height="14.4"
          /></span>
          <span class="seletor"
            >Times New Roman <img :src="setaAbaixo14" alt="" width="14.4" height="14.4"
          /></span>
          <span class="seletor seletor--curto"
            >12 <img :src="setaAbaixo14" alt="" width="14.4" height="14.4"
          /></span>
          <span class="espaco" />
          <button
            type="button"
            class="inserir"
            :disabled="!editavel"
            @mousedown.prevent
            @click="inserir(catalogo[0]?.chave ?? 'nome')"
          >
            <img :src="variavel17" alt="" width="16.8" height="16.8" />
            Inserir campo
          </button>
        </div>
        <AvisoCaixa v-if="falhou" tom="erro" compacto acao="Tentar novamente" @acao="salvar">
          Não foi possível salvar o rascunho. Suas alterações continuam nesta tela.
          {{ erroSalvar }}
        </AvisoCaixa>
        <AvisoCaixa v-else-if="naoReconhecidos.length && editavel" tom="alerta" compacto>
          {{
            naoReconhecidos.length === 1
              ? 'Há 1 campo não reconhecido'
              : `Há ${naoReconhecidos.length} campos não reconhecidos`
          }}
          no modelo. Clique no campo destacado para substituí-lo antes de disponibilizar.
        </AvisoCaixa>
        <p v-else class="aviso-editor">
          <img :src="informacao17" alt="" width="16.8" height="16.8" />
          <template v-if="editavel && base">
            Você está editando a v{{ versao.numero }} (rascunho). A v{{ base.numero }} continua
            disponível e contratos emitidos com ela não são alterados.
          </template>
          <template v-else-if="editavel"
            >Rascunho em edição. Disponibilize a versão para usá-la em contratos.</template
          >
          <template v-else>
            Versão v{{ versao.numero }} em leitura. Para alterar, edite a versão disponível — um
            novo rascunho é criado.
          </template>
        </p>
        <div class="papel">
          <FolhaModelo
            ref="folha"
            :key="chaveFolha"
            :titulo="modelo.nome"
            :blocos="blocosFolha"
            :modo="editavel ? 'editar' : 'leitura'"
            @alterar="aoAlterar"
            @nao-reconhecido="aoNaoReconhecido"
            @configurar-ucs="editavel && abrirUcs()"
          />
        </div>
      </div>

      <aside class="campos" aria-labelledby="titulo-campos">
        <h2 id="titulo-campos">Campos dinâmicos</h2>
        <label class="busca">
          <img :src="busca19" alt="" width="19.2" height="19.2" />
          <input
            v-model="buscaCampo"
            type="search"
            placeholder="Buscar campo…"
            aria-label="Buscar campo"
          />
        </label>
        <p class="dica">Clique para inserir na posição do cursor.</p>
        <section v-for="g in grupos" :key="g.grupo">
          <h3>{{ g.grupo.toUpperCase() }}</h3>
          <button
            v-for="c in g.campos"
            :key="c.chave"
            type="button"
            class="item-campo"
            :disabled="!editavel"
            @mousedown.prevent
            @click="inserir(c.chave)"
          >
            <span>
              <strong>{{ c.rotulo }}</strong>
              <small>{{ c.origem }}</small>
            </span>
            <img :src="mais19" alt="" width="19.2" height="19.2" />
          </button>
        </section>
      </aside>
    </div>

    <!-- OD-05 -->
    <JanelaFigma
      :aberta="janela === 'editar'"
      titulo="Editar versão disponível"
      :largura="480"
      :espaco="12"
      @fechar="janela = null"
    >
      <p class="texto">
        Será criado o rascunho v{{ Math.max(...modelo.versoes.map((v) => v.numero)) + 1 }} a partir
        da v{{ base?.numero }}. A v{{ base?.numero }} continua disponível até você disponibilizar a
        nova versão.
      </p>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="janela = null">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" @click="criarRascunho">Criar rascunho</BotaoAcao>
      </template>
    </JanelaFigma>

    <!-- OD-06 e OD-07 -->
    <JanelaFigma
      :aberta="janela === 'disponibilizar'"
      :titulo="
        naoReconhecidos.length
          ? 'Não é possível disponibilizar'
          : `Disponibilizar a v${versao.numero}?`
      "
      :largura="520"
      :espaco="12"
      @fechar="janela = null"
    >
      <template v-if="naoReconhecidos.length">
        <AvisoCaixa tom="erro" compacto>
          O modelo tem campos não reconhecidos:
          {{ naoReconhecidos.map(marcador).join(', ') }}. Substitua-os antes de disponibilizar.
        </AvisoCaixa>
      </template>
      <template v-else>
        <AvisoCaixa v-if="erroDisponibilizar" tom="erro" compacto>
          {{ erroDisponibilizar }}
        </AvisoCaixa>
        <p class="texto">
          Novos contratos passam a usar a v{{ versao.numero }}.
          <template v-if="base"
            >A v{{ base.numero }} fica preservada no histórico e contratos emitidos com ela não
            mudam.</template
          >
        </p>
        <CampoEntrada
          v-model="nota"
          rotulo="Nota da versão (opcional)"
          placeholder="O que mudou nesta versão"
        />
      </template>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="janela = null">{{
          naoReconhecidos.length ? 'Fechar' : 'Cancelar'
        }}</BotaoAcao>
        <BotaoAcao
          v-if="!naoReconhecidos.length"
          variante="primario"
          :icone="checkCirculo19"
          @click="confirmarDisponibilizar"
        >
          Disponibilizar
        </BotaoAcao>
      </template>
    </JanelaFigma>

    <!-- OD-08 -->
    <JanelaFigma
      :aberta="janela === 'substituir'"
      titulo="Substituir campo não reconhecido"
      :largura="520"
      :espaco="12"
      @fechar="janela = null"
    >
      <p class="texto">
        O campo <code>{{ marcador(campoErrado) }}</code> não existe na lista de campos dinâmicos.
      </p>
      <CampoEscolhaFiltro
        v-model="substituto"
        rotulo="Substituir por"
        formulario
        :opcoes="catalogo.map((c) => ({ valor: c.chave, rotulo: `${c.rotulo} · ${c.origem}` }))"
      />
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="janela = null">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" @click="substituir">Substituir</BotaoAcao>
      </template>
    </JanelaFigma>

    <!-- DE-05 -->
    <JanelaFigma
      :aberta="janela === 'ucs'"
      titulo="Configurar bloco de UCs"
      subtitulo="Tabela repetível · uma linha por UC do contrato"
      :largura="480"
      :espaco="10"
      @fechar="janela = null"
    >
      <label
        v-for="c in catalogo.filter(
          (x) => x.grupo === 'Unidades consumidoras' || x.chave === 'desconto',
        )"
        :key="c.chave"
        class="coluna"
      >
        <input
          type="checkbox"
          :checked="colunas.includes(c.chave)"
          @change="alternarColuna(c.chave)"
        />
        {{ c.rotulo }}
      </label>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="janela = null">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :desabilitado="!colunas.length" @click="aplicarUcs"
          >Aplicar</BotaoAcao
        >
      </template>
    </JanelaFigma>

    <JanelasModelo
      :janela="janela === 'historico' ? 'historico' : null"
      :modelo="modelo"
      @fechar="janela = null"
      @abrir-versao="abrirVersao"
    />
    <JanelaDescarte
      :aberta="descarteAberto"
      texto="As alterações deste rascunho não foram salvas e serão perdidas."
      @continuar="responderDescarte(false)"
      @descartar="responderDescarte(true)"
    />
  </div>
</template>

<style scoped>
.editor {
  display: flex;
  flex-direction: column;
  height: 100dvh;
  background: var(--cor-fundo);
  color: var(--cor-texto);
  line-height: normal;
}

.nao-encontrado {
  padding: 32px;
}

/* Cabeçalho do editor (DE-02): 12 × 20 px, borda inferior e 12 px entre os itens. */
.cabecalho {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 12px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
}

.voltar,
img {
  display: block;
}

.icone-doc {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 8px;
  background: var(--cor-info-suave);
}

.identificacao {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.identificacao h1 {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.identificacao p {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 11px;
}

.selo-versao {
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
  font-weight: 600;
}

.selo-versao--DISPONIVEL {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo-versao--ANTERIOR {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.salvamento {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px 4px 8px;
  border-radius: 12px;
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
  font-size: 12px;
  font-weight: 500;
}

.salvamento.salvo {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.salvamento.erro {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.espaco {
  flex: 1 0 0;
}

.corpo {
  display: flex;
  flex: 1 0 0;
  min-height: 0;
}

.area {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 10px 24px 24px;
  overflow-y: auto;
}

/* Barra de formatação: 6 × 10 px, raio de 10 px, botões de 30 px e ícones de 18 px. */
.barra {
  display: flex;
  align-items: center;
  gap: 4px;
  align-self: stretch;
  max-width: 1133px;
  padding: 6px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.ferramenta {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: none;
  cursor: pointer;
}

.ferramenta.ativo {
  background: var(--cor-destaque-suave);
}

.ferramenta:disabled,
.inserir:disabled,
.item-campo:disabled {
  cursor: default;
  opacity: 0.5;
}

.separador {
  width: 1px;
  height: 22px;
  margin: 0 2px;
  background: var(--cor-borda);
}

.seletor {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  min-width: 100px;
  padding: 5px 8px 5px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
}

.seletor--curto {
  min-width: 36px;
}

.inserir {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px 6px 10px;
  border: none;
  border-radius: 8px;
  background: var(--cor-destaque);
  color: var(--cor-texto-sobre-destaque, #fff);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.aviso-editor {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 9px 14px;
  border-radius: 8px;
  background: var(--cor-info-suave);
  font-size: 12px;
}

.area > :deep(.aviso-caixa) {
  align-self: stretch;
}

.papel {
  padding: 8px 0 24px;
}

/* Painel "Campos dinâmicos": 360 px à direita, com busca e grupos. */
.campos {
  display: flex;
  flex: 0 0 340px;
  flex-direction: column;
  gap: 8px;
  padding: 16px 20px;
  overflow-y: auto;
  border-left: 1px solid var(--cor-borda);
  background: var(--cor-superficie);
}

.campos h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.busca {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.busca input {
  flex: 1 0 0;
  min-width: 0;
  border: none;
  outline: none;
  font: inherit;
  font-size: 13px;
}

.dica {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 11px;
}

.campos h3 {
  margin: 10px 0 4px;
  color: var(--cor-texto-2);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.item-campo {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 7px 4px 7px 6px;
  border: none;
  border-radius: 6px;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.item-campo:hover:not(:disabled) {
  background: var(--cor-fundo);
}

.item-campo span {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
}

.item-campo strong {
  font-size: 13px;
  font-weight: 500;
}

.item-campo small {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.texto {
  margin: 0;
  font-size: 14px;
}

.coluna {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
}

.nota-dados {
  margin: 8px 0 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
