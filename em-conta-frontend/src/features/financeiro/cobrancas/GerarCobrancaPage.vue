<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import alerta20 from '@/shared/assets/figma/alerta-20-erro.svg'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-destaque.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-destaque.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import carregando22 from '@/shared/assets/figma/carregando-22-info.svg'
import check17 from '@/shared/assets/figma/check-17-branco.svg'
import check18 from '@/shared/assets/figma/check-18-branco.svg'
import checkCirculo20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import checkCirculo22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import codigoBarras20 from '@/shared/assets/figma/codigo-barras-20-texto.svg'
import copiar18 from '@/shared/assets/figma/copiar-18-destaque.svg'
import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import fatura19 from '@/shared/assets/figma/fatura-19-branco.svg'
import fatura19Texto from '@/shared/assets/figma/fatura-19-texto.svg'
import fechar19 from '@/shared/assets/figma/fechar-19-texto.svg'
import pix20 from '@/shared/assets/figma/pix-20-texto.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import relogio22 from '@/shared/assets/figma/relogio-22-texto3.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'
import x22 from '@/shared/assets/figma/x-circulo-22-erro.svg'
import { modoSimulado } from '@/features/associados/simulacao.mock'
import {
  chavesFaturas,
  faturasDemo,
  vincularCobranca,
  type Fatura,
} from '@/features/financeiro/faturas/faturas.mock'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import IndicadorEtapas from '@/shared/components/IndicadorEtapas.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  ASSOCIADOS_COBRANCA,
  associadoCobranca,
  chavesCobrancas,
  cobrancaExistente,
  cobrancasDemo,
  concluirEmissao,
  DESCONTO_DEMO,
  disponibilizar,
  emitirCobranca,
  falharEmissao,
  reenviarEmissao,
  ROTULOS_SITUACAO,
  valorDaRegra,
  vencimentoSugerido,
} from './cobrancas.mock'
import JanelaDisponibilizar from './JanelaDisponibilizar.vue'

/**
 * Gerar cobrança (GC-01, GC-03, GC-05 e GC-07 lidos pelo MCP figma; GC-02, GC-04, GC-06 e GC-08
 * pelo PDF): associado, UCs e competência → base de cálculo → revisão → emissão pelo sistema
 * externo. Uma cobrança por associado, UC e competência (GC-02 bloqueia a duplicidade); impeditivos
 * travam a etapa 2 (GC-04, simulado com `?simular=endereco-ausente`); a emissão leva alguns
 * segundos na demonstração e `?simular=falha-emissao` mostra a falha (GC-08). Aberto de uma fatura
 * (`?fatura=`), já vem com ela escolhida e a vincula à cobrança gerada.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()

const ETAPAS = ['Associado e competência', 'Base de cálculo', 'Revisão', 'Emissão']
const COMPETENCIAS = ['10/2026', '09/2026', '08/2026']
const etapa = ref(1)

const origem = computed<Fatura | undefined>(() =>
  faturasDemo().find((f) => f.id === Number(route.query.fatura)),
)
const associado = ref(origem.value?.associado ?? '')
const competencia = ref(origem.value?.competencia ?? '09/2026')
const marcadas = ref<string[]>(origem.value ? [origem.value.uc] : [])
const conferido = ref(false)

const cadastro = computed(() => associadoCobranca(associado.value))
const existente = computed(() =>
  associado.value ? cobrancaExistente(associado.value, competencia.value) : undefined,
)
const faturaDaUc = (uc: string) =>
  faturasDemo().find(
    (f) => f.uc === uc && f.competencia === competencia.value && f.associado === associado.value,
  )

/** Situação de cada UC do associado na competência: apta, duplicada ou sem base para cobrar. */
const ucs = computed(() =>
  (cadastro.value?.ucs ?? []).map((u) => {
    const f = faturaDaUc(u.uc)
    const duplicada = !!existente.value?.ucs.some((x) => x.uc === u.uc)
    const apta = !duplicada && !!f && f.conferencia === 'CONFERIDA' && f.semCobranca === 'APTA'
    const motivo = duplicada
      ? `Já possui cobrança na competência ${competencia.value}`
      : apta
        ? `${f!.codigo} conferida · base da cobrança`
        : !f
          ? `Sem fatura da concessionária na competência ${competencia.value}`
          : f.conferencia !== 'CONFERIDA'
            ? `${f.codigo} ainda não conferida`
            : f.semCobranca === 'A_DEFINIR'
              ? `${f.codigo} · valor Em Conta a definir`
              : `${f.codigo} sem cobrança a gerar`
    return { ...u, fatura: f, duplicada, apta, motivo }
  }),
)
watch([associado, competencia], () => {
  marcadas.value = ucs.value.filter((u) => u.apta || u.duplicada).map((u) => u.uc)
})
const escolhidas = computed(() => ucs.value.filter((u) => marcadas.value.includes(u.uc)))
const podeContinuar1 = computed(
  () => !!cadastro.value && !existente.value && escolhidas.value.some((u) => u.apta),
)

