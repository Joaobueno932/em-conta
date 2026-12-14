<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { useSessao } from '@/features/auth/auth-api'
import { listarModelos, TIPOS_DE_CONTRATO } from '@/features/documentos/documentos-api'
import { describeApiError } from '@/shared/api/errors'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CaixaConfirmacao from '@/shared/components/CaixaConfirmacao.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import IndicadorEtapas from '@/shared/components/IndicadorEtapas.vue'
import ListaDados from '@/shared/components/ListaDados.vue'
import SeloContorno from '@/shared/components/SeloContorno.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import check17Branco from '@/shared/assets/figma/check-17-branco.svg'
import check19Branco from '@/shared/assets/figma/check-19-branco.svg'
import checkCirculo20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import copiar19 from '@/shared/assets/figma/copiar-19-texto.svg'
import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import externo19 from '@/shared/assets/figma/externo-19-texto.svg'
import fechar19 from '@/shared/assets/figma/fechar-19-texto.svg'
import maisCirculo19 from '@/shared/assets/figma/mais-circulo-19-texto.svg'
import plugue29 from '@/shared/assets/figma/plugue-29-destaque.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'

import { chavesContratos, previaContrato } from './contratos-api'
import LinhaSignatario from './LinhaSignatario.vue'
import {
  buscarAssociadosParaContrato,
  chavesNovoContrato,
  EnvioFalhou,
  enviarParaAssinatura,
  modelosInternos,
  type Envio,
} from './novo-contrato-api'
import { SELO_ASSINATURA, SELO_UC } from './situacao'

/**
 * Novo contrato (prancha "✍️ Associados — Novo contrato", NC-01 a NC-08, lida pelo MCP figma):
 * assistente em sete etapas que gera o documento a partir de um modelo interno e o envia para
 * assinatura. Dados da API (novo-contrato-api.ts): o associado é buscado pelo nome ou documento; o
 * envio gera o documento real do modelo e o manda ao associado, depois à Em Conta. As condições
 * comerciais dependem da proposta (DP-02). Falha no sistema de assinatura mantém o rascunho.
 */
const router = useRouter()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()

const ETAPAS = [
  'Associado e UCs',
  'Modelo',
  'Condições',
  'Documentos e signatários',
  'Prévia',
  'Envio',
  'Acompanhamento',
]
const etapa = ref(1)

const http = useHttpClient()
const busca = ref('')
const termo = ref('')
let espera: ReturnType<typeof setTimeout> | undefined
watch(busca, (v) => {
  clearTimeout(espera)
  espera = setTimeout(() => (termo.value = v.trim()), 300)
})
const associados = useQuery({
  queryKey: computed(() => chavesNovoContrato.associados(termo.value)),
  queryFn: () => buscarAssociadosParaContrato(http, termo.value, sessao.value?.nome ?? 'Você'),
  enabled: computed(() => termo.value.length >= 2),
})
const idAssociado = ref('')
watch(
  () => associados.data.value,
  (lista) => {
    if (lista?.length && !lista.some((a) => a.id === idAssociado.value))
      idAssociado.value = lista[0]!.id
  },
  { immediate: true },
)
const associado = computed(() => associados.data.value?.find((a) => a.id === idAssociado.value))

const ucsMarcadas = ref<string[]>([])
watch(associado, (a) => {
  ucsMarcadas.value = a ? a.ucs.filter((u) => u.disponivel).map((u) => u.id) : []
})
const ucsSelecionadas = computed(
  () => associado.value?.ucs.filter((u) => ucsMarcadas.value.includes(u.id)) ?? [],
)

