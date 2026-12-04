<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { chaves as chavesAssociados, obterAssociado } from '@/features/associados/associados-api'
import {
  chavesDocumentos,
  listarDocumentos,
  type DocumentoAssociado,
  type TipoDocumento,
} from '@/features/associados/documentos-api'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import casa20 from '@/shared/assets/figma/casa-20-texto.svg'
import documento20 from '@/shared/assets/figma/documento-20-texto2.svg'
import email20 from '@/shared/assets/figma/email-20-texto.svg'
import externo24 from '@/shared/assets/figma/externo-24-texto.svg'
import externo24Texto2 from '@/shared/assets/figma/externo-24-texto2.svg'
import fechar18 from '@/shared/assets/figma/fechar-18-texto2.svg'
import identidade20 from '@/shared/assets/figma/identidade-20-texto.svg'
import mais18 from '@/shared/assets/figma/mais-18-texto2.svg'
import mais24 from '@/shared/assets/figma/mais-24-texto.svg'
import pessoa20 from '@/shared/assets/figma/pessoa-20-texto2.svg'
import prancheta20 from '@/shared/assets/figma/prancheta-20-texto.svg'
import predio20 from '@/shared/assets/figma/predio-20-texto.svg'
import setaAbaixo24 from '@/shared/assets/figma/seta-abaixo-24-texto.svg'
import setaAcima24 from '@/shared/assets/figma/seta-acima-24-texto2.svg'
import telefone20 from '@/shared/assets/figma/telefone-20-texto.svg'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import IconeTraco from '@/shared/components/IconeTraco.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'

import {
  buscarAssociados,
  chavesAtendimento,
  classificar,
  iniciais,
  nomeContato,
  obterDetalhe,
  sugeridos,
  telefoneContato,
  vincularAssociado,
  type AssociadoAtendimento,
} from './atendimento-api'
import {
  chavesClassificacoes,
  listarCadastro,
  MAXIMO_ETIQUETAS,
  rotuloItem,
} from './classificacoes-api'
import JanelaDocumentoAssociado from './JanelaDocumentoAssociado.vue'
import MidiaConversa from './MidiaConversa.vue'

/**
 * Painel "Dados do associado" (AT-02/AT-05/AT-06/AT-11, lido pelo MCP figma): perfil, telefone,
 * e-mail do cadastro, "Ver cadastro" e as seções Atendimento (setor, responsável, protocolo),
 * Etiquetas (com o "+" do popover "Gerenciar Etiquetas"), Simulador de proposta, Documentos e Mídia.
 * Telefone igual não vincula sozinho: as sugestões só aparecem para o atendente escolher. Trocar ou
 * remover um vínculo exige motivo e fica no histórico. Setor e etiquetas são do ciclo; só o
 * responsável atual (com atendimento:classificar) os altera, em andamento, escolhendo itens ativos
 * (os que o ciclo já tem podem ficar).
 */
const props = defineProps<{ id: number }>()
const emit = defineEmits<{ fechar: []; abrirMensagem: [mensagemId: number, cursor: string] }>()

// Ao abrir o painel pelo botão da conversa, o foco vai para o fechar (e volta ao botão ao fechar).
const botaoFechar = ref<HTMLButtonElement | null>(null)
defineExpose({ focar: () => botaoFechar.value?.focus() })

const http = useHttpClient()
const queryClient = useQueryClient()
const { data: usuario } = useSessao()
const podeVincular = computed(() => temPermissao(usuario.value, 'atendimento:vincular-associado'))

const detalhe = useQuery({
  queryKey: computed(() => chavesAtendimento.detalhe(props.id)),
  queryFn: () => obterDetalhe(http, props.id),
})
const atual = computed(() => detalhe.data.value?.resumo.associado)

