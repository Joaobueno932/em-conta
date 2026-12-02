<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, nextTick, ref, toRef, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import DialogoConfirmacao from '@/shared/components/DialogoConfirmacao.vue'
import iconeMicrofone from '@/shared/assets/figma/microfone-24-texto.svg'
import iconeSorriso from '@/shared/assets/figma/sorriso-24-texto.svg'
import IconeTraco from '@/shared/components/IconeTraco.vue'

import {
  ACEITOS,
  assumir,
  formatarData,
  type CategoriaAnexo,
  chavesAtendimento,
  enviarAnexo,
  formatarTamanho,
  formatoDoAnexo,
  TAMANHO_MAXIMO_LEGENDA,
  validarArquivo,
  encerrar,
  iniciais,
  INTERVALO_MS,
  INTERVALO_SEGURANCA_MS,
  type Item,
  comecaDia,
  nomeContato,
  rotuloDia,
  obterDetalhe,
  telefoneContato,
  indicarDigitando,
  registrarNota,
  INTERVALO_DIGITANDO_MS,
  responder,
  responsaveis,
  transferir,
} from './atendimento-api'
import ItemLinhaDoTempo from './ItemLinhaDoTempo.vue'
import type { RespostaRapida } from './respostas-rapidas-api'
import SeletorRespostasRapidas from './SeletorRespostasRapidas.vue'
import { useLinhaDoTempo } from './use-linha-do-tempo'
import { usePresenca } from './use-presenca'

/**
 * Conversa (AT-02/AT-04/AT-05): linha do tempo, assumir, responder, transferir e encerrar. Só o
 * responsável responde; o servidor confere tudo de novo (permissão, responsável, janela de 24 h).
 */
const props = defineProps<{ id: number; painelAberto?: boolean }>()
const emit = defineEmits<{ alternarPainel: [] }>()

const http = useHttpClient()
const queryClient = useQueryClient()
const { data: usuario } = useSessao()
const presenca = usePresenca()

// Cada aviso de mudança da conversa relê a linha do tempo e também o detalhe (responsável, situação,
// janela); a consulta periódica do detalhe acompanha o intervalo da linha.
const linha = useLinhaDoTempo(toRef(props, 'id'), false, true, () => void detalhe.refetch())
const recente = linha.recente
const detalhe = useQuery({
  queryKey: computed(() => chavesAtendimento.detalhe(props.id)),
  queryFn: () => obterDetalhe(http, props.id),
  refetchInterval: computed(() =>
    linha.eventosConectados.value ? INTERVALO_SEGURANCA_MS : INTERVALO_MS,
  ),
})

const resumo = computed(() => detalhe.data.value?.resumo)
// AT-02/AT-05: "Setor · Aguardando desde …" ou "Setor · Responsável: …" (o protocolo fica no painel).
const linhaMeta = computed(() => {
  const r = resumo.value
  if (!r) return ''
  const situacao =
    r.situacao === 'AGUARDANDO'
      ? `Aguardando desde ${formatarData(r.iniciadoEm)}`
      : r.situacao === 'EM_ATENDIMENTO'
        ? `Responsável: ${r.responsavel?.nome ?? '—'}`
        : `Encerrado em ${formatarData(r.encerradoEm ?? r.ultimaMensagemEm ?? r.iniciadoEm)}`
  return [r.setor?.nome, situacao].filter(Boolean).join(' · ')
})
const souResponsavel = computed(
  () => !!resumo.value?.responsavel && resumo.value.responsavel.id === usuario.value?.id,
)
const janelaAberta = computed(() => {
  const ate = detalhe.data.value?.janelaAbertaAte
  // Aberta até o instante exato do limite, inclusive (mesma regra do servidor).
  return !!ate && Date.now() <= new Date(ate).getTime()
})
const pode = (p: string) => temPermissao(usuario.value, p)

async function atualizar() {
  await queryClient.invalidateQueries({ queryKey: chavesAtendimento.todos })
}

const erroAcao = ref<unknown>(null)
const conflito = computed(() =>
  ['CONFLITO_CONCORRENTE', 'ATENDIMENTO_JA_ASSUMIDO', 'ATENDIMENTO_ENCERRADO'].includes(
    codigoDoErro(erroAcao.value) ?? '',
  ),
)

const assumirMut = useMutation({
  mutationFn: () => assumir(http, props.id),
  onMutate: () => (erroAcao.value = null),
  onError: (e) => (erroAcao.value = e),
  onSettled: atualizar,
})

const encerrarMut = useMutation({
  mutationFn: () => encerrar(http, props.id, detalhe.data.value!.versao),
  onMutate: () => (erroAcao.value = null),
  onError: (e) => (erroAcao.value = e),
  onSettled: atualizar,
})

const confirmandoEncerramento = ref(false)
function confirmarEncerramento() {
  confirmandoEncerramento.value = true
}
function encerrarConfirmado() {
  confirmandoEncerramento.value = false
  encerrarMut.mutate()
}

// Transferência direta, com motivo opcional; sem destino devolve à fila.
const transferindo = ref(false)
const destino = ref<number | ''>('')
const motivoTransferencia = ref('')
const listaResponsaveis = useQuery({
  queryKey: chavesAtendimento.responsaveis,
  queryFn: () => responsaveis(http),
  enabled: transferindo,
})
const outrosResponsaveis = computed(
  () => listaResponsaveis.data.value?.filter((u) => u.id !== usuario.value?.id) ?? [],
)
const transferirMut = useMutation({
  mutationFn: () =>
    transferir(http, props.id, {
      versao: detalhe.data.value!.versao,
      destinoId: destino.value === '' ? undefined : destino.value,
      motivo: motivoTransferencia.value.trim() || undefined,
    }),
  onMutate: () => (erroAcao.value = null),
  onError: (e) => (erroAcao.value = e),
  onSuccess: () => {
    transferindo.value = false
    destino.value = ''
    motivoTransferencia.value = ''
  },
  onSettled: atualizar,
})