const valorModelo = ref('')
watch(associado, (a) => {
  valorModelo.value = a?.temAdesaoAssinada ? 'ADITIVO_UC' : 'TERMO_ADESAO'
})
const modelosDisponiveis = useQuery({
  queryKey: ['documentos', 'lista', { disponiveis: true }],
  // Só modelos de contrato: o aviso de inadimplência é texto de e-mail.
  queryFn: () =>
    listarModelos(http, { busca: '', tipos: TIPOS_DE_CONTRATO, situacao: 'DISPONIVEL' }),
})
const internos = computed(() => modelosInternos(modelosDisponiveis.data.value ?? []))
const modelo = computed(() => internos.value.find((m) => m.valor === valorModelo.value))
const sugestao = computed(() =>
  associado.value?.temAdesaoAssinada
    ? '“Aditivo de UC”, pois o associado já possui Termo de Adesão assinado.'
    : '“Termo de Adesão”, pois é a primeira contratação do associado.',
)

const conferido = ref(false)
const envio = ref<Envio | null>(null)

const documento = computed(() =>
  modelo.value
    ? `${modelo.value.titulo} — ${ucsSelecionadas.value.map((u) => u.nome).join(', ')}`
    : '',
)
const nomeComTipo = computed(() =>
  associado.value ? `${associado.value.nome} (${associado.value.tipo})` : '',
)
const pendentes = computed(() => associado.value?.documentos.filter((d) => !d.concluido) ?? [])

const resumo = computed(() => {
  const a = associado.value
  if (!a) return []
  const base = [
    { rotulo: 'Associado', valor: nomeComTipo.value },
    { rotulo: 'Situação do cliente', valor: `${a.situacaoCliente} — contratando nova UC` },
    { rotulo: 'UCs selecionadas', valor: String(ucsSelecionadas.value.length) },
  ]
  const modeloCurto = modelo.value ? `${modelo.value.titulo} · v${modelo.value.versao}` : '—'
  if (etapa.value === 2) return [...base, { rotulo: 'Modelo', valor: modeloCurto }]
  if (etapa.value === 3)
    return [
      ...base,
      { rotulo: 'Modelo', valor: modeloCurto },
      { rotulo: 'Desconto', valor: a.condicoes.desconto },
    ]
  const signatarios = { rotulo: 'Signatários', valor: String(a.signatarios.length) }
  if (etapa.value === 4) return [...base, { rotulo: 'Modelo', valor: modeloCurto }, signatarios]
  if (etapa.value === 5)
    return [
      ...base,
      { rotulo: 'Modelo', valor: modeloCurto },
      signatarios,
      { rotulo: 'Páginas', valor: '3' },
    ]
  if (etapa.value === 7)
    return [
      { rotulo: 'Associado', valor: nomeComTipo.value },
      { rotulo: 'Situação do cliente', valor: `${a.situacaoCliente} (inalterada)` },
      { rotulo: 'Situação da assinatura', valor: SELO_ASSINATURA.AGUARDANDO.rotulo },
      { rotulo: 'Próximo passo', valor: 'Acompanhar assinaturas em Contratos' },
    ]
  return base
})

const condicoes = computed(() => {
  const a = associado.value
  if (!a) return []
  return [
    { rotulo: 'Titular', valor: `${a.nome} · ${a.tipo === 'PF' ? 'CPF' : 'CNPJ'} ${a.documento}` },
    {
      rotulo: 'UC incluída',
      valor: ucsSelecionadas.value
        .map((u) => `${u.nome} · UC ${u.numero} · ${a.distribuidora}`)
        .join('; '),
    },
    { rotulo: 'Usina (vínculo cadastral)', valor: a.condicoes.usina },
    {
      rotulo: 'Desconto sobre a tarifa',
      valor: `${a.condicoes.desconto} (proposta ${a.condicoes.proposta})`,
    },
    { rotulo: 'Vigência', valor: a.condicoes.vigencia },
    { rotulo: 'Responsável Em Conta', valor: a.condicoes.responsavel },
  ]
})