// Etapa 2: base de cálculo e impeditivos.
const faturasBase = computed(() => escolhidas.value.flatMap((u) => (u.fatura ? [u.fatura] : [])))
const energia = computed(() =>
  faturasBase.value.reduce((s, f) => s + (f.energiaCompensada ?? 0), 0),
)
const valorConta = computed(() => faturasBase.value.reduce((s, f) => s + f.valor, 0))
const semEndereco = computed(() => modoSimulado() === 'endereco-ausente')
const impeditivos = computed(() => [
  { texto: 'UC habilitada para faturamento (situação operacional registrada)', ok: true },
  { texto: 'Usina vinculada e compensação registrada na fatura', ok: energia.value > 0 },
  { texto: 'Fatura da concessionária capturada', ok: faturasBase.value.length > 0 },
  { texto: 'Desconto e regra de cobrança definidos', ok: true },
  semEndereco.value
    ? {
        texto:
          'Endereço do pagador ausente — exigido para o boleto (a confirmar na integração, DP-12)',
        ok: false,
      }
    : { texto: 'Dados do pagador (nome, CPF e endereço)', ok: true },
])
const incompletas = computed(() =>
  cadastro.value && !cadastro.value.email
    ? ['E-mail do associado não informado — afeta apenas o envio por e-mail']
    : [],
)
const podeContinuar2 = computed(() => impeditivos.value.every((i) => i.ok))

// Etapa 3: composição e vencimento.
const valor = computed(() => valorDaRegra(energia.value))
const vencimento = computed(() =>
  vencimentoSugerido(competencia.value, cadastro.value?.diaVencimento ?? 10),
)
const codigosOrigem = computed(() => faturasBase.value.map((f) => f.codigo).join(', '))

// Etapa 4: emissão (a cobrança criada vive no mock; a tela acompanha pela lista).
const idCobranca = ref<number | null>(null)
const versao = ref(0)
const cobranca = computed(() => {
  void versao.value
  return cobrancasDemo().find((c) => c.id === idCobranca.value)
})
let tentativas = 0

async function recarregar() {
  versao.value++
  await queryClient.invalidateQueries({ queryKey: chavesCobrancas.todas })
  await queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
}
function aguardarRetorno(id: number) {
  setTimeout(() => {
    tentativas++
    if (modoSimulado() === 'falha-emissao' && tentativas === 1) falharEmissao(id)
    else concluirEmissao(id, vencimento.value)
    void recarregar()
  }, 2500)
}
async function gerar() {
  const a = cadastro.value
  if (!a) return
  const nova = emitirCobranca({
    associado: a,
    ucs: escolhidas.value.map(({ nome, uc }) => ({ nome, uc })),
    competencia: competencia.value,
    valor: valor.value,
    faturaOrigem: faturasBase.value[0]?.codigo ?? null,
    vencimento: vencimento.value,
  })
  for (const f of faturasBase.value) vincularCobranca(f.id, nova.codigo)
  idCobranca.value = nova.id
  etapa.value = 4
  await recarregar()
  aguardarRetorno(nova.id)
}
async function tentarDeNovo() {
  if (!idCobranca.value) return
  reenviarEmissao(idCobranca.value)
  await recarregar()
  aguardarRetorno(idCobranca.value)
}

const disponibilizarAberta = ref(false)
async function aoDisponibilizar(canais: string[]) {
  if (!idCobranca.value) return
  disponibilizar(idCobranca.value, canais)
  await recarregar()
  avisar('Envio confirmado', 'Registro adicionado ao histórico (demonstração).')
}

