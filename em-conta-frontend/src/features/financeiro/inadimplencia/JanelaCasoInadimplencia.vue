<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { listarEquipe, opcoesDe } from '@/features/associados/cadastro/cadastro-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import ListaDados from '@/shared/components/ListaDados.vue'
import ModalPainel from '@/shared/components/ModalPainel.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  ACAO_DA_COLUNA,
  AVISOS_DA_COLUNA,
  ACOES_AVULSAS,
  atribuirCaso,
  chavesInadimplencia,
  COLUNAS,
  COLUNAS_DE_ACAO,
  dataTela,
  descreverEvento,
  dataHoraLocal,
  enviarEmail,
  erroQuandoContato,
  obterConfiguracaoEmail,
  obterPreviaEmail,
  hojeIso,
  moeda,
  moverCaso,
  obterCaso,
  ordemColuna,
  registrarAcao,
  registrarContato,
  registrarPagamentoParcela,
  ROTULO_ACAO,
  ROTULO_CANAL,
  ROTULO_COLUNA,
  ROTULO_MARCA,
  ROTULO_ORIGEM,
  ROTULO_RESULTADO,
  ROTULO_TIPO_CONTATO,
  valorDigitado,
  type Canal,
  type Coluna,
  type DetalheCaso,
  type EventoCaso,
  type Resultado,
  type TipoAcao,
  type TipoContato,
} from './inadimplencia-api'

/**
 * Caso de inadimplência de um associado: resumo, cobranças vencidas, parcelas do acordo, lembretes e histórico.
 * Com `inadimplencia:tratar`: registrar contato, registrar ação, mover na régua, registrar parcela paga e atribuir
 * o responsável. Regras em docs/inadimplencia.md do backend.
 */
/**
 * `destino`: o cartão foi arrastado para essa coluna no quadro. O modal abre direto no movimento, já com o
 * destino; cancelar fecha o modal (o cartão fica na coluna de origem) e o sucesso também fecha.
 */
const props = defineProps<{ id: number | null; destino?: Coluna | null }>()
/** `movido`: o movimento vindo do arraste foi gravado (o quadro mantém o cartão no destino). */
const emit = defineEmits<{ fechar: []; movido: [] }>()

const http = useHttpClient()
const cliente = useQueryClient()
const { data: sessao } = useSessao()
const podeTratar = computed(() => temPermissao(sessao.value, 'inadimplencia:tratar'))

const consulta = useQuery({
  queryKey: computed(() => chavesInadimplencia.caso(props.id ?? 0)),
  queryFn: () => obterCaso(http, props.id!),
  enabled: computed(() => props.id !== null),
})
const caso = computed(() => consulta.data.value)
const c = computed(() => caso.value?.cartao)
const aberto = computed(() => c.value?.situacao === 'ABERTO')

const equipe = useQuery({
  queryKey: ['equipe'],
  queryFn: () => listarEquipe(http),
  enabled: computed(() => props.id !== null && podeTratar.value),
  retry: false,
})

// E-mail: só aparece com SMTP real (configuração do backend) e com inadimplencia:tratar.
const configEmail = useQuery({
  queryKey: ['inadimplencia', 'email'],
  queryFn: () => obterConfiguracaoEmail(http),
  enabled: computed(() => props.id !== null && podeTratar.value),
  retry: false,
  staleTime: 60_000,
})
const emailDisponivel = computed(() => !!configEmail.data.value?.disponivel)

type Modo = 'resumo' | 'contato' | 'acao' | 'mover' | 'email'
const modo = ref<Modo>('resumo')
const erro = ref<string | null>(null)
watch(
  () => props.id,
  () => {
    modo.value = 'resumo'
    erro.value = null
    veioDoArraste.value = false
  },
)
const veioDoArraste = ref(false)
function cancelar() {
  if (veioDoArraste.value) emit('fechar')
  else modo.value = 'resumo'
}