// Envio local (balão com relógio na hora do envio): a chave de idempotência é a identidade da operação.
// O balão some quando a linha do tempo traz o registro do servidor com a mesma chave (só o autor a
// recebe) ou com o id devolvido pelo envio; os dois nunca aparecem juntos. Falha sem registro remove o
// balão (o texto ou o arquivo continuam no compositor para tentar de novo, com a mesma chave).
interface EnvioLocal {
  chave: string
  atendimento: number
  mensagemId?: number
  item: Item
}
const locais = ref<EnvioLocal[]>([])
let sequenciaLocal = 0
function adicionarLocal(
  chave: string,
  dados: { texto?: string; arquivo?: { arquivo: File; mime: string } },
) {
  if (locais.value.some((l) => l.chave === chave)) return
  const agora = new Date().toISOString()
  const id = -++sequenciaLocal
  const anexo = dados.arquivo && validarArquivo(dados.arquivo.arquivo)
  locais.value = [
    ...locais.value,
    {
      chave,
      atendimento: props.id,
      item: {
        tipo: 'MENSAGEM',
        id,
        cursor: '',
        ocorridoEm: agora,
        atendimentoId: props.id,
        direcao: 'SAIDA',
        tipoMensagem: anexo?.categoria ?? 'TEXTO',
        texto: dados.texto,
        situacao: 'PENDENTE',
        autor: usuario.value ? { id: usuario.value.id, nome: usuario.value.nome } : undefined,
        atualizadoEm: agora,
        anexo: dados.arquivo
          ? {
              id,
              categoria: anexo?.categoria ?? 'DOCUMENTO',
              mimeType: dados.arquivo.mime,
              nome: dados.arquivo.arquivo.name,
              tamanho: dados.arquivo.arquivo.size,
              situacao: 'RECEBENDO',
            }
          : undefined,
      },
    },
  ]
}
function confirmarLocal(chave: string, mensagemId: number) {
  locais.value = locais.value.map((l) => (l.chave === chave ? { ...l, mensagemId } : l))
}
function removerLocal(chave: string) {
  locais.value = locais.value.filter((l) => l.chave !== chave)
}
const conciliado = (l: EnvioLocal) =>
  linha.itens.value.some(
    (i) =>
      i.tipo === 'MENSAGEM' &&
      ((l.mensagemId !== undefined && i.id === l.mensagemId) || i.chaveIdempotencia === l.chave),
  )
// O registro chegou: o balão local sai da lista (não volta se a página recente mudar depois).
watch(
  () => linha.itens.value,
  () => {
    if (locais.value.some(conciliado)) locais.value = locais.value.filter((l) => !conciliado(l))
  },
)
const itensExibidos = computed(() => [
  ...linha.itens.value,
  ...locais.value.filter((l) => l.atendimento === props.id && !conciliado(l)).map((l) => l.item),
])
const chaveItem = (item: Item) => (item.id < 0 ? `local-${item.id}` : `${item.tipo}-${item.id}`)

// Resposta: a chave de idempotência identifica a operação (este atendimento + este texto, já sem
// espaços nas pontas, que é o que o servidor compara). Repetir um texto cujo envio não teve resposta
// reutiliza a chave daquela tentativa e não duplica a mensagem; texto editado é outra operação, com
// outra chave.
const texto = ref('')
const tentativas = new Map<string, string>()
const operacao = (id: number, conteudo: string) => JSON.stringify([id, conteudo])
function chaveDa(id: number, conteudo: string) {
  let chave = tentativas.get(operacao(id, conteudo))
  if (!chave) {
    chave = crypto.randomUUID()
    tentativas.set(operacao(id, conteudo), chave)
  }
  return chave
}
const responderMut = useMutation({
  mutationFn: (conteudo: string) =>
    responder(http, props.id, conteudo, chaveDa(props.id, conteudo)),
  onMutate: (conteudo) => {
    adicionarLocal(chaveDa(props.id, conteudo), { texto: conteudo })
    texto.value = ''
  },
  onSuccess: (resposta, conteudo) => {
    ultimoDigitando = 0
    confirmarLocal(chaveDa(props.id, conteudo), resposta.mensagemId)
    tentativas.delete(operacao(props.id, conteudo))
  },
  onError: (_, conteudo) => {
    // Nada foi registrado: o balão sai e o texto volta ao campo para tentar de novo (mesma chave).
    removerLocal(chaveDa(props.id, conteudo))
    if (!texto.value) texto.value = conteudo
  },
  onSettled: atualizar,
})
// Editar o texto que falhou tira o aviso de erro (o texto devolvido ao campo pela falha, não).
watch(texto, (atual) => {
  if (
    !responderMut.isPending.value &&
    responderMut.isError.value &&
    atual !== responderMut.variables.value
  )
    responderMut.reset()
})
// Anexo: validação antecipada (tipo, extensão, tamanho); o servidor confere tudo de novo, inclusive o
// conteúdo. A chave identifica a operação (atendimento + arquivo + legenda): repetir após falha de rede
// reutiliza a chave; trocar o arquivo ou a legenda é outra operação.
const arquivo = ref<{ arquivo: File; categoria: CategoriaAnexo; mime: string } | null>(null)
const erroArquivo = ref('')
const seletor = ref<HTMLInputElement | null>(null)
function selecionarArquivo(evento: Event) {
  const entrada = evento.target as HTMLInputElement
  const escolhido = entrada.files?.[0]
  entrada.value = ''
  if (!escolhido) return
  const resultado = validarArquivo(escolhido)
  if (resultado.erro !== undefined) {
    erroArquivo.value = resultado.erro
    arquivo.value = null
    return
  }
  erroArquivo.value = ''
  arquivo.value = { arquivo: escolhido, categoria: resultado.categoria, mime: resultado.mime }
  anexoMut.reset()
}
function removerArquivo() {
  arquivo.value = null
  erroArquivo.value = ''
  anexoMut.reset()
}
const aceitaLegenda = computed(() => arquivo.value?.categoria !== 'AUDIO')
const anexoMut = useMutation({
  mutationFn: (dados: { arquivo: File; mime: string; legenda: string }) =>
    enviarAnexo(
      http,
      props.id,
      dados.arquivo,
      dados.legenda,
      chaveDa(props.id, operacaoArquivo(dados.arquivo, dados.legenda)),
      dados.mime,
    ),
  onMutate: (dados) =>
    adicionarLocal(chaveDa(props.id, operacaoArquivo(dados.arquivo, dados.legenda)), {
      texto: dados.legenda || undefined,
      arquivo: dados,
    }),
  onSuccess: (resposta, dados) => {
    const chave = chaveDa(props.id, operacaoArquivo(dados.arquivo, dados.legenda))
    confirmarLocal(chave, resposta.mensagemId)
    tentativas.delete(operacao(props.id, operacaoArquivo(dados.arquivo, dados.legenda)))
    arquivo.value = null
    texto.value = ''
  },
  onError: (_, dados) =>
    removerLocal(chaveDa(props.id, operacaoArquivo(dados.arquivo, dados.legenda))),
  onSettled: atualizar,
})
const operacaoArquivo = (f: File, legenda: string) =>
  `arquivo:${f.name}:${f.size}:${f.lastModified}:${legenda}`