function cancelar() {
  if (origem.value && etapa.value < 4)
    void router.push({ name: 'fatura', params: { id: origem.value.id } })
  else void router.push({ name: 'cobrancas' })
}
function baixar() {
  avisar(
    'Download iniciado',
    'Arquivo demonstrativo — nenhum documento real é baixado.',
    undefined,
    'info',
  )
}
function copiar(meio: string) {
  avisar(`Código do ${meio} copiado`, undefined, undefined, 'info')
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const opcoesAssociado = [
  { valor: '', rotulo: 'Selecione o associado' },
  ...ASSOCIADOS_COBRANCA.map((a) => ({
    valor: a.nome,
    rotulo: `${a.nome} · ${a.tipo} · ${a.documento}`,
  })),
]
const ucsTexto = computed(() =>
  escolhidas.value.length
    ? `${escolhidas.value.length} · ${escolhidas.value.map((u) => `${u.nome} · UC ${u.uc}`).join(', ')}`
    : '—',
)
const ICONE_PASSO = {
  CONCLUIDO: checkCirculo22,
  FALHA: x22,
  PENDENTE: relogio22,
  ANDAMENTO: carregando22,
}
const SUBTITULO_EMISSAO: Record<string, string> = {
  PROCESSANDO: 'Registrada no Em Conta — aguardando o sistema externo.',
  FALHA: 'A cobrança foi registrada, mas o sistema externo não concluiu a emissão.',
}
</script>

<template>
  <main class="pagina-gerar">
    <header class="cabecalho">
      <TrilhaNavegacao
        :itens="[
          { rotulo: 'Financeiro', para: { name: 'faturas' } },
          { rotulo: 'Cobranças', para: { name: 'cobrancas' } },
          { rotulo: 'Gerar cobrança' },
        ]"
      />
      <h1>Gerar cobrança</h1>
      <p>
        A emissão é concluída pelo sistema externo; acompanhe o retorno antes de disponibilizar ao
        associado.
      </p>
    </header>

    <IndicadorEtapas :etapas="ETAPAS" :atual="etapa" grande />

    <div class="conteudo">
      <!-- GC-01 e GC-02 -->
      <section v-if="etapa === 1" class="cartao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Selecione o associado, as UCs e a competência</h2>
          <p>Uma cobrança por associado, UC e competência — duplicidades são bloqueadas.</p>
        </div>
        <CampoSelecao
          v-model="associado"
          rotulo="Associado"
          obrigatorio
          :opcoes="opcoesAssociado"
        />
        <div v-if="origem" class="origem">
          <span>
            <small>Fatura de origem</small>
            <strong>
              {{ origem.codigo }} · UC {{ origem.uc }} · {{ origem.competencia }} · v1 · conferida
            </strong>
          </span>
          <RouterLink :to="{ name: 'fatura', params: { id: origem.id } }">Ver fatura</RouterLink>
        </div>
        <CampoEscolhaFiltro
          v-model="competencia"
          rotulo="Competência"
          formulario
          :icone="calendario19"
          :opcoes="COMPETENCIAS.map((c) => ({ valor: c, rotulo: c }))"
        />
        <template v-if="cadastro">
          <p class="rotulo-ucs">Unidades consumidoras</p>
          <label
            v-for="u in ucs"
            :key="u.uc"
            class="uc"
            :class="{ marcada: marcadas.includes(u.uc), indisponivel: !u.apta && !u.duplicada }"
          >
            <input
              v-model="marcadas"
              type="checkbox"
              class="visualmente-oculto"
              :value="u.uc"
              :disabled="!u.apta"
            />
            <span class="caixa-uc" aria-hidden="true">
              <img
                v-if="marcadas.includes(u.uc)"
                :src="check17"
                alt=""
                width="16.8"
                height="16.8"
              />
            </span>
            <span class="textos-uc">
              <strong>{{ u.nome }} · UC {{ u.uc }}</strong>
              <span>{{ u.motivo }}</span>
            </span>
          </label>
        </template>
        <AvisoCaixa v-if="existente" tom="erro" compacto>
          Já existe a cobrança {{ existente.codigo }} para {{ existente.associado }}, UC
          {{ existente.ucs.map((u) => u.uc).join(', ') }}, competência {{ competencia }}. Não é
          possível gerar outra para o mesmo contexto.
          <template #acao>
            <RouterLink :to="{ name: 'cobranca', params: { id: existente.id } }" class="link-aviso">
              Abrir {{ existente.codigo }}
            </RouterLink>
          </template>
        </AvisoCaixa>
      </section>

      <!-- GC-03 e GC-04 -->
      <section v-else-if="etapa === 2" class="cartao cartao--base" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Confira os dados e a base de cálculo</h2>
          <p>Dados disponíveis no sistema. Ajustes são feitos na origem (UC, regra ou fatura).</p>
        </div>
        <dl class="pares">
          <div>
            <dt>Fatura da concessionária</dt>
            <dd>
              {{ faturasBase.map((f) => `${f.codigo} · v1 · conferida · UC ${f.uc}`).join('; ') }}
            </dd>
          </div>
          <div>
            <dt>Energia compensada</dt>
            <dd>{{ energia }} kWh (conforme fatura)</dd>
          </div>
          <div>
            <dt>Valor da conta da concessionária</dt>
            <dd>{{ moeda(valorConta) }} — informativo, paga separadamente</dd>
          </div>
          <div>
            <dt>Desconto contratado</dt>
            <dd>{{ DESCONTO_DEMO * 100 }}% (cadastro da UC)</dd>
          </div>
          <div>
            <dt>Regra de cobrança</dt>
            <dd>Regra padrão — associados PF (configurada)</dd>
          </div>
          <div>
            <dt>Meios de pagamento</dt>
            <dd>Boleto e Pix · emitidos pela Solução 360</dd>
          </div>
        </dl>
        <p class="subtitulo">Impeditivos para emissão</p>
        <ul class="checklist">
          <li v-for="i in impeditivos" :key="i.texto" :class="{ erro: !i.ok }">
            <img :src="i.ok ? checkCirculo20 : alerta20" alt="" width="20.4" height="20.4" />
            <span>{{ i.texto }}</span>
            <strong>{{ i.ok ? 'Concluído' : 'Erro' }}</strong>
          </li>
        </ul>
        <template v-if="incompletas.length">
          <p class="subtitulo">Informações incompletas — não impedem a emissão</p>
          <ul class="checklist">
            <li v-for="i in incompletas" :key="i" class="pendente">
              <img :src="relogio20" alt="" width="20.4" height="20.4" />
              <span>{{ i }}</span>
              <strong>Pendente</strong>
            </li>
          </ul>
        </template>
        <p class="nota">
          A situação “Ativo” do associado não é pré-requisito: ela só passa a valer após a 1ª fatura
          acima de R$ 0,00.
        </p>
        <AvisoCaixa v-if="!podeContinuar2" tom="erro" compacto>
          Complete o endereço do associado para continuar. Nenhuma cobrança foi criada.
          <template #acao>
            <RouterLink :to="{ name: 'pendencias' }" class="link-aviso">
              Corrigir cadastro
            </RouterLink>
          </template>
        </AvisoCaixa>
      </section>

      <!-- GC-05 -->
      <section
        v-else-if="etapa === 3"
        class="cartao cartao--revisao"
        aria-labelledby="titulo-etapa"
      >
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">Revise a composição</h2>
          <p>Valores calculados pela regra de cobrança configurada.</p>
        </div>
        <dl class="composicao">
          <div>
            <dt>
              Valor da energia compensada
              <span
                >Base: fatura {{ competencia }} · desconto contratado aplicado conforme regra</span
              >
            </dt>
            <dd>{{ moeda(valor) }}</dd>
          </div>
          <div>
            <dt>
              Juros e multa
              <span>Não se aplicam na emissão</span>
            </dt>
            <dd class="ajuste">{{ moeda(0) }}</dd>
          </div>
          <div class="total">
            <dt>Total da cobrança</dt>
            <dd>{{ moeda(valor) }}</dd>
          </div>
        </dl>
        <dl class="pares">
          <div>
            <dt>Vencimento</dt>
            <dd>
              {{ vencimento }} — sugerido pela data preferencial do associado (dia
              {{ cadastro?.diaVencimento }}) · editável
            </dd>
          </div>
          <div>
            <dt>Modelo do documento</dt>
            <dd>Fatura Em Conta · versão 2 (versão preservada na emissão)</dd>
          </div>
          <div>
            <dt>Dados de origem</dt>
            <dd>{{ codigosOrigem }} v1 — versão preservada na cobrança</dd>
          </div>
          <div>
            <dt>Após gerar</dt>
            <dd>Envio ao sistema externo para emissão de boleto e Pix</dd>
          </div>
        </dl>
        <label class="conferido">
          <input v-model="conferido" type="checkbox" class="visualmente-oculto" />
          <span class="caixa-conferido" :class="{ marcada: conferido }" aria-hidden="true">
            <img v-if="conferido" :src="check18" alt="" width="18" height="18" />
          </span>
          Conferi associado, UC, competência e composição.
        </label>
        <AvisoCaixa tom="info" compacto>
          Gerar a cobrança não a disponibiliza ao associado: a disponibilização só é liberada após o
          retorno dos meios de pagamento.
        </AvisoCaixa>
      </section>

      <!-- GC-06, GC-07 e GC-08 -->
      <section v-else-if="cobranca" class="cartao cartao--emissao" aria-labelledby="titulo-etapa">
        <div class="titulo-etapa">
          <h2 id="titulo-etapa">{{ cobranca.codigo }} · {{ cobranca.associado }}</h2>
          <p>
            {{
              SUBTITULO_EMISSAO[cobranca.situacao] ??
              'Documento e meios de pagamento retornados pela integração.'
            }}
          </p>
        </div>
        <AvisoCaixa v-if="cobranca.situacao === 'FALHA'" tom="erro" compacto>
          {{ cobranca.aviso?.texto }}
        </AvisoCaixa>
        <AvisoCaixa
          v-else-if="cobranca.situacao === 'AGUARDANDO' && !cobranca.disponibilizacao"
          tom="sucesso"
          compacto
        >
          Emissão concluída. A fatura ainda não foi enviada ao associado.
        </AvisoCaixa>
        <ol class="passos" aria-live="polite">
          <li
            v-for="p in cobranca.historico"
            :key="p.titulo + p.detalhe"
            :class="`passo--${p.estado}`"
          >
            <img :src="ICONE_PASSO[p.estado]" alt="" width="21.6" height="21.6" />
            <span>
              <strong>{{ p.titulo }}</strong>
              <span>{{ p.detalhe }}</span>
            </span>
          </li>
        </ol>
        <template v-if="cobranca.situacao === 'AGUARDANDO'">
          <div class="meios">
            <div v-for="m in cobranca.meios" :key="m.tipo" class="meio">
              <span class="cabeca-meio">
                <img
                  :src="m.tipo === 'Boleto' ? codigoBarras20 : pix20"
                  alt=""
                  width="20.4"
                  height="20.4"
                />
                {{ m.tipo }}
              </span>
              <span class="codigo-meio">{{ m.codigo }}</span>
              <span class="rodape-meio">
                {{ m.validade }}
                <span class="espaco" />
                <button
                  type="button"
                  :aria-label="`Copiar código do ${m.tipo}`"
                  @click="copiar(m.tipo)"
                >
                  <img :src="copiar18" alt="" width="18" height="18" />
                </button>
                <button type="button" :aria-label="`Baixar ${m.tipo}`" @click="baixar">
                  <img :src="baixar18" alt="" width="18" height="18" />
                </button>
              </span>
            </div>
          </div>
          <button type="button" class="documento" @click="baixar">
            <img :src="arquivo19" alt="" width="19.2" height="19.2" />
            <span>fatura-{{ cobranca.codigo }}.pdf · documento final pronto</span>
            <img :src="baixar19" alt="Baixar" width="19.2" height="19.2" />
          </button>
        </template>
      </section>

      <aside class="cartao contexto" aria-labelledby="titulo-contexto">
        <h2 id="titulo-contexto">Contexto</h2>
        <dl class="pares">
          <div>
            <dt>Associado</dt>
            <dd>{{ cadastro ? `${cadastro.nome} (${cadastro.tipo})` : '—' }}</dd>
          </div>
          <div>
            <dt>UCs</dt>
            <dd>{{ ucsTexto }}</dd>
          </div>
          <div>
            <dt>Competência</dt>
            <dd>{{ competencia }}</dd>
          </div>
          <div v-if="origem">
            <dt>Fatura de origem</dt>
            <dd>{{ origem.codigo }} · v1 · conferida</dd>
          </div>
          <div v-if="cobranca">
            <dt>Situação</dt>
            <dd>{{ ROTULOS_SITUACAO[cobranca.situacao] }}</dd>
          </div>
          <div v-else>
            <dt>Cobrança existente</dt>
            <dd>
              {{
                existente
                  ? `${existente.codigo} · ${ROTULOS_SITUACAO[existente.situacao]}`
                  : 'Nenhuma para este contexto'
              }}
            </dd>
          </div>
        </dl>
      </aside>
    </div>

    <footer class="acoes">
      <BotaoAcao variante="texto" :icone="fechar19" @click="cancelar">Cancelar</BotaoAcao>
      <RouterLink
        v-if="etapa === 4 && origem && cobranca?.situacao === 'AGUARDANDO'"
        :to="{ name: 'fatura', params: { id: origem.id } }"
        class="voltar-origem"
      >
        Voltar à fatura de origem
      </RouterLink>
      <span class="espaco" />
      <template v-if="etapa === 1">
        <BotaoAcao
          variante="primario"
          :icone="setaDireita19"
          :desabilitado="!podeContinuar1"
          @click="etapa = 2"
        >
          Continuar
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 2">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 1">Voltar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="setaDireita19"
          :desabilitado="!podeContinuar2"
          @click="etapa = 3"
        >
          Continuar
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 3">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 2">Voltar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="fatura19" :desabilitado="!conferido" @click="gerar">
          Gerar cobrança
        </BotaoAcao>
      </template>
      <template v-else-if="cobranca">
        <BotaoAcao
          v-if="cobranca.situacao === 'PROCESSANDO'"
          :icone="fatura19Texto"
          :para="{ name: 'cobranca', params: { id: cobranca.id } }"
        >
          Ir para a cobrança
        </BotaoAcao>
        <template v-else>
          <BotaoAcao
            :icone="fatura19Texto"
            :para="{ name: 'cobranca', params: { id: cobranca.id } }"
          >
            Ver cobrança
          </BotaoAcao>
          <BotaoAcao
            v-if="cobranca.situacao === 'FALHA'"
            variante="primario"
            :icone="atualizar19"
            @click="tentarDeNovo"
          >
            Tentar novamente
          </BotaoAcao>
          <BotaoAcao
            v-else
            variante="primario"
            :icone="enviar19"
            :desabilitado="!!cobranca.disponibilizacao"
            @click="disponibilizarAberta = true"
          >
            Disponibilizar ao associado
          </BotaoAcao>
        </template>
      </template>
    </footer>
    <p class="nota-dados">Dados ilustrativos</p>

    <JanelaDisponibilizar
      v-if="cadastro && cobranca"
      v-model:aberta="disponibilizarAberta"
      :codigo="cobranca.codigo"
      :associado="cadastro"
      @confirmar="aoDisponibilizar"
    />
  </main>