// E-mail do cadastro do associado (primeiro contato com e-mail), para quem pode consultá-lo.
const cadastro = useQuery({
  queryKey: computed(() => chavesAssociados.ficha(atual.value?.id ?? 0)),
  queryFn: () => obterAssociado(http, atual.value!.id),
  enabled: computed(() => !!atual.value && temPermissao(usuario.value, 'associados:consultar')),
})
const email = computed(() => cadastro.data.value?.contatos.find((c) => c.email)?.email)

// Seções recolhíveis (AT-02: Atendimento e Etiquetas abertas; Documentos e Mídia fechadas).
const secoes = reactive({ atendimento: true, etiquetas: true, documentos: false, midia: false })

// "Simulador de proposta (abre em nova aba)": o simulador do sistema é a proposta do Funil.
const router = useRouter()
const linkSimulador = computed(() => router.resolve({ name: 'oportunidades' }).href)

// Documentos (AT-11): os do cadastro do associado vinculado, lidos ao abrir a seção.
const podeVerDocumentos = computed(() =>
  temPermissao(usuario.value, 'associados:consultar-documentos'),
)
const documentos = useQuery({
  queryKey: computed(() => chavesDocumentos.lista(atual.value?.id ?? 0)),
  queryFn: () => listarDocumentos(http, atual.value!.id),
  enabled: computed(() => !!atual.value && secoes.documentos && podeVerDocumentos.value),
})
const ICONE_DOCUMENTO: Partial<Record<TipoDocumento, string>> = {
  IDENTIFICACAO: identidade20,
  PROCURACAO: identidade20,
  COMPROVANTE_ENDERECO: casa20,
}
const documentoAberto = ref<DocumentoAssociado | null>(null)
const nomeContatoPainel = computed(() =>
  detalhe.data.value ? nomeContato(detalhe.data.value.resumo) : '',
)

const editando = ref(false)
const mostrarEdicao = computed(() => podeVincular.value && (editando.value || !atual.value))

const listaSugeridos = useQuery({
  queryKey: computed(() => chavesAtendimento.sugeridos(props.id)),
  queryFn: () => sugeridos(http, props.id),
  enabled: mostrarEdicao,
})

const termo = ref('')
const busca = ref('')
const resultados = useQuery({
  queryKey: computed(() => chavesAtendimento.buscaAssociados(busca.value)),
  queryFn: () => buscarAssociados(http, busca.value),
  enabled: computed(() => busca.value.length >= 2),
})

const escolhido = ref<AssociadoAtendimento | null>(null)
const motivo = ref('')
const exigeMotivo = computed(() => !!atual.value)

const vincular = useMutation({
  mutationFn: (associadoId: number | undefined) =>
    vincularAssociado(http, props.id, {
      versaoConversa: detalhe.data.value!.versaoConversa,
      associadoId,
      motivo: motivo.value.trim() || undefined,
    }),
  onSuccess: () => {
    editando.value = false
    escolhido.value = null
    motivo.value = ''
  },
  onSettled: () => queryClient.invalidateQueries({ queryKey: chavesAtendimento.todos }),
})
const conflito = computed(() => codigoDoErro(vincular.error.value) === 'CONFLITO_CONCORRENTE')