function enviar() {
  if (arquivo.value) {
    const legenda = aceitaLegenda.value ? texto.value.trim() : ''
    if (anexoMut.isPending.value || legenda.length > TAMANHO_MAXIMO_LEGENDA) return
    anexoMut.mutate({ arquivo: arquivo.value.arquivo, mime: arquivo.value.mime, legenda })
    return
  }
  const conteudo = texto.value.trim()
  if (!conteudo || responderMut.isPending.value) return
  responderMut.mutate(conteudo)
}
const enviando = computed(() => responderMut.isPending.value || anexoMut.isPending.value)

// Abas do compositor (AT-04): Mensagem (vai ao cliente) e Nota interna (só a equipe vê; o servidor a
// guarda fora da fila de envio). Só o responsável atual vê as abas ({@link podeNota}). Cada aba tem o próprio rascunho; a chave identifica a operação como nas
// respostas, então repetir uma nota sem resposta do servidor não a duplica.
const modo = ref<'mensagem' | 'nota'>('mensagem')
const textoNota = ref('')
const notaMut = useMutation({
  mutationFn: (conteudo: string) =>
    registrarNota(http, props.id, conteudo, chaveDa(props.id, `nota:${conteudo}`)),
  onSuccess: (_, conteudo) => {
    textoNota.value = ''
    tentativas.delete(operacao(props.id, `nota:${conteudo}`))
  },
  onSettled: atualizar,
})
function salvarNota() {
  const conteudo = textoNota.value.trim()
  if (!conteudo || notaMut.isPending.value) return
  notaMut.mutate(conteudo)
}

// Respostas rápidas (AT-07): pelo botão ou digitando "/" no início de uma palavra. Escolher só preenche
// o campo para revisão; o envio continua o mesmo (mesma chave de idempotência por texto). Com rascunho,
// pergunta se substitui ou insere no cursor; nunca passa do limite do campo sem avisar.
const TAMANHO_MAXIMO_MENSAGEM = 4096
const campoTexto = ref<HTMLTextAreaElement | null>(null)

// Sem alça de redimensionar (como no AT-04): o campo cresce com o texto até o máximo do CSS e volta a
// uma linha quando o texto é enviado ou substituído por código (respostas rápidas, limpeza).
function ajustarAltura() {
  const el = campoTexto.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${el.scrollHeight + el.offsetHeight - el.clientHeight}px`
}
watch(texto, ajustarAltura, { flush: 'post' })

// Emojis do botão do composer: entram no cursor e o foco volta ao campo.
const EMOJIS = ['😀', '😊', '😉', '🙂', '😅', '😢', '👍', '👏', '🙏', '🤝', '🎉', '✅', '⚡', '💚']
const emojisAbertos = ref(false)
async function inserirEmoji(emoji: string) {
  const el = campoTexto.value
  const inicio = el?.selectionStart ?? texto.value.length
  const fim = el?.selectionEnd ?? inicio
  texto.value = texto.value.slice(0, inicio) + emoji + texto.value.slice(fim)
  emojisAbertos.value = false
  await nextTick()
  el?.focus()
  el?.setSelectionRange(inicio + emoji.length, inicio + emoji.length)
}

const seletorRespostas = ref<InstanceType<typeof SeletorRespostasRapidas> | null>(null)
const podeRespostas = computed(() => pode('respostas-rapidas:consultar'))
const respostasIndisponiveis = computed(
  () => !!motivoComposer.value || enviando.value || !!arquivo.value,
)
/** Seletor aberto; `barra` é o termo depois de "/" quando aberto pela digitação. */
const respostas = ref<{ inicio: number; fim: number; barra?: string } | null>(null)
const escolha = ref<{ resposta: RespostaRapida; inicio: number; fim: number } | null>(null)
const erroResposta = ref('')
const pelaBarra = computed(() => respostas.value?.barra !== undefined)

function abrirRespostas() {
  if (respostasIndisponiveis.value) return
  const el = campoTexto.value
  const inicio = el?.selectionStart ?? texto.value.length
  respostas.value = { inicio, fim: el?.selectionEnd ?? inicio }
  erroResposta.value = ''
}
async function focarCampo(cursor?: number) {
  await nextTick()
  const el = campoTexto.value
  if (!el) return
  el.focus()
  if (cursor !== undefined) el.setSelectionRange(cursor, cursor)
}
function fecharRespostas() {
  respostas.value = null
  void focarCampo()
}
// "/" só abre no início do campo ou depois de espaço/quebra de linha, e só com caracteres de atalho
// até o cursor: links (https://…) e barras no meio de palavras não abrem nada.
function verificarBarra() {
  const el = campoTexto.value
  if (!el || !podeRespostas.value || respostasIndisponiveis.value) return
  if (respostas.value && !pelaBarra.value) return
  const cursor = el.selectionStart
  const achado =
    cursor === el.selectionEnd
      ? /(^|\s)\/([a-z0-9-]{0,30})$/i.exec(texto.value.slice(0, cursor))
      : null
  if (!achado) {
    fecharBarra()
    return
  }
  const termo = achado[2] ?? ''
  respostas.value = { inicio: cursor - termo.length - 1, fim: cursor, barra: termo }
  erroResposta.value = ''
}
function fecharBarra() {
  if (pelaBarra.value) respostas.value = null
}

// "Digitando…" para o contato: só com texto digitado de fato no campo (não ao preencher por código nem
// com anexo), por quem pode responder agora, no máximo um pedido por intervalo; enviar libera o próximo
// (o indicador some com a resposta). Falha não aparece: é só um indicador.
let ultimoDigitando = 0
function aoDigitar() {
  verificarBarra()
  // Começou a responder numa conversa que pode atender: no automático, a presença vira Disponível.
  if (!motivoComposer.value && texto.value.trim()) void presenca.atividade(props.id)
  if (motivoComposer.value || arquivo.value || !texto.value.trim()) return
  const agora = Date.now()
  if (agora - ultimoDigitando < INTERVALO_DIGITANDO_MS) return
  ultimoDigitando = agora
  indicarDigitando(http, props.id).catch(() => {})
}
watch(
  () => props.id,
  () => (ultimoDigitando = 0),
)
function teclarNoCampo(evento: KeyboardEvent) {
  if (pelaBarra.value && seletorRespostas.value?.teclar(evento)) {
    evento.preventDefault()
    return
  }
  const modificador = evento.shiftKey || evento.ctrlKey || evento.altKey || evento.metaKey
  if (evento.key === 'Enter' && !modificador && !evento.isComposing) {
    evento.preventDefault()
    enviar()
  }
}

function escolherResposta(resposta: RespostaRapida) {
  const aberto = respostas.value
  if (!aberto) return
  respostas.value = null
  const resto = texto.value.slice(0, aberto.inicio) + texto.value.slice(aberto.fim)
  if (resto.trim()) {
    escolha.value = { resposta, inicio: aberto.inicio, fim: aberto.fim }
    return
  }
  aplicarResposta(resposta.conteudo, resposta.conteudo.length)
}
function decidir(modo: 'substituir' | 'inserir') {
  const e = escolha.value
  if (!e) return
  const conteudo = e.resposta.conteudo
  if (modo === 'substituir') aplicarResposta(conteudo, conteudo.length)
  else
    aplicarResposta(
      texto.value.slice(0, e.inicio) + conteudo + texto.value.slice(e.fim),
      e.inicio + conteudo.length,
    )
}
function cancelarEscolha() {
  escolha.value = null
  void focarCampo()
}
function aplicarResposta(novo: string, cursor: number) {
  escolha.value = null
  if (novo.length > TAMANHO_MAXIMO_MENSAGEM) {
    erroResposta.value = `Com esta resposta a mensagem ficaria com ${novo.length} caracteres (máximo ${TAMANHO_MAXIMO_MENSAGEM}). Nada foi inserido; encurte o rascunho ou substitua o texto.`
    void focarCampo()
    return
  }
  erroResposta.value = ''
  texto.value = novo
  void focarCampo(cursor)
}
watch(arquivo, (a) => {
  if (a) {
    respostas.value = null
    escolha.value = null
  }
})

// "Ver na conversa" (área Mídia): carrega o contexto da mensagem se preciso, rola até ela, foca e
// destaca por alguns segundos.
const avisoMensagem = ref('')
const destacada = ref<number | null>(null)
async function irParaMensagem(mensagemId: number, cursor: string) {
  avisoMensagem.value = 'Localizando a mensagem…'
  try {
    const carregada = await linha.carregarAte(cursor, mensagemId)
    if (!carregada) {
      avisoMensagem.value = 'Esta mensagem não está disponível nesta conversa.'
      return
    }
  } catch (erro) {
    avisoMensagem.value = `Não foi possível abrir a mensagem. ${describeApiError(erro)}`
    return
  }
  await nextTick()
  const alvo = rolagem.value?.querySelector<HTMLElement>(`#mensagem-${mensagemId}`)
  if (!alvo) {
    avisoMensagem.value = 'Esta mensagem não está disponível nesta conversa.'
    return
  }
  avisoMensagem.value = ''
  alvo.scrollIntoView({ block: 'center' })
  alvo.focus({ preventScroll: true })
  destacada.value = mensagemId
  window.setTimeout(() => {
    if (destacada.value === mensagemId) destacada.value = null
  }, 3000)
}