</template>

<style scoped>
.pagina-gerar {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

/* Page Header (GC-01): trilha de 13 px, título de 32 px Bold e o subtítulo de 15 px. */
.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cabecalho :deep(.trilha-navegacao a) {
  color: var(--cor-destaque);
}

.cabecalho h1 {
  margin: 0;
  font-size: 32px;
  font-weight: 700;
}

.cabecalho p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.conteudo {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

/* Cartões: 20 × 22 px (o de contexto, 18 × 20), raio de 14 px e a sombra 0 3 14. */
.cartao {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 14px;
  box-sizing: border-box;
  min-width: 0;
  margin: 0;
  padding: 20px 22px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.cartao--base {
  gap: 10px;
}

.cartao--revisao {
  gap: 0;
}

.cartao--revisao > * + * {
  margin-top: 10px;
}

.cartao--revisao > .composicao + .pares {
  margin-top: 12px;
}

.cartao--emissao {
  gap: 8px;
}

.contexto {
  flex: 0 0 400px;
  gap: 0;
  padding: 18px 20px;
}

.contexto h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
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
}

.titulo-etapa p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

/* "Fatura de origem (seleção)": verde-claro com borda, 12 × 14 px, raio de 8 px. */
.origem {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid var(--cor-destaque-borda);
  border-radius: 8px;
  background: var(--cor-destaque-suave);
}

.origem span {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
}

.origem small {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.origem strong {
  font-size: 14px;
  font-weight: 600;
}

.origem a,
.voltar-origem {
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.rotulo-ucs,
.subtitulo {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

/* UC: borda e raio de 8 px, 12 × 14 px; marcada em verde-claro com a caixa verde-azulada. */
.uc {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  cursor: pointer;
}

.uc.marcada {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
}

.uc.indisponivel {
  cursor: default;
  opacity: 0.6;
}

.uc:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.caixa-uc {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 22px;
  height: 22px;
  border: 1px solid var(--cor-borda);
  border-radius: 5px;
  background: var(--cor-superficie);
}

.marcada .caixa-uc {
  border-color: #1e9e8a;
  background: #1e9e8a;
}

.caixa-uc img {
  display: block;
}

.textos-uc {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.textos-uc strong {
  font-size: 14px;
  font-weight: 500;
}

.textos-uc span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.link-aviso {
  color: var(--cor-erro);
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  white-space: nowrap;
}

/* Linhas rótulo/valor: 9 px, borda inferior (menos na última); rótulo de 200 px. */
.pares {
  margin: 0;
}

.pares div {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.pares div:last-child {
  border-bottom: none;
}

.pares dt {
  flex: 0 0 200px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.pares dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.checklist {
  margin: 0;
  padding: 0;
  list-style: none;
}

.checklist li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  font-size: 14px;
}

.checklist img {
  display: block;
  flex-shrink: 0;
}

.checklist span {
  flex: 1 0 0;
}

.checklist strong {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.checklist .erro strong {
  color: var(--cor-erro);
}

.checklist .pendente span,
.checklist .pendente strong {
  color: var(--cor-texto-2);
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-style: italic;
}

.composicao {
  margin: 10px 0 0;
}

.composicao div {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.composicao dt {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
  font-size: 14px;
}

.composicao dt span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.composicao dd {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.composicao dd.ajuste {
  color: var(--cor-alerta);
}

.composicao .total {
  padding: 12px 0;
  border-top: 1.5px solid var(--cor-texto);
  border-bottom: none;
}

.composicao .total dt {
  font-size: 15px;
  font-weight: 600;
}

.composicao .total dd {
  font-size: 17px;
  font-weight: 700;
}

/* Checkbox de conferência: caixa de 26 px, raio de 5 px, 14 px até o texto de 17 px. */
.conferido {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 17px;
  cursor: pointer;
}

.caixa-conferido {
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 26px;
  height: 26px;
  border: 1.5px solid var(--cor-borda-forte, #c9d1cb);
  border-radius: 5px;
  background: var(--cor-superficie);
}

.caixa-conferido.marcada {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque);
}

.conferido:focus-within .caixa-conferido {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.passos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.passos li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
}

.passos img {
  display: block;
  flex-shrink: 0;
}

.passo--ANDAMENTO img {
  animation: girar 1.2s linear infinite;
}

@keyframes girar {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .passo--ANDAMENTO img {
    animation: none;
  }
}

.passos li > span {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.passos strong {
  font-size: 14px;
  font-weight: 500;
}

.passos li > span > span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.passo--PENDENTE strong {
  color: var(--cor-texto-2);
  font-weight: 400;
}

.passo--FALHA li > span > span,
.passo--FALHA span span {
  color: var(--cor-erro);
}

.meios {
  display: flex;
  gap: 12px;
}

.meio {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.cabeca-meio {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
}

.cabeca-meio img,
.rodape-meio img,
.documento img {
  display: block;
}

.codigo-meio {
  font-size: 12px;
}

.rodape-meio {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.rodape-meio button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.documento {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: none;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-align: left;
  cursor: pointer;
}

.documento span {
  flex: 1 0 0;
}

.acoes {
  display: flex;
  align-items: center;
  gap: 12px;
}

.espaco {
  flex: 1 0 0;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
