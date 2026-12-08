<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { describeApiError } from '@/shared/api/errors'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import { avisar } from '@/shared/components/use-avisos'
import clipe14 from '@/shared/assets/figma/clipe-14-texto2.svg'
import clipe22 from '@/shared/assets/figma/clipe-22-texto2.svg'
import editar15 from '@/shared/assets/figma/editar-15-texto2.svg'
import email15 from '@/shared/assets/figma/email-15-destaque.svg'
import email19 from '@/shared/assets/figma/email-19-texto2.svg'
import joinha17 from '@/shared/assets/figma/joinha-17-texto2.svg'
import microfone22 from '@/shared/assets/figma/microfone-22-texto2.svg'
import nota15 from '@/shared/assets/figma/nota-15-info.svg'
import notaAtiva19 from '@/shared/assets/figma/nota-19-destaque.svg'
import nota19 from '@/shared/assets/figma/nota-19-texto2.svg'
import pontoAndamento from '@/shared/assets/figma/ponto-8-info.svg'
import pontoEncerrado from '@/shared/assets/figma/ponto-8-texto3.svg'
import recibo15 from '@/shared/assets/figma/recibo-15-alerta.svg'
import robo15 from '@/shared/assets/figma/robo-15-texto2.svg'
import seta17 from '@/shared/assets/figma/seta-direita-17-destaque.svg'
import sorriso17 from '@/shared/assets/figma/sorriso-17-texto2.svg'
import sorriso22 from '@/shared/assets/figma/sorriso-22-texto2.svg'
import tarefa15 from '@/shared/assets/figma/tarefa-15-info.svg'
import app15 from '@/shared/assets/figma/check-circulo-15-destaque-forte.svg'
import whatsapp15 from '@/shared/assets/figma/whatsapp-15-destaque.svg'
import whatsappAtivo19 from '@/shared/assets/figma/whatsapp-19-destaque.svg'
import whatsapp19 from '@/shared/assets/figma/whatsapp-19-texto2.svg'

import {
  chaves,
  consultarHistorico,
  formatarTelefone,
  rotuloCampo,
  type Associado,
} from './associados-api'
import {
  chavesCadastro,
  listarEquipe,
  listarNotas,
  registrarNota,
  type MembroEquipe,
} from './cadastro/cadastro-api'
import { contatosDoCadastro } from './contatos-cadastro'
import {
  atendimentosDoAssociado,
  eventoDaApi,
  eventoDaNota,
  eventosDemo,
  eventosDoVinculo,
  FILTROS_LINHA,
  quandoLegivel,
  registrarEvento,
  type FiltroLinha,
  type TipoEvento,
} from './detalhe/linha-do-tempo.mock'
import { listarAcessos } from './portal/acesso-app-api'
import { eventoDaTrilha, listarTrilha } from './portal/trilha-app'
import { agoraDemo } from './simulacao.mock'
import { useVinculosUsina } from './vinculos-usina'

/**
 * Aba Histórico do associado (AD-05 e AD-10 a AD-19, lidos pelo MCP figma): as visões "Linha do
 * tempo" e "Atendimentos" (`?visao=`), o compositor de nota, e-mail ou WhatsApp, o cartão da linha
 * do tempo com os filtros em pílula e os eventos (marcador de 30 px, texto de 14 px, data de 12 px e
 * os cartões de nota, mensagem e e-mail) e "Carregar eventos anteriores". Alterações e notas vêm da
 * API (`associados:consultar-historico`; a nota é gravada com `associados:anotar` e menciona quem
 * for citado como "@Nome" da equipe). E-mails, mensagens, atividades, cobranças, automações e os
 * atendimentos, da demonstração (linha-do-tempo.mock.ts); e-mails e mensagens enviados aqui ficam
 * só nesta sessão.
 */
const props = defineProps<{
  associado: Associado
  podeHistorico: boolean
}>()

const http = useHttpClient()
const route = useRoute()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const podeAnotar = computed(() => temPermissao(sessao.value, 'associados:anotar'))