// ---------------------------------------------------------------- setor e etiquetas
const resumo = computed(() => detalhe.data.value?.resumo)
const podeClassificar = computed(
  () =>
    temPermissao(usuario.value, 'atendimento:classificar') &&
    resumo.value?.situacao === 'EM_ATENDIMENTO' &&
    resumo.value.responsavel?.id === usuario.value?.id,
)
const classificando = ref(false)
const setorEscolhido = ref('')
const etiquetasEscolhidas = ref<number[]>([])
const setores = useQuery({
  queryKey: chavesClassificacoes.lista('setores', 'TODOS'),
  queryFn: () => listarCadastro(http, 'setores'),
  enabled: classificando,
})
const etiquetas = useQuery({
  queryKey: chavesClassificacoes.lista('etiquetas', 'TODOS'),
  queryFn: () => listarCadastro(http, 'etiquetas'),
  enabled: classificando,
})
// Escolhas: os ativos e, mesmo inativos, os que o ciclo já tem.
const opcoesSetor = computed(() =>
  (setores.data.value?.itens ?? []).filter((i) => i.ativo || i.id === resumo.value?.setor?.id),
)
const opcoesEtiqueta = computed(() =>
  (etiquetas.data.value?.itens ?? []).filter(
    (i) => i.ativo || resumo.value?.etiquetas.some((e) => e.id === i.id),
  ),
)
// Popover "Gerenciar Etiquetas": selecionadas na ordem escolhida (×) e as disponíveis (+).
const etiquetasSelecionadas = computed(() =>
  etiquetasEscolhidas.value
    .map((id) => opcoesEtiqueta.value.find((e) => e.id === id))
    .filter((e) => e !== undefined),
)
const etiquetasDisponiveis = computed(() =>
  opcoesEtiqueta.value.filter((e) => !etiquetasEscolhidas.value.includes(e.id)),
)

function abrirClassificacao() {
  setorEscolhido.value = resumo.value?.setor ? String(resumo.value.setor.id) : ''
  etiquetasEscolhidas.value = resumo.value?.etiquetas.map((e) => e.id) ?? []
  salvarClassificacao.reset()
  classificando.value = true
}

const salvarClassificacao = useMutation({
  mutationFn: () =>
    classificar(http, props.id, {
      versao: detalhe.data.value!.versao,
      setorId: setorEscolhido.value ? Number(setorEscolhido.value) : undefined,
      etiquetaIds: etiquetasEscolhidas.value,
    }),
  onSuccess: () => (classificando.value = false),
  onSettled: () => queryClient.invalidateQueries({ queryKey: chavesAtendimento.todos }),
})
const conflitoClassificacao = computed(
  () => codigoDoErro(salvarClassificacao.error.value) === 'CONFLITO_CONCORRENTE',
)

function confirmar(associadoId?: number) {
  if (exigeMotivo.value && !motivo.value.trim()) return
  vincular.mutate(associadoId)
}
</script>