const confirmacao = computed(() => {
  const a = associado.value
  if (!a || !modelo.value) return []
  const n = a.signatarios.length
  return [
    { rotulo: 'Documento', valor: documento.value },
    { rotulo: 'Associado', valor: a.nome },
    { rotulo: 'Modelo', valor: `${modelo.value.titulo} · versão ${modelo.value.versao}` },
    { rotulo: 'Signatários', valor: a.signatarios.map((s) => s.nome).join(' · ') },
    {
      rotulo: 'Após o envio',
      valor: `Situação da assinatura: ${SELO_ASSINATURA.AGUARDANDO.rotulo} (0 de ${n})`,
    },
  ]
})

const podeContinuar = computed(() => {
  if (etapa.value === 1) return ucsSelecionadas.value.length > 0
  if (etapa.value === 2) return !!modelo.value
  if (etapa.value === 6) return conferido.value
  return true
})

const rascunho = ref<number | null>(null)
const envioMutacao = useMutation({
  mutationFn: () =>
    enviarParaAssinatura(
      http,
      Number(associado.value!.id),
      modelo.value!.id,
      ucsSelecionadas.value.map((u) => Number(u.id)),
      rascunho.value,
    ),
  onSuccess: (resultado) => {
    envio.value = resultado
    rascunho.value = null
    void queryClient.invalidateQueries({ queryKey: chavesContratos.todos })
    etapa.value = 7
  },
  onError: (erro) => {
    if (erro instanceof EnvioFalhou) rascunho.value = erro.contratoId
    void queryClient.invalidateQueries({ queryKey: chavesContratos.todos })
  },
})
const erroEnvio = computed(() => {
  const erro = envioMutacao.error.value
  if (!erro || erro instanceof EnvioFalhou) return ''
  return describeApiError(erro)
})

/** NC-05: o PDF da prévia com os dados reais, gerado pelo backend sem gravar nada. */
const abrindoPrevia = ref(false)
async function abrirPreviaPdf() {
  if (!associado.value || !modelo.value) return
  abrindoPrevia.value = true
  try {
    const pdf = await previaContrato(http, {
      associadoId: Number(associado.value.id),
      modeloId: modelo.value.id,
      ucIds: ucsSelecionadas.value.map((u) => Number(u.id)),
    })
    window.open(URL.createObjectURL(pdf), '_blank', 'noopener')
  } catch (erro) {
    avisar('Prévia indisponível', describeApiError(erro), undefined, 'erro')
  } finally {
    abrindoPrevia.value = false
  }
}

function continuar() {
  if (!podeContinuar.value) return
  if (etapa.value === 6) envioMutacao.mutate()
  else etapa.value++
}

function voltar() {
  envioMutacao.reset()
  etapa.value--
}

const enviadoEm = computed(() =>
  envio.value
    ? new Intl.DateTimeFormat('pt-BR', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      }).format(envio.value.enviadoEm)
    : '',
)

function verContrato() {
  if (envio.value) void router.push({ name: 'contrato', params: { id: envio.value.contrato.id } })
}

// "Abrir em tela cheia": a própria prévia ocupa a tela (Fullscreen API); Esc volta.
const previa = ref<HTMLElement | null>(null)
function telaCheia() {
  void previa.value?.requestFullscreen?.().catch(() => {})
}

function sair() {
  void router.push({ name: 'contratos' })
}
</script>