const alteracoes = useQuery({
  queryKey: computed(() => [...chaves.historico(props.associado.id), 'linha-do-tempo']),
  queryFn: () => consultarHistorico(http, props.associado.id, 0, '', 50),
  enabled: computed(() => props.podeHistorico),
})
const notas = useQuery({
  queryKey: computed(() => chavesCadastro.notas(props.associado.id)),
  queryFn: () => listarNotas(http, props.associado.id),
  enabled: computed(() => props.podeHistorico),
})

// Trilha do app/portal do cliente (`portal:gerenciar-acessos`): login, aceite de termos, chamados, pedidos e
// downloads de cada pessoa, no filtro "App do cliente".
const podeVerApp = computed(() => temPermissao(sessao.value, 'portal:gerenciar-acessos'))
const trilha = useQuery({
  queryKey: computed(() => ['portal-trilha', props.associado.id]),
  queryFn: () => listarTrilha(http, props.associado.id),
  enabled: podeVerApp,
})
const pessoasApp = useQuery({
  queryKey: computed(() => ['portal-acessos', props.associado.id]),
  queryFn: () => listarAcessos(http, props.associado.id),
  enabled: podeVerApp,
})
const nomesApp = computed(
  () => new Map((pessoasApp.data.value?.pessoas ?? []).map((p) => [p.contaId, p.nome])),
)

// Vínculos cadastrais das UCs com usinas (API, com `vinculos-usina:consultar`), inclusive os
// encerrados e o motivo: entram como alterações na linha do tempo.
const { vinculos } = useVinculosUsina(computed(() => props.associado.id))

const eventos = computed(() =>
  [
    ...eventosDemo(props.associado.id, props.associado.nome),
    ...(notas.data.value?.itens ?? []).map(eventoDaNota),
    ...(alteracoes.data.value?.itens ?? []).map((r) => eventoDaApi(r, rotuloCampo)),
    ...(vinculos.data.value ?? []).flatMap(eventosDoVinculo),
    ...(trilha.data.value ?? []).map((r) => eventoDaTrilha(r, nomesApp.value)),
  ].sort((a, b) => b.quando.localeCompare(a.quando)),
)
const atendimentos = computed(() => atendimentosDoAssociado(props.associado.nome))

const visao = computed(() => (route.query.visao === 'atendimentos' ? 'atendimentos' : 'linha'))
const visoes = computed(() => [
  {
    rotulo: 'Linha do tempo',
    contagem: eventos.value.length,
    para: { query: { aba: 'historico' } },
    ativa: visao.value === 'linha',
  },
  {
    rotulo: 'Atendimentos',
    contagem: atendimentos.value.length,
    para: { query: { aba: 'historico', visao: 'atendimentos' } },
    ativa: visao.value === 'atendimentos',
  },
])

const POR_PAGINA = 12
const filtro = ref<FiltroLinha>('tudo')
const quantos = ref(POR_PAGINA)
watch(filtro, () => (quantos.value = POR_PAGINA))
const filtrados = computed(() =>
  filtro.value === 'tudo'
    ? eventos.value
    : eventos.value.filter((e) => e.filtros.includes(filtro.value)),
)
const visiveis = computed(() => filtrados.value.slice(0, quantos.value))

const MARCADORES: Record<TipoEvento, string> = {
  NOTA: nota15,
  ALTERACAO: editar15,
  COBRANCA: recibo15,
  AUTOMACAO: robo15,
  ATIVIDADE: tarefa15,
  WHATSAPP: whatsapp15,
  EMAIL: email15,
  APP: app15,
}