<template>
  <aside id="painel-associado" class="painel cartao" aria-labelledby="titulo-associado">
    <header class="topo">
      <h2 id="titulo-associado">Dados do associado</h2>
      <button
        ref="botaoFechar"
        type="button"
        class="botao-icone sem-borda"
        aria-label="Fechar painel do associado"
        title="Fechar painel"
        @click="emit('fechar')"
      >
        <IconeTraco nome="fechar" />
      </button>
    </header>

    <p v-if="detalhe.isPending.value" role="status">Carregando…</p>
    <div v-else-if="detalhe.isError.value">
      <AlertaMensagem tipo="erro">{{ describeApiError(detalhe.error.value) }}</AlertaMensagem>
      <button type="button" class="secundario" @click="detalhe.refetch()">Tentar de novo</button>
    </div>
    <template v-else-if="detalhe.data.value">
      <div v-if="atual" class="atual">
        <!-- O selo de situação do quadro ("Ativo") não vem da API: no lugar, tipo e documento. -->
        <div class="identidade">
          <span class="avatar" aria-hidden="true">{{ iniciais(atual.nome) }}</span>
          <p>
            <strong>{{ atual.nome }}</strong>
            <span class="ajuda">{{ atual.tipo }} · {{ atual.documentoMascarado }}</span>
          </p>
        </div>
        <p class="contato">
          <img :src="telefone20" alt="" width="20" height="20" />
          <span class="visualmente-oculto">Telefone:</span>
          {{ telefoneContato(detalhe.data.value.resumo.contatoNumero) }}
        </p>
        <p v-if="email" class="contato">
          <img :src="email20" alt="" width="20" height="20" />
          <span class="visualmente-oculto">E-mail:</span>
          {{ email }}
        </p>
        <RouterLink :to="{ name: 'associado', params: { id: atual.id } }" class="ver-cadastro">
          <img :src="externo24" alt="" width="24" height="24" />
          Ver cadastro
        </RouterLink>
        <button
          v-if="podeVincular && !editando"
          type="button"
          class="link"
          @click="editando = true"
        >
          Alterar vínculo
        </button>
      </div>
      <div v-else class="sem-vinculo">
        <p class="contato">
          <img :src="telefone20" alt="" width="20" height="20" />
          <span class="visualmente-oculto">Telefone:</span>
          {{ telefoneContato(detalhe.data.value.resumo.contatoNumero) }}
        </p>
        <p class="ajuda">Nenhum associado vinculado a esta conversa.</p>
      </div>

      <div v-if="mostrarEdicao" class="edicao">
        <AlertaMensagem v-if="conflito" tipo="aviso">
          O vínculo foi alterado por outra pessoa. Confira o associado atual e tente de novo.
        </AlertaMensagem>
        <AlertaMensagem v-else-if="vincular.isError.value" tipo="erro">
          {{ describeApiError(vincular.error.value) }}
        </AlertaMensagem>

        <template v-if="listaSugeridos.data.value?.length">
          <h3>Sugestões pelo telefone</h3>
          <p class="ajuda">
            Confira antes de vincular: o mesmo telefone pode pertencer a mais de um associado.
          </p>
          <ul class="opcoes">
            <li v-for="a in listaSugeridos.data.value" :key="`s-${a.id}`">
              <label>
                <input v-model="escolhido" type="radio" name="associado" :value="a" />
                {{ a.nome }} <span class="ajuda">{{ a.documentoMascarado }}</span>
              </label>
            </li>
          </ul>
        </template>

        <form role="search" @submit.prevent="busca = termo.trim()">
          <label for="busca-associado">Buscar associado</label>
          <input
            id="busca-associado"
            v-model="termo"
            type="search"
            maxlength="100"
            placeholder="Nome ou documento"
          />
        </form>
        <ul v-if="resultados.data.value?.length" class="opcoes">
          <li v-for="a in resultados.data.value" :key="`b-${a.id}`">
            <label>
              <input v-model="escolhido" type="radio" name="associado" :value="a" />
              {{ a.nome }} <span class="ajuda">{{ a.documentoMascarado }}</span>
            </label>
          </li>
        </ul>
        <p v-else-if="resultados.isSuccess.value" class="ajuda">Nenhum associado encontrado.</p>

        <div v-if="exigeMotivo" class="campo">
          <label for="motivo-vinculo">Motivo da alteração</label>
          <input id="motivo-vinculo" v-model="motivo" maxlength="500" required />
        </div>
        <div class="acoes">
          <button
            type="button"
            :disabled="!escolhido || (exigeMotivo && !motivo.trim()) || vincular.isPending.value"
            @click="confirmar(escolhido?.id)"
          >
            Vincular associado
          </button>
          <button
            v-if="atual"
            type="button"
            class="secundario"
            :disabled="!motivo.trim() || vincular.isPending.value"
            @click="confirmar(undefined)"
          >
            Remover vínculo
          </button>
          <button v-if="editando" type="button" class="secundario" @click="editando = false">
            Cancelar
          </button>
        </div>
      </div>

      <section class="secao" aria-labelledby="titulo-secao-atendimento">
        <h3 id="titulo-secao-atendimento">
          <button
            type="button"
            class="alternar"
            :aria-expanded="secoes.atendimento"
            aria-controls="secao-atendimento"
            @click="secoes.atendimento = !secoes.atendimento"
          >
            Atendimento
            <img :src="secoes.atendimento ? setaAcima24 : setaAbaixo24" alt="" />
          </button>
        </h3>
        <dl v-show="secoes.atendimento" id="secao-atendimento" class="dados">
          <div>
            <dt><img :src="predio20" alt="" width="20" height="20" />Setor</dt>
            <dd>
              {{
                detalhe.data.value.resumo.setor ? rotuloItem(detalhe.data.value.resumo.setor) : '—'
              }}
            </dd>
          </div>
          <div>
            <dt><img :src="pessoa20" alt="" width="20" height="20" />Responsável</dt>
            <dd>{{ detalhe.data.value.resumo.responsavel?.nome ?? '—' }}</dd>
          </div>
          <div>
            <dt><img :src="documento20" alt="" width="20" height="20" />Protocolo</dt>
            <dd>{{ detalhe.data.value.resumo.codigo }}</dd>
          </div>
        </dl>
      </section>

      <section class="secao" aria-labelledby="titulo-secao-etiquetas">
        <h3 id="titulo-secao-etiquetas">
          <button
            type="button"
            class="alternar"
            :aria-expanded="secoes.etiquetas"
            aria-controls="secao-etiquetas"
            @click="secoes.etiquetas = !secoes.etiquetas"
          >
            Etiquetas
            <img :src="secoes.etiquetas ? setaAcima24 : setaAbaixo24" alt="" />
          </button>
        </h3>
        <div v-show="secoes.etiquetas" id="secao-etiquetas" class="etiquetas">
          <span v-for="e in detalhe.data.value.resumo.etiquetas" :key="e.id" class="etiqueta-figma">
            {{ rotuloItem(e) }}
          </span>
          <span v-if="!detalhe.data.value.resumo.etiquetas.length" class="ajuda">Sem etiqueta</span>
          <!-- Popover "Gerenciar Etiquetas" (764:71713). O setor do ciclo também se troca aqui:
               o quadro não tem outro lugar para isso. -->
          <PainelFlutuante
            v-if="podeClassificar"
            v-model:aberto="classificando"
            rotulo="Gerenciar etiquetas"
            :largura="245"
            :espaco="10"
            fixo
            acima
          >
            <template #gatilho>
              <button
                type="button"
                class="mais-etiqueta"
                aria-label="Gerenciar etiquetas"
                title="Gerenciar etiquetas"
                aria-haspopup="dialog"
                :aria-expanded="classificando"
                @click="classificando ? (classificando = false) : abrirClassificacao()"
              >
                <img :src="mais24" alt="" width="24" height="24" />
              </button>
            </template>
            <form
              class="gerenciar"
              aria-label="Setor e etiquetas do atendimento"
              @submit.prevent="salvarClassificacao.mutate()"
            >
              <p class="titulo-popover">Gerenciar Etiquetas</p>
              <AlertaMensagem v-if="conflitoClassificacao" tipo="aviso">
                O atendimento foi alterado por outra pessoa. Confira a classificação atual e tente
                de novo.
              </AlertaMensagem>
              <AlertaMensagem v-else-if="salvarClassificacao.isError.value" tipo="erro">
                {{ describeApiError(salvarClassificacao.error.value) }}
              </AlertaMensagem>
              <label for="classificacao-setor" class="rotulo-popover">Setor</label>
              <select id="classificacao-setor" v-model="setorEscolhido">
                <option value="">Nenhum</option>
                <option v-for="s in opcoesSetor" :key="s.id" :value="String(s.id)">
                  {{ rotuloItem(s) }}
                </option>
              </select>
              <p class="rotulo-popover">Selecionadas</p>
              <div class="chips">
                <label v-for="e in etiquetasSelecionadas" :key="e.id" class="chip-etiqueta">
                  <input
                    v-model="etiquetasEscolhidas"
                    type="checkbox"
                    class="visualmente-oculto"
                    :value="e.id"
                  />
                  {{ rotuloItem(e) }}
                  <img :src="fechar18" alt="" width="18" height="18" />
                </label>
                <span v-if="!etiquetasSelecionadas.length" class="ajuda">Nenhuma</span>
              </div>
              <p class="rotulo-popover">Disponíveis</p>
              <div class="chips">
                <label v-for="e in etiquetasDisponiveis" :key="e.id" class="chip-etiqueta">
                  <input
                    v-model="etiquetasEscolhidas"
                    type="checkbox"
                    class="visualmente-oculto"
                    :value="e.id"
                    :disabled="etiquetasEscolhidas.length >= MAXIMO_ETIQUETAS"
                  />
                  {{ rotuloItem(e) }}
                  <img :src="mais18" alt="" width="18" height="18" />
                </label>
                <span
                  v-if="etiquetas.isSuccess.value && !etiquetasDisponiveis.length"
                  class="ajuda"
                >
                  Nenhuma etiqueta ativa disponível.
                </span>
              </div>
              <p class="ajuda">Até {{ MAXIMO_ETIQUETAS }} etiquetas.</p>
              <div class="acoes-popover">
                <button type="button" class="secundario" @click="classificando = false">
                  Cancelar
                </button>
                <button type="submit" :disabled="salvarClassificacao.isPending.value">
                  Aplicar
                </button>
              </div>
            </form>
          </PainelFlutuante>
        </div>
      </section>

      <a :href="linkSimulador" target="_blank" rel="noopener" class="alternar simulador">
        Simulador de proposta
        <img :src="externo24Texto2" alt="" width="24" height="24" />
        <span class="visualmente-oculto">(abre em nova aba)</span>
      </a>

      <section class="secao" aria-labelledby="titulo-secao-documentos">
        <h3 id="titulo-secao-documentos">
          <button
            type="button"
            class="alternar"
            :aria-expanded="secoes.documentos"
            aria-controls="secao-documentos"
            @click="secoes.documentos = !secoes.documentos"
          >
            Documentos
            <img :src="secoes.documentos ? setaAcima24 : setaAbaixo24" alt="" />
          </button>
        </h3>
        <div v-show="secoes.documentos" id="secao-documentos" class="documentos">
          <p v-if="!atual" class="ajuda">
            Vincule a conversa a um associado para ver os documentos.
          </p>
          <p v-else-if="!podeVerDocumentos" class="ajuda">Sem permissão para ver os documentos.</p>
          <template v-else>
            <button
              v-for="d in documentos.data.value ?? []"
              :key="d.id"
              type="button"
              class="documento"
              @click="documentoAberto = d"
            >
              <img :src="ICONE_DOCUMENTO[d.tipo] ?? prancheta20" alt="" width="20" height="20" />
              {{ d.tipoRotulo }}
            </button>
            <p v-if="documentos.isSuccess.value && !documentos.data.value?.length" class="ajuda">
              Nenhum documento no cadastro.
            </p>
            <p v-if="documentos.isError.value" class="ajuda">
              {{ describeApiError(documentos.error.value) }}
            </p>
          </template>
        </div>
      </section>
      <JanelaDocumentoAssociado
        :associado-id="atual?.id ?? null"
        :documento="documentoAberto"
        :nome="atual?.nome ?? nomeContatoPainel"
        @fechar="documentoAberto = null"
      />

      <div class="secao">
        <h3 id="titulo-secao-midia">
          <button
            type="button"
            class="alternar"
            :aria-expanded="secoes.midia"
            aria-controls="secao-midia"
            @click="secoes.midia = !secoes.midia"
          >
            Mídia
            <img :src="secoes.midia ? setaAcima24 : setaAbaixo24" alt="" />
          </button>
        </h3>
        <div v-if="secoes.midia" id="secao-midia">
          <MidiaConversa
            :atendimento="id"
            sem-titulo
            @abrir-mensagem="(m, cursor) => emit('abrirMensagem', m, cursor)"
          />
        </div>
      </div>
    </template>
  </aside>