/** Devolve o foco ao botão que reabre o painel do associado (ao fechar o painel pelo X). */
function focarBotaoPainel() {
  botaoPainel.value?.focus()
}
defineExpose({ irParaMensagem, focarBotaoPainel })

// Nota interna: a regra das ações na conversa (só o responsável atual, em atendimento, com permissão de
// responder), sem a janela de 24 h nem o canal, porque nada vai ao cliente. O servidor confere de novo.
const podeNota = computed(
  () =>
    resumo.value?.situacao === 'EM_ATENDIMENTO' &&
    souResponsavel.value &&
    pode('atendimento:responder'),
)

const motivoComposer = computed(() => {
  if (!detalhe.data.value) return ''
  if (!detalhe.data.value.canalConfigurado)
    return 'Canal não configurado. Não é possível enviar mensagens.'
  if (resumo.value?.situacao === 'ENCERRADO') return 'Atendimento encerrado.'
  if (!souResponsavel.value)
    return resumo.value?.responsavel
      ? 'Este atendimento está com outra pessoa: só quem é responsável responde.'
      : 'Assuma o atendimento para responder esta conversa.'
  if (!janelaAberta.value)
    return 'Janela de 24 horas encerrada: o contato precisa enviar uma nova mensagem.'
  if (!pode('atendimento:responder')) return 'Você não tem permissão para responder.'
  return ''
})

const botaoPainel = ref<HTMLButtonElement | null>(null)

// Separador de dia (AT-04: "Hoje, 13 de outubro") antes do primeiro item de cada dia.
const novoDia = (indice: number) => comecaDia(itensExibidos.value, indice)
const rolagem = ref<HTMLElement | null>(null)
const perto = (el: HTMLElement) => el.scrollHeight - el.scrollTop - el.clientHeight < 80

// Item novo no fim: desce só se a pessoa já estava no fim (não tira quem está lendo mensagens antigas).
watch(
  () => {
    const ultimo = itensExibidos.value[itensExibidos.value.length - 1]
    return ultimo && (ultimo.cursor || chaveItem(ultimo))
  },
  async (novo, antigo) => {
    const el = rolagem.value
    const descer = !antigo || !el || perto(el)
    await nextTick()
    if (descer && rolagem.value) rolagem.value.scrollTop = rolagem.value.scrollHeight
  },
  { flush: 'pre' },
)

// Conteúdo anterior entra acima: mantém o mesmo trecho visível.
async function carregarAnteriores() {
  const el = rolagem.value
  const doFim = el ? el.scrollHeight - el.scrollTop : 0
  await linha.carregarAnteriores()
  await nextTick()
  if (el) el.scrollTop = el.scrollHeight - doFim
}
</script>