// Compositor de comentário (AD-05, AD-10): nota interna, e-mail ou WhatsApp.
type Modo = 'nota' | 'email' | 'whatsapp'
const modo = ref<Modo>('nota')
const texto = ref('')
const anexo = ref<string>('')
const entradaArquivo = ref<HTMLInputElement | null>(null)
const campoTexto = ref<HTMLTextAreaElement | null>(null)
const contatos = computed(() => contatosDoCadastro(props.associado))
const telefone = computed(() => formatarTelefone(contatos.value.principal?.telefone))
const email = computed(() => contatos.value.principal?.email || '—')
const MODOS: { id: Modo; rotulo: string; icone: string; ativo: string }[] = [
  { id: 'nota', rotulo: 'Nota interna', icone: nota19, ativo: notaAtiva19 },
  { id: 'email', rotulo: 'E-mail', icone: email19, ativo: email19 },
  { id: 'whatsapp', rotulo: 'WhatsApp', icone: whatsapp19, ativo: whatsappAtivo19 },
]
const placeholder = computed(
  () =>
    ({
      nota: 'Adicione uma nota. Use @ para mencionar alguém da equipe.',
      email: 'Escreva o e-mail…',
      whatsapp: 'Escreva a mensagem de WhatsApp…',
    })[modo.value],
)
const botao = computed(
  () =>
    ({ nota: 'Adicionar nota', email: 'Enviar e-mail', whatsapp: 'Enviar WhatsApp' })[modo.value],
)
const destinoPossivel = computed(() =>
  modo.value === 'email'
    ? email.value !== '—'
    : modo.value === 'whatsapp'
      ? telefone.value !== '—'
      : podeAnotar.value && !salvandoNota.value,
)
// O anexo da nota depende dos documentos do associado (ainda sem backend); e-mail e WhatsApp
// continuam demonstrativos.
const anexoPermitido = computed(() => modo.value !== 'nota')
watch(modo, () => {
  if (!anexoPermitido.value) anexo.value = ''
})

function escolherArquivo(arquivos: FileList | null) {
  anexo.value = arquivos?.[0]?.name ?? ''
}

function inserirEmoji() {
  texto.value = `${texto.value}🙂`
}

/** Membros da equipe citados como "@Nome" no texto (o nome mais longo primeiro). */
function mencionados(conteudo: string, membros: MembroEquipe[]): MembroEquipe[] {
  const texto = conteudo.toLocaleLowerCase('pt-BR')
  return [...membros]
    .sort((a, b) => b.nome.length - a.nome.length)
    .filter((m) => texto.includes(`@${m.nome.toLocaleLowerCase('pt-BR')}`))
}

const podeMencionar = computed(
  () => podeAnotar.value && temPermissao(sessao.value, 'equipe:consultar'),
)
const nota = useMutation({
  mutationFn: async (conteudo: string) => {
    const membros = podeMencionar.value
      ? await queryClient.ensureQueryData({
          queryKey: chavesCadastro.equipe,
          queryFn: () => listarEquipe(http),
        })
      : []
    const citados = mencionados(conteudo, membros)
    return registrarNota(
      http,
      props.associado.id,
      conteudo,
      citados.map((m) => m.id),
    )
  },
  onSuccess: async (registrada) => {
    texto.value = ''
    await queryClient.invalidateQueries({ queryKey: chavesCadastro.notas(props.associado.id) })
    const [primeiro] = registrada.mencoes
    avisar(
      'Nota adicionada',
      primeiro
        ? `A nota foi registrada no Histórico e @${primeiro.nome} foi mencionado.`
        : 'A nota foi registrada no Histórico.',
    )
  },
})
const salvandoNota = computed(() => nota.isPending.value)
const erroNota = computed(() => {
  if (!nota.isError.value) return ''
  const campos = camposDoErro(nota.error.value)
  return campos.texto ?? campos.mencoes ?? describeApiError(nota.error.value)
})

function enviar() {
  const conteudo = texto.value.trim()
  if (!conteudo) {
    campoTexto.value?.focus()
    return
  }
  if (modo.value === 'nota') {
    nota.mutate(conteudo)
    return
  }
  const autor = 'João Lucas'
  const whatsapp = modo.value === 'whatsapp'
  registrarEvento(props.associado.id, {
    tipo: whatsapp ? 'WHATSAPP' : 'EMAIL',
    texto: whatsapp ? `${autor} enviou mensagem por WhatsApp` : `${autor} enviou um e-mail`,
    quando: agoraDemo(),
    filtros: whatsapp ? ['mensagens'] : anexo.value ? ['emails', 'anexos'] : ['emails'],
    corpo: conteudo,
    anexo: anexo.value || undefined,
    rodape: whatsapp ? { atendimento: true } : { texto: `Enviado para ${email.value}` },
  })
  avisar('Registrado com sucesso', 'A alteração foi registrada na linha do tempo do associado.')
  texto.value = ''
  anexo.value = ''
}
</script>