const itens = computed(() => {
  const x = c.value
  if (!x) return []
  return [
    { rotulo: 'Associado', valor: x.associadoNome },
    { rotulo: 'UCs', valor: x.ucs.join(', ') || '—' },
    { rotulo: 'Investidor', valor: x.instituicaoNome ?? '—' },
    { rotulo: 'Usinas', valor: x.usinas.map((u) => u.nome).join(', ') || '—' },
    {
      rotulo: 'Vencimento mais antigo',
      valor: `${dataTela(x.vencimentoReferencia)} (D+${x.dias})`,
    },
    {
      rotulo: 'Total vencido',
      valor: `${moeda(x.totalVencido)} (${x.quantidadeCobrancas} cobrança${x.quantidadeCobrancas === 1 ? '' : 's'})`,
    },
    { rotulo: 'Na coluna desde', valor: new Date(x.colunaDesde).toLocaleString('pt-BR') },
    {
      rotulo: 'Último contato',
      valor: x.ultimoContatoEm
        ? `${new Date(x.ultimoContatoEm).toLocaleString('pt-BR')}${x.ultimoContatoCanal ? ` · ${ROTULO_CANAL[x.ultimoContatoCanal]}` : ''}`
        : '—',
    },
  ]
})

function aplicarResultado(d: DetalheCaso, titulo: string) {
  cliente.setQueryData(chavesInadimplencia.caso(d.cartao.id), d)
  void cliente.invalidateQueries({ queryKey: chavesInadimplencia.todas })
  modo.value = 'resumo'
  erro.value = null
  avisar(titulo, d.cartao.associadoNome, undefined, 'info')
  if (veioDoArraste.value) {
    if (d.cartao.coluna === props.destino) emit('movido')
    emit('fechar')
  }
}

// Responsável
const responsavel = ref('')
watch(
  () => c.value?.responsavel?.id,
  (v) => (responsavel.value = v ? String(v) : ''),
  { immediate: true },
)
const opcoesResponsavel = computed(() => {
  const lista = (equipe.data.value ?? []).map((m) => ({ valor: String(m.id), rotulo: m.nome }))
  const atual = c.value?.responsavel
  if (atual && !lista.some((o) => o.valor === String(atual.id)))
    lista.unshift({ valor: String(atual.id), rotulo: atual.nome })
  return [{ valor: '', rotulo: 'Sem responsável' }, ...lista]
})
const atribuicao = useMutation({
  mutationFn: (id: number | null) => atribuirCaso(http, c.value!, id),
  onSuccess: (d) => aplicarResultado(d, 'Responsável atualizado'),
})
watch(responsavel, (v) => {
  const atual = c.value?.responsavel?.id
  const novo = v ? Number(v) : null
  if (c.value && aberto.value && podeTratar.value && (atual ?? null) !== novo)
    atribuicao.mutate(novo)
})

// Contato
const contato = ref({
  quando: '',
  canal: 'TELEFONE' as Canal,
  tipo: 'COBRANCA_DIARIA' as TipoContato,
  resultado: 'SEM_RESPOSTA' as Resultado,
  promessaData: '',
  promessaValor: '',
  observacao: '',
})
function abrirContato() {
  contato.value = {
    quando: dataHoraLocal(new Date()),
    canal: 'TELEFONE',
    tipo: 'COBRANCA_DIARIA',
    resultado: 'SEM_RESPOSTA',
    promessaData: '',
    promessaValor: '',
    observacao: '',
  }
  erro.value = null
  mutContato.reset()
  modo.value = 'contato'
}
const mutContato = useMutation({
  mutationFn: () => {
    const k = contato.value
    const promessa = k.resultado === 'PROMESSA_PAGAMENTO'
    return registrarContato(http, c.value!.id, {
      ocorridoEm: new Date(k.quando).toISOString(),
      canal: k.canal,
      tipo: k.tipo,
      resultado: k.resultado,
      promessaData: promessa ? k.promessaData : undefined,
      promessaValor: promessa ? (valorDigitado(k.promessaValor) ?? undefined) : undefined,
      observacao: k.observacao.trim() || undefined,
    })
  },
  onSuccess: (d) => aplicarResultado(d, 'Contato registrado'),
})
function confirmarContato() {
  const k = contato.value
  const erroQuando = erroQuandoContato(k.quando, c.value!.abertoEm)
  if (erroQuando) {
    erro.value = erroQuando
  } else if (k.resultado === 'PROMESSA_PAGAMENTO' && !k.promessaData) {
    erro.value = 'Informe a data prometida.'
  } else if (k.promessaValor.trim() && (valorDigitado(k.promessaValor) ?? 0) <= 0) {
    erro.value = 'Informe um valor prometido válido.'
  } else {
    erro.value = null
    mutContato.mutate()
  }
}