<template>
  <section class="conversa cartao" aria-labelledby="titulo-conversa">
    <DialogoConfirmacao
      :aberto="confirmandoEncerramento"
      titulo="Encerrar atendimento?"
      confirmar="Encerrar atendimento"
      @confirmar="encerrarConfirmado"
      @cancelar="confirmandoEncerramento = false"
    >
      <p>A conversa fica somente leitura. Uma nova mensagem do contato abre outro atendimento.</p>
    </DialogoConfirmacao>
    <div v-if="detalhe.isPending.value" class="estado-conversa" role="status">
      Carregando conversa…
    </div>
    <div v-else-if="detalhe.isError.value" class="estado-conversa">
      <AlertaMensagem tipo="erro">{{ describeApiError(detalhe.error.value) }}</AlertaMensagem>
      <button type="button" class="secundario" @click="detalhe.refetch()">Tentar de novo</button>
    </div>
    <template v-else-if="resumo">
      <header class="topo">
        <!-- AT-03/AT-07: sem ícone para o painel; o avatar abre e fecha os dados do associado. -->
        <button
          ref="botaoPainel"
          type="button"
          class="avatar"
          aria-label="Dados do associado"
          title="Dados do associado"
          :aria-expanded="painelAberto"
          aria-controls="painel-associado"
          @click="emit('alternarPainel')"
        >
          {{ iniciais(resumo.associado?.nome ?? nomeContato(resumo)) }}
        </button>
        <div class="identificacao">
          <h2 id="titulo-conversa" class="com-icone">
            <IconeTraco nome="pessoa" :tamanho="18" />
            <RouterLink
              v-if="resumo.associado"
              class="nome-conversa"
              :to="{ name: 'associado', params: { id: resumo.associado.id } }"
              :title="resumo.associado.nome"
              >{{ resumo.associado.nome }}</RouterLink
            >
            <span v-else class="nome-conversa" :title="nomeContato(resumo)">{{
              nomeContato(resumo)
            }}</span>
          </h2>
          <p class="telefone com-icone">
            <IconeTraco nome="telefone" :tamanho="17" />
            {{ telefoneContato(resumo.contatoNumero) }}
          </p>
        </div>
        <div class="acoes">
          <button
            v-if="resumo.situacao === 'AGUARDANDO' && pode('atendimento:assumir')"
            type="button"
            class="com-icone assumir"
            :disabled="assumirMut.isPending.value"
            @click="assumirMut.mutate()"
          >
            <IconeTraco nome="concluir" :tamanho="22" />
            Assumir atendimento
          </button>
          <template v-if="resumo.situacao === 'EM_ATENDIMENTO' && souResponsavel">
            <button
              v-if="pode('atendimento:transferir')"
              type="button"
              class="secundario com-icone"
              :aria-expanded="transferindo"
              @click="transferindo = !transferindo"
            >
              <IconeTraco nome="transferir" />
              Transferir
            </button>
            <button
              v-if="pode('atendimento:encerrar')"
              type="button"
              class="secundario com-icone"
              :disabled="encerrarMut.isPending.value"
              @click="confirmarEncerramento"
            >
              <IconeTraco nome="concluir" />
              Encerrar
            </button>
          </template>
          <RouterLink
            class="botao-icone"
            :to="{ name: 'atendimento-historico', query: { busca: resumo.contatoNumero } }"
            aria-label="Histórico do contato"
            title="Histórico do contato"
          >
            <IconeTraco nome="historico" />
          </RouterLink>
        </div>
        <p class="meta">{{ linhaMeta }}</p>
      </header>

      <AlertaMensagem v-if="conflito" tipo="aviso" class="faixa">
        O atendimento foi alterado por outra pessoa e a tela foi atualizada.
      </AlertaMensagem>
      <AlertaMensagem v-else-if="erroAcao" tipo="erro" class="faixa">{{
        describeApiError(erroAcao)
      }}</AlertaMensagem>

      <form v-if="transferindo" class="transferencia" @submit.prevent="transferirMut.mutate()">
        <div class="campo">
          <label for="destino">Transferir para</label>
          <select id="destino" v-model="destino">
            <option value="">Devolver à fila</option>
            <option v-for="u in outrosResponsaveis" :key="u.id" :value="u.id">{{ u.nome }}</option>
          </select>
        </div>
        <div class="campo">
          <label for="motivo-transferencia">Motivo (opcional)</label>
          <input id="motivo-transferencia" v-model="motivoTransferencia" maxlength="500" />
        </div>
        <div class="acoes">
          <button type="submit" :disabled="transferirMut.isPending.value">
            Confirmar transferência
          </button>
          <button type="button" class="secundario" @click="transferindo = false">Cancelar</button>
        </div>
      </form>

      <div ref="rolagem" class="linha" aria-live="polite" aria-label="Mensagens">
        <p v-if="recente.isPending.value" role="status">Carregando mensagens…</p>
        <AlertaMensagem v-else-if="recente.isError.value" tipo="erro">
          {{ describeApiError(recente.error.value) }}
        </AlertaMensagem>
        <template v-else>
          <div class="anteriores">
            <p v-if="linha.carregandoAnteriores.value" role="status">
              Carregando mensagens anteriores…
            </p>
            <template v-else-if="linha.erroAnteriores.value">
              <AlertaMensagem tipo="erro">
                Não foi possível carregar as mensagens anteriores.
                {{ describeApiError(linha.erroAnteriores.value) }}
              </AlertaMensagem>
              <button type="button" class="secundario" @click="carregarAnteriores">
                Tentar de novo
              </button>
            </template>
            <button
              v-else-if="linha.temAnteriores.value"
              type="button"
              class="secundario"
              @click="carregarAnteriores"
            >
              Carregar mensagens anteriores
            </button>
            <p v-else class="visualmente-oculto">Início do histórico</p>
          </div>
          <template v-for="(item, indice) in itensExibidos" :key="chaveItem(item)">
            <p v-if="novoDia(indice)" class="dia">{{ rotuloDia(item.ocorridoEm) }}</p>
            <ItemLinhaDoTempo
              :item="item"
              :atendimento="id"
              :destacada="destacada === item.id"
              :pode-tentar-de-novo="
                item.direcao === 'ENTRADA' &&
                souResponsavel &&
                resumo.situacao === 'EM_ATENDIMENTO' &&
                pode('atendimento:responder')
              "
            />
          </template>
        </template>
      </div>

      <div v-if="linha.erroLacuna.value" class="lacuna faixa">
        <AlertaMensagem tipo="erro">
          Algumas mensagens recentes ainda não foram carregadas.
          {{ describeApiError(linha.erroLacuna.value) }}
        </AlertaMensagem>
        <button
          type="button"
          class="secundario"
          :disabled="linha.recuperandoLacunas.value"
          @click="linha.recuperarLacunas()"
        >
          Tentar de novo
        </button>
      </div>
      <p v-else-if="linha.lacunaPendente.value" class="ajuda faixa" role="status">
        Carregando mensagens recentes…
      </p>
      <p v-if="avisoMensagem" class="ajuda faixa" role="status">{{ avisoMensagem }}</p>

      <!-- AT-03: sem poder responder nem anotar, a faixa explica o motivo no lugar do compositor. -->
      <p v-if="motivoComposer && !podeNota" class="aviso-compositor" role="status">
        <IconeTraco nome="informacao" :tamanho="22" />
        {{ motivoComposer }}
      </p>
      <div v-else class="area-resposta">
        <div class="abas" role="tablist" aria-label="O que registrar">
          <button
            id="aba-mensagem"
            type="button"
            role="tab"
            class="aba"
            :aria-selected="modo === 'mensagem'"
            aria-controls="painel-mensagem"
            @click="modo = 'mensagem'"
          >
            Mensagem
          </button>
          <button
            id="aba-nota"
            type="button"
            role="tab"
            class="aba"
            :aria-selected="modo === 'nota'"
            aria-controls="painel-nota"
            @click="modo = 'nota'"
          >
            Nota interna
          </button>
        </div>
        <form
          v-if="modo === 'nota'"
          id="painel-nota"
          role="tabpanel"
          aria-label="Nota para a equipe"
          class="composer composer--nota"
          @submit.prevent="salvarNota"
        >
          <label for="nota" class="visualmente-oculto">Nota interna</label>
          <textarea
            id="nota"
            v-model="textoNota"
            rows="2"
            maxlength="4096"
            placeholder="Escreva uma nota para a equipe…"
            aria-describedby="nota-ajuda"
            @keydown.enter.exact.prevent="salvarNota"
          ></textarea>
          <div class="ferramentas">
            <span id="nota-ajuda" class="ajuda com-icone">
              <IconeTraco nome="informacao" :tamanho="16" />
              Só a equipe vê. Nada é enviado ao cliente.
            </span>
            <span class="espaco"></span>
            <button
              type="submit"
              class="botao-icone enviar"
              :aria-label="notaMut.isPending.value ? 'Salvando nota…' : 'Salvar nota'"
              :title="notaMut.isPending.value ? 'Salvando nota…' : 'Salvar nota'"
              :disabled="!textoNota.trim() || notaMut.isPending.value"
            >
              <IconeTraco nome="enviar" :tamanho="26" />
            </button>
          </div>
          <AlertaMensagem v-if="notaMut.isError.value" tipo="erro">
            {{ describeApiError(notaMut.error.value) }} A nota foi mantida; tentar de novo não a
            duplica.
          </AlertaMensagem>
        </form>
        <div
          v-show="modo === 'mensagem'"
          id="painel-mensagem"
          role="tabpanel"
          aria-label="Resposta ao cliente"
        >
          <!-- Responsável sem como responder agora (janela, canal): o motivo aqui; a nota continua. -->
          <p v-if="motivoComposer" class="aviso-compositor aviso-compositor--aba" role="status">
            <IconeTraco nome="informacao" :tamanho="22" />
            {{ motivoComposer }}
          </p>
          <template v-else>
            <div v-if="arquivo" class="selecionado" role="group" aria-label="Arquivo selecionado">
              <span class="nome">{{ arquivo.arquivo.name }}</span>
              <span class="ajuda"
                >{{ formatoDoAnexo(arquivo.mime, arquivo.categoria).rotulo }} ·
                {{ formatarTamanho(arquivo.arquivo.size) }}</span
              >
              <button
                type="button"
                class="link"
                :disabled="anexoMut.isPending.value"
                :aria-label="`Remover o arquivo ${arquivo.arquivo.name}`"
                @click="removerArquivo"
              >
                Remover
              </button>
            </div>
            <AlertaMensagem v-if="erroArquivo" tipo="erro">{{ erroArquivo }}</AlertaMensagem>
            <form class="composer" @submit.prevent="enviar">
              <input
                ref="seletor"
                type="file"
                class="visualmente-oculto"
                tabindex="-1"
                aria-hidden="true"
                :accept="ACEITOS"
                @change="selecionarArquivo"
              />
              <label for="resposta" class="visualmente-oculto">{{
                arquivo ? 'Legenda (opcional)' : 'Mensagem'
              }}</label>
              <SeletorRespostasRapidas
                v-if="respostas"
                id="seletor-respostas"
                ref="seletorRespostas"
                :termo="respostas.barra"
                @escolher="escolherResposta"
                @fechar="fecharRespostas"
              />
              <div v-if="escolha" class="escolha" role="group" aria-labelledby="escolha-titulo">
                <p id="escolha-titulo">
                  O campo já tem um rascunho. Como usar “{{ escolha.resposta.titulo }}”?
                </p>
                <div class="acoes">
                  <button type="button" @click="decidir('substituir')">Substituir rascunho</button>
                  <button type="button" class="secundario" @click="decidir('inserir')">
                    Inserir no cursor
                  </button>
                  <button type="button" class="link" @click="cancelarEscolha">Cancelar</button>
                </div>
              </div>
              <p v-if="erroResposta" class="ajuda ajuda--erro" role="alert">{{ erroResposta }}</p>
              <textarea
                id="resposta"
                ref="campoTexto"
                v-model="texto"
                rows="1"
                :maxlength="arquivo ? TAMANHO_MAXIMO_LEGENDA : 4096"
                :disabled="!!motivoComposer || (!!arquivo && !aceitaLegenda)"
                :placeholder="
                  motivoComposer ||
                  (arquivo
                    ? aceitaLegenda
                      ? 'Legenda (opcional)'
                      : 'O WhatsApp não aceita legenda em áudio.'
                    : 'Digite uma mensagem…')
                "
                :role="pelaBarra ? 'combobox' : undefined"
                :aria-expanded="pelaBarra ? 'true' : undefined"
                :aria-controls="pelaBarra ? 'seletor-respostas-lista' : undefined"
                :aria-activedescendant="pelaBarra ? seletorRespostas?.opcaoAtiva : undefined"
                @keydown="teclarNoCampo"
                @input="aoDigitar"
                @click="verificarBarra"
                @blur="fecharBarra"
              ></textarea>
              <div class="ferramentas">
                <button
                  type="button"
                  class="botao-icone sem-borda"
                  aria-label="Anexar arquivo"
                  title="Anexar arquivo (imagem, PDF, planilha XLSX, vídeo ou áudio)"
                  :disabled="!!motivoComposer || enviando"
                  @click="seletor?.click()"
                >
                  <IconeTraco nome="anexar" :tamanho="22" />
                </button>
                <!-- AT-05: emoji entre o clipe e as respostas rápidas; insere no cursor. -->
                <div class="ancora-emojis">
                  <button
                    type="button"
                    class="botao-icone sem-borda"
                    aria-label="Inserir emoji"
                    title="Inserir emoji"
                    :aria-expanded="emojisAbertos"
                    aria-controls="lista-emojis"
                    :disabled="!!motivoComposer || enviando || (!!arquivo && !aceitaLegenda)"
                    @click="emojisAbertos = !emojisAbertos"
                  >
                    <img :src="iconeSorriso" alt="" width="24" height="24" />
                  </button>
                  <div
                    v-if="emojisAbertos"
                    id="lista-emojis"
                    class="emojis"
                    role="group"
                    aria-label="Emojis"
                    @keydown.esc="emojisAbertos = false"
                  >
                    <button
                      v-for="e in EMOJIS"
                      :key="e"
                      type="button"
                      :aria-label="`Inserir ${e}`"
                      @click="inserirEmoji(e)"
                    >
                      {{ e }}
                    </button>
                  </div>
                </div>
                <button
                  v-if="podeRespostas"
                  type="button"
                  class="ferramenta com-icone"
                  :aria-expanded="!!respostas && !pelaBarra"
                  :aria-describedby="arquivo ? 'respostas-indisponivel' : undefined"
                  :disabled="respostasIndisponiveis"
                  title="Inserir uma resposta rápida (ou digite / no campo)"
                  @click="respostas && !pelaBarra ? fecharRespostas() : abrirRespostas()"
                >
                  <IconeTraco nome="raio" :tamanho="22" />
                  Respostas rápidas
                </button>
                <span v-if="podeRespostas && arquivo" id="respostas-indisponivel" class="ajuda">
                  Respostas rápidas ficam indisponíveis com anexo selecionado.
                </span>
                <span class="espaco"></span>
                <!-- Gravar áudio pelo navegador não tem formato aceito pelo WhatsApp no envio atual:
                     o botão do quadro fica desativado; áudio segue pelo anexo. -->
                <button
                  type="button"
                  class="botao-icone sem-borda"
                  aria-label="Gravar áudio"
                  title="Gravar áudio ainda não está disponível. Envie o áudio pelo anexo."
                  disabled
                >
                  <img :src="iconeMicrofone" alt="" width="24" height="24" />
                </button>
                <button
                  type="submit"
                  class="botao-icone enviar"
                  :aria-label="enviando ? 'Enviando…' : 'Enviar'"
                  :title="enviando ? 'Enviando…' : 'Enviar'"
                  :disabled="!!motivoComposer || (!arquivo && !texto.trim()) || enviando"
                >
                  <IconeTraco nome="enviar" :tamanho="26" />
                </button>
              </div>
            </form>
            <!-- Arquivo recusado pela validação (formato, conteúdo, tamanho): só o motivo, porque repetir não
             adianta; nas demais falhas, o arquivo fica para tentar de novo sem duplicar. -->
            <AlertaMensagem v-if="anexoMut.isError.value" tipo="erro">
              {{ describeApiError(anexoMut.error.value) }}
              <template v-if="codigoDoErro(anexoMut.error.value) !== 'DADOS_INVALIDOS'">
                O arquivo foi mantido; tentar de novo não duplica a mensagem.
              </template>
            </AlertaMensagem>
            <AlertaMensagem v-if="responderMut.isError.value" tipo="erro">
              {{ describeApiError(responderMut.error.value) }} O texto foi mantido; tentar de novo
              não duplica a mensagem.
            </AlertaMensagem>
          </template>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