<template>
  <main class="pagina-conteudo pagina-assistente">
    <CabecalhoPagina
      variante="assistente"
      titulo="Novo contrato"
      subtitulo="Gere o documento a partir de um modelo interno e envie para assinatura."
    >
      <template #trilha>
        <TrilhaNavegacao
          :itens="[
            { rotulo: 'Associados', para: { name: 'associados' } },
            { rotulo: 'Contratos', para: { name: 'contratos' } },
            { rotulo: 'Novo contrato' },
          ]"
        />
      </template>
    </CabecalhoPagina>

    <IndicadorEtapas :etapas="ETAPAS" :atual="etapa" />

    <div v-if="etapa === 1" class="busca-associado">
      <CampoEntrada
        v-model="busca"
        rotulo="Buscar associado"
        placeholder="Nome ou início do CPF/CNPJ"
        :maximo="100"
      />
      <p v-if="termo.length >= 2 && associados.data.value?.length === 0" role="status">
        Nenhum associado encontrado.
      </p>
    </div>
    <AlertaMensagem v-if="associados.isError.value" tipo="erro">
      Não foi possível carregar os associados.
    </AlertaMensagem>
    <p v-else-if="!associado" class="carregando" role="status">
      Busque o associado pelo nome ou pelo início do CPF/CNPJ.
    </p>
    <div v-else class="conteudo-etapa">
      <!-- NC-01 -->
      <section v-if="etapa === 1" class="cartao-etapa" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Selecione o associado e as UCs</h2>
          <p>O contrato abrange somente as UCs marcadas.</p>
        </div>
        <CampoSelecao
          v-if="associado"
          v-model="idAssociado"
          rotulo="Associado"
          obrigatorio
          :opcoes="
            (associados.data.value ?? []).map((a) => ({
              valor: a.id,
              rotulo: `${a.nome} · ${a.tipo} · ${a.documento}`,
            }))
          "
          ajuda="Nova contratação não altera a situação atual do cliente."
        />
        <fieldset v-if="associado" class="ucs">
          <legend>Unidades consumidoras do associado</legend>
          <label
            v-for="uc in associado.ucs"
            :key="uc.id"
            class="uc"
            :class="{ marcada: ucsMarcadas.includes(uc.id), indisponivel: !uc.disponivel }"
          >
            <input
              v-model="ucsMarcadas"
              type="checkbox"
              :value="uc.id"
              :disabled="!uc.disponivel"
              class="visualmente-oculto"
            />
            <span class="caixa" aria-hidden="true">
              <img v-if="ucsMarcadas.includes(uc.id)" :src="check17Branco" alt="" />
            </span>
            <span class="textos-uc">
              <span class="nome-uc">{{ uc.nome }} · UC {{ uc.numero }}</span>
              <span v-if="!uc.disponivel" class="motivo">Já possui contrato assinado</span>
            </span>
            <SeloContorno :rotulo="SELO_UC[uc.situacao].rotulo" :tom="SELO_UC[uc.situacao].tom" />
          </label>
        </fieldset>
      </section>

      <!-- NC-02 -->
      <section v-else-if="etapa === 2" class="cartao-etapa" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Selecione o modelo interno</h2>
          <p>
            Modelos mantidos no Em Conta. A versão usada fica registrada no documento.
            <RouterLink :to="{ name: 'documentos' }" class="link-documentos"
              >Ver em Documentos</RouterLink
            >
          </p>
        </div>
        <CartaoOpcao
          v-for="m in internos"
          :key="m.valor"
          v-model="valorModelo"
          nome="modelo"
          :valor="m.valor"
          :titulo="m.titulo"
          :descricao="m.descricao"
        />
        <AvisoCaixa tom="info">Sugestão: {{ sugestao }}</AvisoCaixa>
      </section>

      <!-- NC-03 -->
      <section
        v-else-if="etapa === 3"
        class="cartao-etapa cartao-etapa--compacto"
        aria-labelledby="titulo-etapa"
      >
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Confira os dados e as condições comerciais</h2>
          <p>Valores importados da proposta comercial. Ajustes são feitos na proposta.</p>
        </div>
        <ListaDados :itens="condicoes" />
        <AvisoCaixa tom="alerta">
          As condições comerciais vêm da proposta, que ainda não existe no sistema (DP-02): o
          documento sai com esses campos em branco (“—”).
        </AvisoCaixa>
      </section>

      <!-- NC-04 -->
      <section
        v-else-if="etapa === 4"
        class="cartao-etapa cartao-etapa--justo"
        aria-labelledby="titulo-etapa"
      >
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Confira a documentação e os signatários</h2>
          <p>A quantidade de signatários depende do documento e do associado.</p>
        </div>
        <ul class="lista-limpa">
          <li
            v-for="d in associado.documentos"
            :key="d.rotulo"
            class="documento"
            :class="{ pendente: !d.concluido }"
          >
            <img :src="d.concluido ? checkCirculo20 : relogio20" alt="" />
            <span class="rotulo-documento">{{ d.rotulo }}</span>
            <span class="estado-documento">{{ d.concluido ? 'Concluído' : 'Pendente' }}</span>
          </li>
        </ul>
        <AvisoCaixa v-if="pendentes.length" tom="alerta">
          {{ pendentes.length }}
          {{ pendentes.length === 1 ? 'documento pendente' : 'documentos pendentes' }}. O envio é
          permitido, mas a pendência continua registrada no associado.
        </AvisoCaixa>
        <div class="titulo-signatarios">
          <h3>Signatários ({{ associado.signatarios.length }})</h3>
          <BotaoAcao
            :icone="maisCirculo19"
            desabilitado
            title="Inclusão de signatários ainda sem prancha"
          >
            Adicionar signatário
          </BotaoAcao>
        </div>
        <ul class="lista-limpa">
          <LinhaSignatario
            v-for="s in associado.signatarios"
            :key="s.nome"
            :nome="s.nome"
            :papel="s.papel"
            :estado="{ assinou: false, texto: 'Será notificado no envio' }"
          />
        </ul>
      </section>

      <!-- NC-05 -->
      <section
        v-else-if="etapa === 5"
        ref="previa"
        class="cartao-previa"
        aria-label="Prévia do documento"
      >
        <div class="pagina-documento">
          <img :src="plugue29" alt="" />
          <strong class="titulo-documento">
            {{
              modelo?.valor === 'ADITIVO_UC'
                ? 'ADITIVO DE INCLUSÃO DE UNIDADE CONSUMIDORA'
                : modelo?.titulo.toUpperCase()
            }}
          </strong>
          <span class="meta-documento">
            Modelo {{ modelo?.titulo }} · versão {{ modelo?.versao }} · Em Conta Gestão de Energia
          </span>
          <span class="dado-documento">
            Titular: {{ associado.nome }} · {{ associado.tipo === 'PF' ? 'CPF' : 'CNPJ' }}
            {{ associado.documento }}
          </span>
          <span v-for="uc in ucsSelecionadas" :key="uc.id" class="dado-documento">
            UC incluída: {{ uc.nome }} · {{ uc.numero }} · {{ associado.distribuidora }}
          </span>
          <span
            v-for="(largura, i) in [464, 464, 464, 300, 464, 464, 464, 300, 464]"
            :key="i"
            class="linha-texto"
            :style="{ width: `${largura}px` }"
            aria-hidden="true"
          />
          <span class="meta-documento">
            Assinaturas:
            {{
              associado.signatarios
                .map((s) => (s.papel.includes('Em Conta') ? `${s.nome} (Em Conta)` : s.nome))
                .join(' · ')
            }}
          </span>
        </div>
      </section>

      <!-- NC-06 e NC-08 -->
      <section
        v-else-if="etapa === 6"
        class="cartao-etapa cartao-etapa--largo"
        aria-labelledby="titulo-etapa"
      >
        <AvisoCaixa
          v-if="envioMutacao.isError.value && rascunho"
          tom="erro"
          acao="Tentar novamente"
          @acao="envioMutacao.mutate()"
        >
          Não foi possível enviar ao sistema de assinatura. O documento foi mantido como rascunho e
          nada foi enviado aos signatários.
        </AvisoCaixa>
        <AvisoCaixa v-else-if="erroEnvio" tom="erro">{{ erroEnvio }}</AvisoCaixa>
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Confirme o envio para assinatura</h2>
          <p>Os signatários receberão o link do sistema externo de assinatura.</p>
        </div>
        <ListaDados :itens="confirmacao" />
        <CaixaConfirmacao
          v-model="conferido"
          rotulo="Conferi os dados, a prévia e os signatários."
        />
        <AvisoCaixa tom="info">
          Enviar para assinatura não ativa o associado nem comprova rateio. A situação do cliente
          continua “{{ associado.situacaoCliente }}”.
        </AvisoCaixa>
      </section>

      <!-- NC-07 -->
      <section
        v-else-if="etapa === 7 && envio"
        class="cartao-etapa cartao-etapa--resultado"
        aria-labelledby="titulo-etapa"
      >
        <AvisoCaixa tom="sucesso">
          Documento gerado e enviado para assinatura do associado. A Em Conta assina em seguida.
        </AvisoCaixa>
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">{{ envio.contrato.documento }}</h2>
          <p>{{ associado.nome }} · enviado em {{ enviadoEm }}</p>
        </div>
        <div class="situacao-envio">
          <SeloEstado
            :rotulo="SELO_ASSINATURA.AGUARDANDO.rotulo"
            :tom="SELO_ASSINATURA.AGUARDANDO.tom"
            :icone="SELO_ASSINATURA.AGUARDANDO.icone"
          />
          <span>0 de {{ associado.signatarios.length }} signatários</span>
        </div>
        <ul class="lista-limpa">
          <LinhaSignatario
            v-for="s in associado.signatarios"
            :key="s.nome"
            :nome="s.nome"
            :papel="s.papel"
            :estado="{ assinou: false, texto: SELO_ASSINATURA.AGUARDANDO.rotulo }"
          />
        </ul>
        <div class="acoes-resultado">
          <BotaoAcao :icone="copiar19" @click="verContrato">Ver contrato</BotaoAcao>
          <BotaoAcao :icone="arquivo19" :para="{ name: 'contratos' }">Ver em Contratos</BotaoAcao>
        </div>
      </section>

      <div v-if="etapa === 5" class="coluna-lateral">
        <aside class="cartao-resumo" aria-labelledby="titulo-resumo">
          <h2 id="titulo-resumo">Resumo</h2>
          <ListaDados :itens="resumo" />
        </aside>
        <BotaoAcao
          :icone="arquivo19"
          class="largura-total"
          :desabilitado="abrindoPrevia"
          @click="abrirPreviaPdf"
        >
          Abrir PDF da prévia
        </BotaoAcao>
        <BotaoAcao :icone="externo19" class="largura-total" @click="telaCheia">
          Abrir em tela cheia
        </BotaoAcao>
      </div>
      <aside v-else-if="etapa !== 6" class="cartao-resumo" aria-labelledby="titulo-resumo">
        <h2 id="titulo-resumo">Resumo</h2>
        <ListaDados :itens="resumo" />
      </aside>
    </div>

    <div class="acoes-assistente">
      <BotaoAcao variante="texto" :icone="fechar19" @click="sair">Cancelar</BotaoAcao>
      <span class="espaco" />
      <BotaoAcao
        v-if="etapa > 1 && etapa < 7"
        :icone="setaEsquerda19"
        :desabilitado="envioMutacao.isPending.value"
        @click="voltar"
      >
        Voltar
      </BotaoAcao>
      <BotaoAcao
        v-if="etapa === 7"
        variante="primario"
        :icone="check19Branco"
        :para="{ name: 'contratos' }"
      >
        Concluir
      </BotaoAcao>
      <BotaoAcao
        v-else-if="etapa === 6"
        variante="primario"
        :icone="envioMutacao.isError.value ? atualizar19 : enviar19"
        :desabilitado="!podeContinuar || envioMutacao.isPending.value"
        @click="continuar"
      >
        {{ envioMutacao.isError.value ? 'Tentar novamente' : 'Enviar para assinatura' }}
      </BotaoAcao>
      <BotaoAcao
        v-else
        variante="primario"
        :icone="setaDireita19"
        :desabilitado="!podeContinuar"
        @click="continuar"
      >
        Continuar
      </BotaoAcao>
    </div>
  </main>