<template>
  <div class="aba-historico">
    <div class="visoes">
      <AbasSegmento rotulo="Visões do histórico" :abas="visoes" />
      <span class="espaco" />
      <span class="nota-registros">Registros somente leitura · ordem decrescente</span>
    </div>

    <template v-if="visao === 'linha'">
      <div class="compositor" :class="{ externo: modo !== 'nota' }">
        <p v-if="modo !== 'nota'" class="destino">
          <span>{{ modo === 'whatsapp' ? 'WhatsApp:' : 'E-mail:' }}</span>
          {{ modo === 'whatsapp' ? telefone : email }}
        </p>
        <textarea
          ref="campoTexto"
          v-model="texto"
          :placeholder="placeholder"
          :aria-label="placeholder"
          rows="1"
        />
        <p v-if="modo === 'nota' && erroNota" class="erro-nota" role="alert">{{ erroNota }}</p>
        <p v-if="anexo" class="anexo-escolhido">
          <img :src="clipe14" alt="" /> {{ anexo }}
          <button type="button" @click="anexo = ''">Remover</button>
        </p>
        <div class="barra">
          <div class="modos" role="radiogroup" aria-label="Tipo de registro">
            <button
              v-for="m in MODOS"
              :key="m.id"
              type="button"
              role="radio"
              :aria-checked="modo === m.id"
              :aria-label="m.rotulo"
              :class="{ ativo: modo === m.id }"
              @click="modo = m.id"
            >
              <img :src="modo === m.id ? m.ativo : m.icone" alt="" />
            </button>
          </div>
          <span class="espaco" />
          <button
            type="button"
            class="icone"
            disabled
            aria-label="Gravar áudio (indisponível)"
            title="Gravação de áudio indisponível"
          >
            <img :src="microfone22" alt="" />
          </button>
          <label
            class="icone"
            :class="{ desabilitado: !anexoPermitido }"
            aria-label="Anexar arquivo"
            :title="
              anexoPermitido ? undefined : 'Anexo em nota: depende dos documentos do associado'
            "
          >
            <input
              ref="entradaArquivo"
              type="file"
              class="visualmente-oculto"
              :disabled="!anexoPermitido"
              @change="escolherArquivo(($event.target as HTMLInputElement).files)"
            />
            <img :src="clipe22" alt="" />
          </label>
          <button type="button" class="icone" aria-label="Inserir emoji" @click="inserirEmoji">
            <img :src="sorriso22" alt="" />
          </button>
          <BotaoAcao variante="primario" :desabilitado="!destinoPossivel" @click="enviar">
            {{ botao }}
          </BotaoAcao>
        </div>
      </div>

      <section class="cartao-aba linha-do-tempo" aria-labelledby="titulo-linha">
        <div class="titulo">
          <h2 id="titulo-linha">Linha do tempo</h2>
        </div>
        <div class="filtros" role="group" aria-label="Filtrar a linha do tempo">
          <button
            v-for="f in FILTROS_LINHA"
            :key="f.id"
            type="button"
            :aria-pressed="filtro === f.id"
            @click="filtro = f.id"
          >
            {{ f.rotulo }}
          </button>
        </div>

        <AlertaMensagem v-if="alteracoes.isError.value" tipo="erro">
          {{ describeApiError(alteracoes.error.value) }}
        </AlertaMensagem>
        <AlertaMensagem v-if="notas.isError.value" tipo="erro">
          {{ describeApiError(notas.error.value) }}
        </AlertaMensagem>

        <ol class="eventos">
          <li v-for="e in visiveis" :key="e.id" class="evento">
            <span class="marcador"><img :src="MARCADORES[e.tipo]" alt="" /></span>
            <div class="conteudo" :class="{ 'com-cartao': e.corpo }">
              <div class="linha">
                <p>{{ e.texto }}</p>
                <time :datetime="e.quando">{{ quandoLegivel(e.quando) }}</time>
              </div>
              <div v-if="e.corpo && e.tipo === 'NOTA'" class="cartao-nota">
                <p>{{ e.corpo }}</p>
                <span v-if="e.anexo" class="anexo"><img :src="clipe14" alt="" />{{ e.anexo }}</span>
              </div>
              <div v-else-if="e.corpo" class="cartao-mensagem">
                <p>{{ e.corpo }}</p>
                <span v-if="e.anexo" class="anexo"><img :src="clipe14" alt="" />{{ e.anexo }}</span>
                <div class="rodape-mensagem">
                  <img :src="joinha17" alt="" />
                  <img :src="sorriso17" alt="" />
                  <span class="espaco" />
                  <RouterLink v-if="e.rodape?.atendimento" :to="{ name: 'atendimento' }">
                    Ver conversa no Atendimento
                  </RouterLink>
                  <span v-else-if="e.rodape?.texto" class="enviado">{{ e.rodape.texto }}</span>
                </div>
              </div>
            </div>
          </li>
        </ol>
        <p v-if="!filtrados.length" class="vazio">Nenhum registro neste filtro.</p>
        <div v-if="filtrados.length > quantos" class="carregar">
          <button type="button" @click="quantos += POR_PAGINA">Carregar eventos anteriores</button>
        </div>
      </section>
    </template>

    <section v-else class="cartao-aba" aria-labelledby="titulo-atendimentos">
      <div class="titulo atendimentos-titulo">
        <h2 id="titulo-atendimentos">Histórico de atendimentos</h2>
        <span class="espaco" />
        <span class="complemento">Conversas de todos os canais com este associado</span>
      </div>
      <table v-if="atendimentos.length" class="tabela">
        <colgroup>
          <col style="width: 162px" />
          <col style="width: 160px" />
          <col style="width: 130px" />
          <col style="width: 150px" />
          <col style="width: 150px" />
          <col style="width: 140px" />
          <col style="width: 140px" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col">Protocolo</th>
            <th scope="col">Iniciado em</th>
            <th scope="col">Setor</th>
            <th scope="col">Atendente</th>
            <th scope="col">Encerrado por</th>
            <th scope="col">Etiqueta</th>
            <th scope="col">Situação</th>
            <th scope="col" class="direita">Ações</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in atendimentos" :key="a.protocolo">
            <td class="forte">{{ a.protocolo }}</td>
            <td>{{ a.iniciadoEm }}</td>
            <td>{{ a.setor }}</td>
            <td>{{ a.atendente }}</td>
            <td>{{ a.encerradoPor || '—' }}</td>
            <td>
              <span class="etiqueta">{{ a.etiqueta }}</span>
            </td>
            <td>
              <span class="situacao" :class="{ andamento: a.emAndamento }">
                <img :src="a.emAndamento ? pontoAndamento : pontoEncerrado" alt="" />
                {{ a.emAndamento ? 'Em andamento' : 'Encerrado' }}
              </span>
            </td>
            <td class="direita">
              <RouterLink
                :to="{ name: a.emAndamento ? 'atendimento' : 'atendimento-historico' }"
                class="abrir"
              >
                {{ a.emAndamento ? 'Abrir no Atendimento' : 'Ver conversa' }}
                <img :src="seta17" alt="" />
              </RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="vazio">Nenhum atendimento registrado para este associado.</p>
    </section>
    <AvisoCaixa v-if="visao === 'atendimentos'" tom="info" suave class="aviso">
      Conversas encerradas abrem em modo somente leitura; a conversa em andamento abre no módulo
      Atendimento.
    </AvisoCaixa>
  </div>