</template>

<style scoped>
/* 18:2561 (MCP figma): 280 px, 16 px de respiro, 10 px entre blocos; rola por dentro. */
.painel {
  margin: 0;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 16px 8px;
  overflow-y: auto;
}

.topo {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.topo h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.topo .botao-icone {
  width: 36px;
  height: 36px;
  border: none;
  border-radius: 22px;
  background: var(--cor-superficie-2);
}

h3 {
  margin: 0.5rem 0 0.25rem;
  font-size: 0.9rem;
}

.atual,
.sem-vinculo {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.identidade {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-top: 4px;
}

.identidade p {
  margin: 0;
  min-width: 0;
}

.identidade strong {
  display: block;
  font-size: 17px;
  font-weight: 500;
  overflow-wrap: anywhere;
}

.identidade .ajuda {
  display: block;
  margin-top: 4px;
}

.avatar {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 50px;
  height: 50px;
  border-radius: 25px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 17px;
  font-weight: 500;
}

.contato {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 0;
  padding-top: 2px;
  font-size: 15px;
  overflow-wrap: anywhere;
}

.contato img {
  flex-shrink: 0;
}

.ver-cadastro {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  width: 100%;
  box-sizing: border-box;
  padding: 10px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
  text-decoration: none;
}

.ver-cadastro:hover {
  background: var(--cor-superficie-2);
}

.atual > .link {
  align-self: flex-start;
}

.secao h3 {
  margin: 0;
}

/* Accordion Header: 18 px SemiBold, 14 px acima e abaixo, divisória embaixo. */
.alternar {
  display: flex;
  width: 100%;
  justify-content: space-between;
  align-items: center;
  box-sizing: border-box;
  padding: 14px 0;
  border: none;
  border-bottom: 1px solid var(--cor-borda);
  border-radius: 0;
  background: none;
  color: var(--cor-texto);
  font-size: 18px;
  font-weight: 600;
  text-align: left;
  text-decoration: none;
}

a.simulador:hover {
  color: var(--cor-destaque-forte);
}

/* Info Row: ícone de 20, rótulo de 14 px em 95 px, valor de 15 px. */
.dados {
  margin: 10px 0 0;
}

.dados div {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 7px 0;
}

.dados dt {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  width: calc(95px + 32px);
  color: var(--cor-texto-2);
  font-size: 14px;
}

.dados dd {
  margin: 0;
  min-width: 0;
  font-size: 15px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* Tags (18:2620): no quadro, 8 px entre itens e 249 px, 1 px além do respiro do painel (que corta).
   Aqui 7 px na horizontal, para o "+" caber ao lado de duas etiquetas como no AT-05. */
.etiquetas {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 7px;
  margin-top: 10px;
}

.etiqueta-figma,
.chip-etiqueta {
  display: inline-flex;
  align-items: center;
  padding: 5px 12px;
  border-radius: 14px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
}

.mais-etiqueta {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  border: 1px solid var(--cor-borda);
  border-radius: 22px;
  background: var(--cor-superficie);
}

/* Popover "Gerenciar Etiquetas" (764:71713): 17 px de respiro, 10 px entre blocos. */
.gerenciar {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.titulo-popover {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.rotulo-popover {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.gerenciar select {
  width: 100%;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip-etiqueta {
  gap: 4px;
  padding-right: 8px;
  cursor: pointer;
}

.chip-etiqueta:has(input:disabled) {
  opacity: 0.5;
  cursor: not-allowed;
}

.chip-etiqueta:has(input:focus-visible) {
  outline: 2px solid var(--cor-destaque);
  outline-offset: 2px;
}

.acoes-popover {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.documentos {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 10px;
}

.documento {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 9px 13px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 400;
  text-align: left;
}

.documento:hover {
  background: var(--cor-superficie-2);
}

.documentos .ajuda {
  margin: 0;
}

.edicao input[type='search'],
.edicao .campo input {
  width: 100%;
  box-sizing: border-box;
}

.opcoes {
  list-style: none;
  padding: 0;
  margin: 0.25rem 0;
}
</style>