/* AT-03/AT-04/AT-05: cartão da conversa em toda a altura; só a linha do tempo rola. */
.conversa {
  display: flex;
  flex-direction: column;
  min-width: 0;
  margin: 0;
  padding: 0;
  overflow: hidden;
  container-type: inline-size;
}

.estado-conversa {
  padding: 24px;
}

.faixa {
  margin: 8px 16px 0;
}

/* Cabeçalho (112 px): avatar de 64 px, nome em link, telefone; ações à direita; meta embaixo. */
.topo {
  display: grid;
  grid-template-columns: 64px minmax(10rem, 1fr) auto;
  align-items: center;
  column-gap: 14px;
  flex-shrink: 0;
  padding: 10px 16px 13px 9px;
  border-bottom: 1px solid var(--cor-borda);
}

.avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 64px;
  height: 64px;
  padding: 0;
  border: none;
  border-radius: 999px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 22px;
  font-weight: 500;
  cursor: pointer;
}

button.avatar:hover {
  background: var(--cor-destaque-suave);
  box-shadow: 0 0 0 2px var(--cor-destaque-suave);
}

.identificacao {
  min-width: 0;
}

.topo h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 500;
  line-height: 1.3;
}

/* Até duas linhas (completo no title): nomes curtos mantêm o cabeçalho numa linha, e um nome longo
   ainda se lê sem ocupar a conversa. */