// Ação avulsa
const acao = ref({
  tipo: 'PROTESTO' as TipoAcao,
  data: '',
  protocolo: '',
  custo: '',
  observacao: '',
})
const acoesPermitidas = computed<TipoAcao[]>(() =>
  aberto.value ? ACOES_AVULSAS : ['RETIRADA_PROTESTO', 'RETIRADA_NEGATIVACAO'],
)
function abrirAcao() {
  acao.value = {
    tipo: acoesPermitidas.value[0]!,
    data: hojeIso(),
    protocolo: '',
    custo: '',
    observacao: '',
  }
  erro.value = null
  mutAcao.reset()
  modo.value = 'acao'
}
const mutAcao = useMutation({
  mutationFn: () => {
    const a = acao.value
    return registrarAcao(http, c.value!.id, a.tipo, {
      data: a.data,
      protocolo: a.protocolo.trim() || undefined,
      custo: valorDigitado(a.custo) ?? undefined,
      observacao: a.observacao.trim() || undefined,
    })
  },
  onSuccess: (d) => aplicarResultado(d, 'Ação registrada'),
})
function confirmarAcao() {
  const a = acao.value
  if (!a.data) erro.value = 'Informe a data da ação.'
  else if (a.custo.trim() && (valorDigitado(a.custo) ?? -1) < 0)
    erro.value = 'Informe um custo válido.'
  else if (a.tipo === 'OUTRO' && a.observacao.trim().length < 3)
    erro.value = 'Descreva a ação (mínimo de 3 caracteres).'
  else {
    erro.value = null
    mutAcao.mutate()
  }
}

// Movimento
const movimento = ref({
  destino: 'EM_COBRANCA' as Coluna,
  justificativa: '',
  data: '',
  protocolo: '',
  custo: '',
  observacao: '',
  parcelas: [] as { vencimento: string; valor: string }[],
  confirmarPrescricao: false,
})
const destinos = computed(() => COLUNAS.filter((k) => k !== c.value?.coluna))
const retrocesso = computed(
  () => !!c.value && ordemColuna(movimento.value.destino) < ordemColuna(c.value.coluna),
)
const pedeAcao = computed(
  () => !retrocesso.value && COLUNAS_DE_ACAO.includes(movimento.value.destino),
)
function abrirMover(destinoInicial?: Coluna) {
  const sugerida = c.value!.colunaSugerida
  movimento.value = {
    destino: destinoInicial ?? (sugerida !== c.value!.coluna ? sugerida : destinos.value[0]!),
    justificativa: '',
    data: hojeIso(),
    protocolo: '',
    custo: '',
    observacao: '',
    parcelas: [{ vencimento: '', valor: '' }],
    confirmarPrescricao: false,
  }
  erro.value = null
  mutMover.reset()
  modo.value = 'mover'
}
const mutMover = useMutation({
  mutationFn: () => {
    const m = movimento.value
    const acordo = m.destino === 'EM_ACORDO' && pedeAcao.value
    return moverCaso(http, c.value!, {
      destino: m.destino,
      justificativa: retrocesso.value ? m.justificativa.trim() : undefined,
      acao: pedeAcao.value
        ? {
            data: m.data,
            protocolo: m.protocolo.trim() || undefined,
            custo: valorDigitado(m.custo) ?? undefined,
            observacao: m.observacao.trim() || undefined,
          }
        : undefined,
      parcelas: acordo
        ? m.parcelas.map((p) => ({ vencimento: p.vencimento, valor: valorDigitado(p.valor)! }))
        : undefined,
      confirmarPrescricao: m.destino === 'PRESCRITO' ? m.confirmarPrescricao : undefined,
    })
  },
  onSuccess: (d) => aplicarResultado(d, `Caso movido para ${ROTULO_COLUNA[d.cartao.coluna]}`),
})
function confirmarMover() {
  const m = movimento.value
  const just = m.justificativa.trim().length
  if (retrocesso.value && (just < 10 || just > 500)) {
    erro.value = 'Para voltar na régua, justifique (de 10 a 500 caracteres).'
  } else if (pedeAcao.value && !m.data) {
    erro.value = 'Informe a data da ação.'
  } else if (pedeAcao.value && m.custo.trim() && (valorDigitado(m.custo) ?? -1) < 0) {
    erro.value = 'Informe um custo válido.'
  } else if (
    pedeAcao.value &&
    m.destino === 'EM_ACORDO' &&
    (!m.parcelas.length ||
      m.parcelas.some((p) => !p.vencimento || (valorDigitado(p.valor) ?? 0) <= 0))
  ) {
    erro.value = 'Informe o vencimento e o valor de cada parcela do acordo.'
  } else if (m.destino === 'PRESCRITO' && !m.confirmarPrescricao) {
    erro.value = 'Confirme a prescrição.'
  } else {
    erro.value = null
    mutMover.mutate()
  }
}