</template>

<style scoped>
.busca-associado {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 560px;
}

.pagina-assistente {
  gap: 16px;
}

.conteudo-etapa {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.cartao-etapa,
.cartao-resumo,
.cartao-previa {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
  line-height: normal;
}

.cartao-etapa {
  flex: 1 0 0;
  gap: 14px;
  min-width: 0;
  padding: 20px 22px;
}

.cartao-etapa--compacto {
  gap: 6px;
}

.cartao-etapa--justo {
  gap: 4px;
}

.cartao-etapa--largo {
  padding: 22px 24px;
}

.cartao-etapa--resultado {
  gap: 12px;
  padding: 22px 24px;
}

.titulo-etapa {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.titulo-etapa h2 {
  margin: 0;
  font-size: 19px;
  font-weight: 600;
  line-height: normal;
}

.titulo-etapa p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.ucs {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  border: none;
}

.ucs legend {
  margin-bottom: 14px;
  padding: 0;
  font-size: 14px;
  font-weight: 500;
}

.uc {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  font-size: inherit;
  font-weight: inherit;
  cursor: pointer;
}

.uc.marcada {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
}

.uc.indisponivel {
  opacity: 0.7;
  cursor: not-allowed;
}

.uc:has(input:focus-visible) {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.caixa {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 22px;
  height: 22px;
  border: 1px solid var(--cor-texto-3);
  border-radius: 5px;
  background: var(--cor-superficie);
}

/* Verde-azulado da caixa marcada: valor literal do quadro NC-01 (sem variável no protótipo). */
.marcada .caixa {
  border-color: #1e9e8a;
  background: #1e9e8a;
}

.caixa img {
  display: block;
}

.textos-uc {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.nome-uc {
  font-size: 14px;
  font-weight: 500;
}

.indisponivel .nome-uc {
  color: var(--cor-texto-2);
}

.motivo {
  color: var(--cor-texto-3);
  font-size: 12px;
  font-weight: 400;
}

/* Na prancha os itens são filhos diretos do cartão: a lista herda o intervalo dele. */
.lista-limpa {
  display: flex;
  flex-direction: column;
  gap: inherit;
  margin: 0;
  padding: 0;
  list-style: none;
}

.documento {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
}

.documento img {
  display: block;
  flex-shrink: 0;
}

.rotulo-documento {
  flex: 1 0 0;
  font-size: 14px;
}

.estado-documento {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.pendente .rotulo-documento,
.pendente .estado-documento {
  color: var(--cor-texto-2);
}

.titulo-signatarios {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
}

.titulo-signatarios h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  line-height: normal;
}

.cartao-previa {
  flex: 1 0 0;
  align-items: center;
  overflow: auto;
  min-width: 0;
  padding: 20px 22px;
  background: var(--cor-superficie-2);
}

/* Folha de demonstração: cores literais do quadro NC-05 (o papel não muda com o tema). */
.pagina-documento {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
  box-sizing: border-box;
  width: 560px;
  padding: 40px 48px;
  border: 1px solid #e8ece9;
  background: #fff;
  box-shadow: var(--sombra-cartao);
  color: #1e2420;
}

.pagina-documento img {
  display: block;
}

.titulo-documento {
  font-size: 15px;
  font-weight: 700;
}

.meta-documento {
  color: #7a817c;
  font-size: 11px;
}

.dado-documento {
  font-size: 12px;
}

.linha-texto {
  height: 7px;
  border-radius: 3px;
  background: #e3e6e3;
}

.coluna-lateral {
  display: flex;
  flex: 0 0 400px;
  flex-direction: column;
  gap: 16px;
}

.cartao-resumo {
  flex-shrink: 0;
  box-sizing: border-box;
  width: 400px;
  padding: 18px 20px;
}

.cartao-resumo h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  line-height: normal;
}

.largura-total {
  width: 100%;
  box-sizing: border-box;
}

.situacao-envio {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.acoes-resultado {
  display: flex;
  gap: 10px;
  padding-top: 6px;
}

.acoes-assistente {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 4px;
}

.espaco {
  flex: 1 0 0;
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
}

.link-documentos {
  color: var(--cor-destaque-forte);
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
}
</style>