</template>

<style scoped>
/* Conteúdo — Histórico (AD-05): 16 px entre as visões, o compositor e o cartão. */
.aba-historico {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.visoes {
  display: flex;
  gap: 8px;
  align-items: center;
}

.espaco {
  flex: 1 0 0;
}

.nota-registros {
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.compositor {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
}

.compositor.externo,
.compositor:focus-within {
  border-color: var(--cor-destaque);
}

.destino {
  display: flex;
  gap: 8px;
  margin: 0;
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
}

.destino span {
  color: var(--cor-texto-2);
  font-weight: 500;
}

textarea {
  min-height: 18px;
  padding: 0;
  border: none;
  outline: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
  line-height: normal;
  resize: vertical;
}

textarea::placeholder {
  color: var(--cor-texto-3);
}

.anexo-escolhido {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: 0;
  color: var(--cor-texto);
  font-size: 12px;
}

.anexo-escolhido button {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-erro);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.barra {
  display: flex;
  gap: 10px;
  align-items: center;
  padding-top: 6px;
}

.modos {
  display: flex;
  overflow: hidden;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.modos button {
  display: flex;
  padding: 7px 10px;
  border: none;
  background: var(--cor-superficie);
  cursor: pointer;
}

.modos button.ativo {
  background: var(--cor-destaque-suave);
}

.modos img,
.icone img {
  display: block;
}

.icone {
  display: flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.icone:disabled,
.icone.desabilitado {
  cursor: not-allowed;
}

.icone.desabilitado img {
  opacity: 0.4;
}

.erro-nota {
  margin: 0;
  color: var(--cor-erro);
  font-size: 12px;
}

.cartao-aba {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.linha-do-tempo {
  gap: 4px;
}

.titulo {
  display: flex;
  align-items: center;
  padding-bottom: 8px;
  line-height: normal;
}

.atendimentos-titulo {
  padding-bottom: 0;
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

.filtros {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding-bottom: 8px;
}

.filtros button {
  padding: 5px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 18px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
  cursor: pointer;
}

.filtros button[aria-pressed='true'] {
  border-color: var(--cor-destaque-forte);
  background: var(--cor-destaque-forte);
  color: var(--cor-texto-sobre-destaque);
}

.eventos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.evento {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 10px 0;
}

.marcador {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--cor-superficie-2);
}

.marcador img {
  display: block;
}

.conteudo {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  min-width: 0;
}

.conteudo.com-cartao {
  gap: 6px;
}

.linha {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  line-height: normal;
}

.linha p {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
}

time {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}

.cartao-nota,
.cartao-mensagem {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: flex-start;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  line-height: normal;
}

.cartao-nota {
  background: var(--cor-info-suave);
}

.cartao-mensagem {
  background: var(--cor-superficie);
}

.cartao-nota p,
.cartao-mensagem p {
  margin: 0;
  color: var(--cor-texto);
  font-size: 13px;
}

.anexo {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 4px 10px 4px 8px;
  border-radius: 6px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font-size: 12px;
}

.anexo img,
.rodape-mensagem img {
  display: block;
}

.rodape-mensagem {
  display: flex;
  gap: 10px;
  align-items: center;
  align-self: stretch;
  padding-top: 4px;
  border-top: 1px solid var(--cor-borda);
  font-size: 12px;
  font-weight: 500;
}

.rodape-mensagem a {
  color: var(--cor-destaque);
  text-decoration: none;
}

.enviado {
  color: var(--cor-texto-2);
}

.carregar {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

.carregar button {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

th {
  padding: 9px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

th:first-child,
td:first-child {
  padding-left: 12px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  padding-right: 12px;
  border-radius: 0 6px 6px 0;
}

td {
  padding: 12px 0;
  color: var(--cor-texto);
  white-space: nowrap;
}

td:last-child {
  padding-right: 12px;
}

tbody tr:not(:last-child) td {
  border-bottom: 1px solid var(--cor-borda);
}

.forte {
  font-weight: 600;
}

.direita {
  text-align: right;
}

.etiqueta {
  padding: 3px 10px;
  border-radius: 12px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 12px;
  font-weight: 500;
}

.situacao {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  color: var(--cor-texto-2);
  font-weight: 500;
}

.situacao.andamento {
  color: var(--cor-info);
}

.situacao img,
.abrir img {
  display: block;
}

.abrir {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  color: var(--cor-destaque);
  font-weight: 600;
  text-decoration: none;
}

/* Aviso de AD-12: o informativo sem borda com texto de 13 px. */
.aviso :deep(p) {
  font-size: 13px;
}
</style>