// Parcela paga
const pagamentoParcela = useMutation({
  mutationFn: (parcelaId: number) =>
    registrarPagamentoParcela(http, c.value!.id, parcelaId, hojeIso()),
  onSuccess: (d) => aplicarResultado(d, 'Parcela registrada como paga'),
})

// E-mail
const email = ref({ modeloId: '', destinatario: '' })
/** Modelos com o aviso da coluna do caso primeiro (o tipo do contato vem do modelo). */
const modelosEmail = computed(() => {
  const avisos = c.value ? AVISOS_DA_COLUNA[c.value.coluna] : []
  return [...(configEmail.data.value?.modelos ?? [])].sort(
    (a, b) =>
      Number(!!b.tipoAviso && avisos.includes(b.tipoAviso)) -
      Number(!!a.tipoAviso && avisos.includes(a.tipoAviso)),
  )
})
function abrirEmail() {
  const primeiro = modelosEmail.value.find((m) => m.tipoAviso)
  email.value = {
    modeloId: primeiro ? String(primeiro.id) : '',
    destinatario: '',
  }
  erro.value = null
  mutEmail.reset()
  modo.value = 'email'
}
const previaEmail = useQuery({
  queryKey: computed(() => ['inadimplencia', 'email', props.id, email.value.modeloId]),
  queryFn: () => obterPreviaEmail(http, c.value!.id, Number(email.value.modeloId)),
  enabled: computed(() => modo.value === 'email' && !!email.value.modeloId && !!c.value),
  retry: false,
})
watch(
  () => previaEmail.data.value?.destinatarios,
  (lista) => {
    if (lista && !lista.includes(email.value.destinatario))
      email.value.destinatario = lista[0] ?? ''
  },
)
const opcoesModeloEmail = computed(() =>
  modelosEmail.value.map((m) => ({
    valor: String(m.id),
    rotulo: `${m.nome} (v${m.versao}) · ${m.tipoAviso ? ROTULO_TIPO_CONTATO[m.tipoAviso] : 'sem aviso da régua'}`,
  })),
)
const modeloEscolhido = computed(() =>
  modelosEmail.value.find((m) => String(m.id) === email.value.modeloId),
)
const opcoesDestinatario = computed(() =>
  (previaEmail.data.value?.destinatarios ?? []).map((d) => ({ valor: d, rotulo: d })),
)
const mutEmail = useMutation({
  mutationFn: () =>
    enviarEmail(http, c.value!.id, {
      modeloId: Number(email.value.modeloId),
      destinatario: email.value.destinatario,
    }),
  onSuccess: (d) => aplicarResultado(d, 'E-mail enviado e contato registrado'),
})
function confirmarEmail() {
  if (!email.value.modeloId) erro.value = 'Escolha o modelo do e-mail.'
  else if (!modeloEscolhido.value?.tipoAviso)
    erro.value = 'Informe em Documentos qual aviso da régua este modelo é antes de enviar.'
  else if (!email.value.destinatario)
    erro.value = 'O associado não tem e-mail nos contatos. Cadastre um contato com e-mail.'
  else {
    erro.value = null
    mutEmail.mutate()
  }
}