.nome-conversa {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  min-width: 0;
  overflow: hidden;
  overflow-wrap: anywhere;
}

.topo h2,
.telefone {
  display: flex;
  align-items: center;
  gap: 8px;
}

.topo h2 .icone,
.telefone .icone {
  flex-shrink: 0;
}

.topo h2 a {
  color: var(--cor-destaque);
  text-underline-offset: 3px;
}

.telefone {
  margin: 2px 0 0;
  color: var(--cor-texto-2);
  font-size: 17px;
}

.telefone .icone {
  color: var(--cor-destaque);
}

.meta {
  grid-column: 1 / -1;
  margin: 8px 0 0 7px;
  color: var(--cor-texto-2);
  font-size: 15px;
}

/* Conversa estreita (ex.: 1280 px): as ações quebram para a linha de baixo em vez de sair do cartão. */
.topo .acoes {
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
}

.topo .acoes button:not(.botao-icone) {
  height: 46px;
  padding: 0 16px;
  white-space: nowrap;
  border-radius: var(--raio-controle);
  font-size: 17px;
}

.topo .acoes .botao-icone {
  width: 44px;
  height: 44px;
}

/* AT-03: assumir é a ação principal do estado aguardando. */
.topo .acoes button.assumir {
  height: 46px;
  min-width: 250px;
  justify-content: center;
  gap: 12px;
  border-color: var(--cor-destaque);
  background: linear-gradient(180deg, #24a94c 0%, var(--cor-destaque) 100%);
  font-size: 20px;
  font-weight: 500;
  box-shadow: 0 2px 6px rgb(31 157 69 / 25%);
}

.transferencia {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
  gap: 0.75rem;
  align-items: end;
  padding: 12px 16px 0;
}

.transferencia select,
.transferencia input {
  width: 100%;
  box-sizing: border-box;
}

.transferencia .acoes {
  grid-column: 1 / -1;
}

.linha {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px 16px;
}

.anteriores {
  align-self: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.25rem;
  text-align: center;
}

.anteriores p {
  margin: 0;
}

/* Separador de dia (pílula centralizada, como os eventos). */
.dia {
  align-self: center;
  margin: 4px 0;
  padding: 8px 20px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 15px;
}

/* Área de resposta (AT-04): aba "Mensagem", campo de 48 px e ferramentas abaixo. */
.area-resposta {
  position: relative;
  flex-shrink: 0;
  border-top: 1px solid var(--cor-borda);
  padding: 0 16px 11px;
}

/* Respostas rápidas sobre a linha do tempo, ancoradas logo acima da área de resposta (no protótipo
   elas têm superfície própria): a conversa não encolhe e o campo continua visível em telas baixas. */
.area-resposta .seletor {
  position: absolute;
  right: 16px;
  bottom: calc(100% + 8px);
  left: 16px;
  z-index: 5;
  max-height: min(24rem, 45vh);
  box-sizing: border-box;
  overflow-y: auto;
}

/* Abas do compositor (AT-04): a selecionada em verde com sublinhado; a outra em texto neutro. */
.abas {
  display: flex;
  gap: 18px;
  margin: 0 0 12px 12px;
}

.aba {
  padding: 13px 2px 9px;
  border: 0;
  border-bottom: 3px solid transparent;
  border-radius: 0;
  background: none;
  color: var(--cor-texto);
  font-size: 17px;
  font-weight: 500;
}

.aba[aria-selected='true'] {
  border-bottom-color: var(--cor-destaque);
  color: var(--cor-destaque-forte);
}

.aba:hover:not([aria-selected='true']) {
  background: none;
  color: var(--cor-destaque-forte);
}

/* Nota interna: o mesmo campo, com o fundo das notas para não ser confundido com a resposta. */
.composer--nota textarea {
  background: var(--cor-nota);
  border-color: var(--cor-nota-borda);
}

.selecionado {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.25rem 0.75rem;
  margin-bottom: 8px;
  padding: 0.4rem 0.6rem;
  border: 1px dashed var(--cor-borda);
  border-radius: 8px;
}

.selecionado .nome {
  font-weight: 600;
  overflow-wrap: anywhere;
}

/* AT-03: faixa no lugar da resposta quando ela não é possível. */
/* Motivo dentro da aba Mensagem (o responsável ainda pode registrar notas). */
.aviso-compositor--aba {
  border-radius: var(--raio-controle);
}

.aviso-compositor {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 56px;
  margin: 0;
  padding: 8px 16px;
  box-sizing: border-box;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 17px;
  text-align: center;
}

.aviso-compositor .icone {
  flex-shrink: 0;
  color: var(--cor-destaque);
}

.composer {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.composer textarea {
  width: 100%;
  min-height: 48px;
  max-height: 10rem;
  box-sizing: border-box;
  padding: 12px 16px;
  border-color: var(--cor-borda);
  border-radius: var(--raio-controle);
  font-size: 17px;
  line-height: 1.35;
  resize: none;
  overflow-y: auto;
}

.ferramentas {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 18px;
}

.ferramentas .espaco {
  flex: 1;
}

.ferramentas .botao-icone.sem-borda {
  width: 32px;
  height: 32px;
  border-color: transparent;
}

.ancora-emojis {
  position: relative;
}

.emojis {
  position: absolute;
  bottom: calc(100% + 8px);
  left: 0;
  z-index: 5;
  display: grid;
  grid-template-columns: repeat(7, 36px);
  gap: 4px;
  padding: 8px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  box-shadow: 0 8px 24px rgb(20 64 31 / 12%);
}

.emojis button {
  width: 36px;
  height: 36px;
  padding: 0;
  border: none;
  border-radius: 8px;
  background: none;
  font-size: 20px;
}

.emojis button:hover {
  background: var(--cor-superficie-2);
}

button.ferramenta {
  height: 36px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto-2);
  font-size: 14px;
  gap: 8px;
}

button.ferramenta .icone {
  color: var(--cor-texto);
}

button.ferramenta:hover:not(:disabled) {
  color: var(--cor-texto);
}

button.botao-icone.enviar {
  width: 54px;
  height: 54px;
  border-color: var(--cor-destaque);
  background: var(--cor-destaque);
  color: #fff;
}

button.botao-icone.enviar:hover:not(:disabled) {
  background: var(--cor-destaque-forte);
}

.escolha {
  padding: 0.6rem 0.75rem;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
}

.escolha p {
  margin: 0 0 0.5rem;
}

/* Cartão estreito (painel aberto em 1280–1440 px): as ações descem para uma linha própria. Em
   1672 px com o painel aberto (cartão de ~695 px) avatar, nome e ações ainda cabem numa linha. */
@container (max-width: 690px) {
  .topo {
    grid-template-columns: 64px minmax(0, 1fr);
  }

  .topo .acoes {
    grid-column: 1 / -1;
    grid-row: 2;
    justify-content: flex-start;
    margin-top: 8px;
  }

  .topo .meta {
    grid-row: 3;
  }
}

@media (max-width: 60rem) {
  .topo {
    grid-template-columns: 48px minmax(0, 1fr);
  }

  .avatar {
    width: 48px;
    height: 48px;
    font-size: 18px;
  }

  .topo .acoes {
    grid-column: 1 / -1;
    justify-content: flex-start;
    flex-wrap: wrap;
    margin-top: 8px;
  }

  .topo .acoes button.assumir {
    min-width: 0;
  }

  .linha {
    min-height: 24rem;
  }
}

/* Celular: as ações com texto dividem a primeira linha e os ícones ficam juntos na seguinte, em vez de
   sobrar um ícone sozinho. */
@media (max-width: 40rem) {
  .topo .acoes button:not(.botao-icone) {
    flex: 1 1 8rem;
    justify-content: center;
  }
}
</style>