const mutacaoAtual = computed(() =>
  modo.value === 'contato'
    ? mutContato
    : modo.value === 'acao'
      ? mutAcao
      : modo.value === 'email'
        ? mutEmail
        : mutMover,
)
function confirmar() {
  if (modo.value === 'contato') confirmarContato()
  else if (modo.value === 'acao') confirmarAcao()
  else if (modo.value === 'email') confirmarEmail()
  else confirmarMover()
}
// Arraste: quando o caso carrega, abre o movimento com a coluna de destino (uma vez por abertura).
watch(
  () => [props.id, props.destino, c.value?.id, podeTratar.value] as const,
  ([id, destino, carregado, pode]) => {
    if (id === null || !destino || carregado !== id || !pode || veioDoArraste.value) return
    if (!aberto.value || destino === c.value!.coluna) {
      emit('fechar')
      return
    }
    veioDoArraste.value = true
    abrirMover(destino)
  },
  { immediate: true },
)

/** Contato informado com data anterior ao registro (mais de um minuto): mostra quando foi registrado. */
const registradoDepois = (e: EventoCaso) =>
  new Date(e.registradoEm).getTime() - new Date(e.ocorridoEm).getTime() > 60_000
const opcoesAcao = computed(() =>
  acoesPermitidas.value.map((t) => ({ valor: t as string, rotulo: ROTULO_ACAO[t] })),
)
const opcoesDestino = computed(() =>
  destinos.value.map((k) => ({
    valor: k as string,
    rotulo: `${ordemColuna(k)}. ${ROTULO_COLUNA[k]}`,
  })),
)
const TITULO_MODO: Record<Exclude<Modo, 'resumo'>, string> = {
  contato: 'Registrar contato',
  acao: 'Registrar ação',
  mover: 'Mover caso',
  email: 'Enviar e-mail',
}
const erroAvulso = computed(() =>
  atribuicao.isError.value
    ? describeApiError(atribuicao.error.value)
    : pagamentoParcela.isError.value
      ? describeApiError(pagamentoParcela.error.value)
      : null,
)
</script>

<template>
  <ModalPainel
    :aberto="id !== null"
    :titulo="modo === 'resumo' ? 'Caso de inadimplência' : TITULO_MODO[modo]"
    :subtitulo="c ? `${c.associadoNome} · ${ROTULO_COLUNA[c.coluna]}` : undefined"
    :largura="720"
    @fechar="emit('fechar')"
  >
    <p v-if="consulta.isPending.value" role="status">Carregando…</p>
    <AlertaMensagem v-else-if="consulta.isError.value" tipo="erro">{{
      describeApiError(consulta.error.value)
    }}</AlertaMensagem>
    <div v-else-if="c && caso" class="conteudo">
      <template v-if="modo === 'resumo'">
        <div class="selos">
          <SeloEstado
            :tom="aberto ? 'alerta' : 'destaque'"
            :rotulo="aberto ? 'Aberto' : 'Regularizado'"
          />
          <SeloEstado tom="info" :rotulo="ROTULO_COLUNA[c.coluna]" />
          <SeloEstado
            v-if="c.atrasadoNaRegua"
            tom="erro"
            :rotulo="`Atrasado na régua: sugerida ${ROTULO_COLUNA[c.colunaSugerida]}`"
          />
          <SeloEstado v-if="c.contatarHoje" tom="alerta" rotulo="Contatar hoje" />
          <SeloEstado v-if="c.promessaVencida" tom="erro" rotulo="Promessa vencida" />
          <SeloEstado v-else-if="c.promessaPendente" tom="info" rotulo="Promessa pendente" />
          <SeloEstado v-if="c.acordoEmAtraso" tom="erro" rotulo="Acordo em atraso" />
          <SeloEstado v-for="m in c.marcas" :key="m" tom="neutro" :rotulo="ROTULO_MARCA[m]" />
        </div>
        <AlertaMensagem v-if="erroAvulso" tipo="erro">{{ erroAvulso }}</AlertaMensagem>
        <ListaDados :itens :largura="200" />

        <CampoSelecao
          v-if="podeTratar && aberto"
          v-model="responsavel"
          rotulo="Responsável"
          :opcoes="opcoesResponsavel"
        />
        <p v-else class="linha">Responsável: {{ c.responsavel?.nome ?? 'sem responsável' }}</p>

        <section v-if="caso.cobrancas.length" aria-label="Cobranças vencidas">
          <h3>Cobranças vencidas</h3>
          <table class="tabela">
            <thead>
              <tr>
                <th>Origem</th>
                <th>Referência</th>
                <th>Competência</th>
                <th>Vencimento</th>
                <th>Dias</th>
                <th>Valor</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="x in caso.cobrancas" :key="`${x.origem}-${x.id}`">
                <td>{{ ROTULO_ORIGEM[x.origem] }}</td>
                <td>{{ x.referencia ?? '—' }}</td>
                <td>{{ x.competencia ?? '—' }}</td>
                <td>{{ dataTela(x.vencimento) }}</td>
                <td>D+{{ x.dias }}</td>
                <td>{{ moeda(x.valor) }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <section v-if="caso.parcelas.length" aria-label="Parcelas do acordo">
          <h3>Parcelas do acordo</h3>
          <table class="tabela">
            <thead>
              <tr>
                <th>Parcela</th>
                <th>Vencimento</th>
                <th>Valor</th>
                <th>Paga em</th>
                <th><span class="visualmente-oculto">Ação</span></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="p in caso.parcelas" :key="p.id">
                <td>{{ p.numero }}</td>
                <td>{{ dataTela(p.vencimento) }}</td>
                <td>{{ moeda(p.valor) }}</td>
                <td>{{ dataTela(p.pagaEm) }}</td>
                <td>
                  <BotaoAcao
                    v-if="!p.pagaEm && podeTratar"
                    :desabilitado="pagamentoParcela.isPending.value"
                    @click="pagamentoParcela.mutate(p.id)"
                  >
                    Pagou
                  </BotaoAcao>
                </td>
              </tr>
            </tbody>
          </table>
        </section>

        <section v-if="caso.lembretes.length" aria-label="Lembretes">
          <h3>Lembretes</h3>
          <ul class="lista">
            <li v-for="l in caso.lembretes" :key="l.id">
              {{ l.tipo === 'PROMESSA' ? 'Promessa de pagamento' : 'Parcela do acordo' }} em
              {{ dataTela(l.data)
              }}<template v-if="l.valor != null"> · {{ moeda(l.valor) }}</template>
            </li>
          </ul>
        </section>

        <section v-if="caso.eventos.length" class="eventos" aria-label="Histórico do caso">
          <h3>Histórico</h3>
          <ol>
            <li v-for="e in caso.eventos" :key="e.id">
              <strong>{{ descreverEvento(e) }}</strong>
              <span>
                {{ new Date(e.ocorridoEm).toLocaleString('pt-BR') }} ·
                {{ e.autor?.nome ?? 'sistema'
                }}<template v-if="e.dataReferencia"> · {{ dataTela(e.dataReferencia) }}</template
                ><template v-if="e.protocolo"> · protocolo {{ e.protocolo }}</template
                ><template v-if="e.valor != null"> · {{ moeda(e.valor) }}</template
                ><template v-if="e.detalhe"> · {{ e.detalhe }}</template
                ><template v-if="registradoDepois(e)">
                  · registrado em {{ new Date(e.registradoEm).toLocaleString('pt-BR') }}</template
                >
              </span>
            </li>
          </ol>
        </section>
      </template>

      <section v-else-if="modo === 'contato'" class="formulario" aria-label="Registrar contato">
        <CampoEntrada
          v-model="contato.quando"
          tipo="datetime-local"
          rotulo="Quando"
          :minimo="dataHoraLocal(new Date(c.abertoEm))"
          :limite="dataHoraLocal(new Date())"
          ajuda="Entre a abertura do caso e agora. Vale para o “Contatar hoje”."
          obrigatorio
        />
        <CampoSelecao v-model="contato.canal" rotulo="Canal" :opcoes="opcoesDe(ROTULO_CANAL)" />
        <CampoSelecao
          v-model="contato.tipo"
          rotulo="Tipo"
          :opcoes="opcoesDe(ROTULO_TIPO_CONTATO)"
        />
        <CampoSelecao
          v-model="contato.resultado"
          rotulo="Resultado"
          :opcoes="opcoesDe(ROTULO_RESULTADO)"
        />
        <template v-if="contato.resultado === 'PROMESSA_PAGAMENTO'">
          <CampoEntrada
            v-model="contato.promessaData"
            tipo="date"
            rotulo="Data prometida"
            obrigatorio
          />
          <CampoEntrada v-model="contato.promessaValor" rotulo="Valor prometido (R$)" />
        </template>
        <CampoEntrada v-model="contato.observacao" rotulo="Observação" :linhas="3" :maximo="500" />
      </section>

      <section v-else-if="modo === 'acao'" class="formulario" aria-label="Registrar ação">
        <CampoSelecao v-model="acao.tipo" rotulo="Ação" :opcoes="opcoesAcao" />
        <CampoEntrada v-model="acao.data" tipo="date" rotulo="Data" obrigatorio />
        <CampoEntrada v-model="acao.protocolo" rotulo="Protocolo" :maximo="80" />
        <CampoEntrada v-model="acao.custo" rotulo="Custo (R$)" />
        <CampoEntrada
          v-model="acao.observacao"
          rotulo="Observação"
          :linhas="3"
          :maximo="500"
          :obrigatorio="acao.tipo === 'OUTRO'"
        />
      </section>

      <section v-else-if="modo === 'email'" class="formulario" aria-label="Enviar e-mail">
        <AlertaMensagem v-if="!opcoesModeloEmail.length" tipo="info">
          Nenhum modelo "Aviso de inadimplência" disponível em Documentos. Cadastre e disponibilize
          um modelo para enviar e-mails.
        </AlertaMensagem>
        <template v-else>
          <CampoSelecao v-model="email.modeloId" rotulo="Modelo" :opcoes="opcoesModeloEmail" />
          <p class="linha">
            Registra o contato como
            <strong>{{
              modeloEscolhido?.tipoAviso
                ? ROTULO_TIPO_CONTATO[modeloEscolhido.tipoAviso]
                : 'aviso não informado no modelo'
            }}</strong>
            · resultado "{{ ROTULO_RESULTADO.AVISO_ENVIADO }}".
          </p>
          <p v-if="previaEmail.isPending.value" role="status">Montando a prévia…</p>
          <AlertaMensagem v-else-if="previaEmail.isError.value" tipo="erro">{{
            describeApiError(previaEmail.error.value)
          }}</AlertaMensagem>
          <template v-else-if="previaEmail.data.value">
            <CampoSelecao
              v-if="opcoesDestinatario.length"
              v-model="email.destinatario"
              rotulo="Para"
              :opcoes="opcoesDestinatario"
            />
            <AlertaMensagem v-else tipo="erro">
              O associado não tem e-mail nos contatos. Cadastre um contato com e-mail.
            </AlertaMensagem>
            <div class="previa-email" aria-label="Prévia do e-mail">
              <strong>{{ previaEmail.data.value.assunto }}</strong>
              <pre>{{ previaEmail.data.value.corpo }}</pre>
            </div>
          </template>
        </template>
      </section>

      <section v-else class="formulario" aria-label="Mover caso">
        <CampoSelecao
          v-model="movimento.destino"
          rotulo="Destino"
          :opcoes="opcoesDestino"
          :ajuda="`Coluna sugerida pelos dias (D+${c.dias}): ${ROTULO_COLUNA[c.colunaSugerida]}`"
        />
        <CampoEntrada
          v-if="retrocesso"
          v-model="movimento.justificativa"
          rotulo="Justificativa para voltar na régua"
          :linhas="3"
          :maximo="500"
          obrigatorio
        />
        <template v-if="pedeAcao">
          <AlertaMensagem tipo="info"
            >Registra junto: {{ ACAO_DA_COLUNA[movimento.destino] }}.</AlertaMensagem
          >
          <CampoEntrada v-model="movimento.data" tipo="date" rotulo="Data da ação" obrigatorio />
          <template v-if="movimento.destino !== 'EM_ACORDO'">
            <CampoEntrada v-model="movimento.protocolo" rotulo="Protocolo" :maximo="80" />
            <CampoEntrada v-model="movimento.custo" rotulo="Custo (R$)" />
          </template>
          <div v-else class="parcelas" aria-label="Parcelas do acordo">
            <div v-for="(p, i) in movimento.parcelas" :key="i" class="parcela">
              <CampoEntrada
                v-model="p.vencimento"
                tipo="date"
                :rotulo="`Vencimento da parcela ${i + 1}`"
                obrigatorio
              />
              <CampoEntrada
                v-model="p.valor"
                :rotulo="`Valor da parcela ${i + 1} (R$)`"
                obrigatorio
              />
              <BotaoAcao
                v-if="movimento.parcelas.length > 1"
                @click="movimento.parcelas.splice(i, 1)"
              >
                Remover
              </BotaoAcao>
            </div>
            <BotaoAcao @click="movimento.parcelas.push({ vencimento: '', valor: '' })">
              Adicionar parcela
            </BotaoAcao>
          </div>
          <CampoEntrada
            v-model="movimento.observacao"
            rotulo="Observação"
            :linhas="3"
            :maximo="500"
          />
        </template>
        <label v-if="movimento.destino === 'PRESCRITO'" class="confirmacao">
          <input v-model="movimento.confirmarPrescricao" type="checkbox" />
          Confirmo a prescrição (5 anos desde o vencimento mais antigo). Se houver protesto ou
          negativação, abre a pendência de retirada.
        </label>
      </section>

      <template v-if="modo !== 'resumo'">
        <AlertaMensagem v-if="erro" tipo="erro">{{ erro }}</AlertaMensagem>
        <AlertaMensagem v-else-if="mutacaoAtual.isError.value" tipo="erro">{{
          describeApiError(mutacaoAtual.error.value)
        }}</AlertaMensagem>
      </template>
    </div>
    <template #rodape>
      <template v-if="modo !== 'resumo'">
        <BotaoAcao @click="cancelar">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :desabilitado="mutacaoAtual.isPending.value"
          @click="confirmar"
        >
          {{ TITULO_MODO[modo] }}
        </BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="emit('fechar')">Fechar</BotaoAcao>
        <template v-if="c && podeTratar">
          <BotaoAcao @click="abrirAcao">Registrar ação</BotaoAcao>
          <template v-if="aberto">
            <BotaoAcao v-if="emailDisponivel" @click="abrirEmail">Enviar e-mail</BotaoAcao>
            <BotaoAcao @click="abrirContato">Registrar contato</BotaoAcao>
            <BotaoAcao variante="primario" @click="abrirMover()">Mover</BotaoAcao>
          </template>
        </template>
      </template>
    </template>
  </ModalPainel>
</template>

<style scoped>
.conteudo,
.formulario {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.selos {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
h3 {
  margin: 0 0 8px;
  font-size: 14px;
}
.linha {
  margin: 0;
  font-size: 14px;
}
.tabela {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.tabela th,
.tabela td {
  padding: 6px 8px;
  border-bottom: 1px solid var(--cor-borda);
  text-align: left;
}
.lista {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
}
.parcelas {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.parcela {
  display: grid;
  grid-template-columns: 1fr 1fr auto;
  gap: 8px;
  align-items: end;
}
.previa-email {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 14px;
}
.previa-email pre {
  margin: 0;
  font: inherit;
  white-space: pre-wrap;
}
.confirmacao {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  font-size: 14px;
}
.eventos ol {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
}
.eventos li span {
  display: block;
  color: var(--cor-texto-2);
}
</style>
