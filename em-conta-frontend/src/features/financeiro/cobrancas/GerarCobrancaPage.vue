<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import alerta20 from '@/shared/assets/figma/alerta-20-erro.svg'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-destaque.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-destaque.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import carregando22 from '@/shared/assets/figma/carregando-22-info.svg'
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
import { useHttpClient } from '@/app/injection'
import { competenciasRecentes } from '@/features/financeiro/faturas/faturas-api'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CampoSelecao from '@/shared/components/CampoSelecao.vue'
import CampoTexto from '@/shared/components/CampoTexto.vue'
import IndicadorEtapas from '@/shared/components/IndicadorEtapas.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'
import { ApiError } from '@/shared/api/http-client'

import {
  chavesCobrancas,
  contextoCobranca,
  disponibilizar,
  emitirCobranca,
  novaTentativa,
  obterCobranca,
  ROTULOS_SITUACAO,
  ucsDoLote,
  urlPdf,
} from './cobrancas-api'
import JanelaDisponibilizar from './JanelaDisponibilizar.vue'

/**
 * Gerar cobrança (GC-01 a GC-08), lido da API (/cobrancas/contexto e POST /cobrancas, M12): UC e competência →
 * base de cálculo e impeditivos (conferidos no backend) → revisão → emissão na Solução 360. Uma cobrança por
 * associado, UC e competência. Cálculo só no modelo Associação (DP-11); sem tarifa na fatura, a tarifa é
 * informada aqui, pré-preenchida com a última usada na UC. A emissão é assíncrona: a tela consulta a cobrança
 * até o boleto e o Pix voltarem. Aberto de uma fatura (`?uc=&competencia=`), já vem com ela escolhida.
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()

const ETAPAS = ['Associado e competência', 'Base de cálculo', 'Revisão', 'Emissão']
const COMPETENCIAS = competenciasRecentes()
const etapa = ref(1)

const competencia = ref(
  typeof route.query.competencia === 'string' && COMPETENCIAS.includes(route.query.competencia)
    ? route.query.competencia
    : COMPETENCIAS[1]!,
)
const ucId = ref(typeof route.query.uc === 'string' ? route.query.uc : '')
const tarifa = ref('')
const vencimento = ref('')
const conferido = ref(false)

const ucs = useQuery({
  queryKey: computed(() => chavesCobrancas.lote(competencia.value)),
  queryFn: () => ucsDoLote(http, competencia.value),
})
const opcoesUc = computed(() => [
  { valor: '', rotulo: ucs.isPending.value ? 'Carregando…' : 'Selecione a UC' },
  ...(ucs.data.value ?? []).map((u) => ({
    valor: String(u.ucId),
    rotulo: `${u.associadoNome} · UC ${u.ucNumero}`,
  })),
])
watch(competencia, () => {
  ucId.value = ''
  tarifa.value = ''
  vencimento.value = ''
})
watch(ucId, () => {
  tarifa.value = ''
  vencimento.value = ''
})

const contexto = useQuery({
  queryKey: computed(() =>
    chavesCobrancas.contexto(Number(ucId.value), competencia.value, tarifa.value, vencimento.value),
  ),
  queryFn: () =>
    contextoCobranca(http, Number(ucId.value), competencia.value, tarifa.value, vencimento.value),
  enabled: computed(() => !!ucId.value),
  placeholderData: (anterior) => anterior,
})
const ctx = computed(() => (ucId.value ? contexto.data.value : undefined))
// Sem tarifa na fatura: pré-preenche com a última usada na UC.
watch(ctx, (c) => {
  if (c && !c.tarifaKwh && !tarifa.value && c.tarifaSugerida)
    tarifa.value = String(c.tarifaSugerida).replace('.', ',')
  if (c?.vencimento && !vencimento.value) vencimento.value = c.vencimento
})
const pedeTarifa = computed(
  () => !!ctx.value && (!ctx.value.tarifaKwh || ctx.value.tarifaOrigem === 'INFORMADA'),
)
const podeContinuar1 = computed(() => !!ctx.value && ctx.value.aptidao !== 'EMITIDA')
const impeditivos = computed(() => (ctx.value?.aptidao === 'IMPEDITIVA' ? ctx.value.motivos : []))
const alertas = computed(() => (ctx.value?.aptidao === 'ALERTA' ? ctx.value.motivos : []))
const podeContinuar2 = computed(
  () => !!ctx.value && (ctx.value.aptidao === 'APTA' || ctx.value.aptidao === 'ALERTA'),
)
const valor = computed(() => Number(ctx.value?.valor ?? 0))
const vencimentoTela = computed(() =>
  vencimento.value ? vencimento.value.split('-').reverse().join('/') : '—',
)

// Etapa 4: a cobrança criada, consultada até sair de "em processamento".
const idCobranca = ref<number | null>(null)
const consultaCobranca = useQuery({
  queryKey: computed(() => chavesCobrancas.detalhe(idCobranca.value ?? 0)),
  queryFn: () => obterCobranca(http, idCobranca.value!),
  enabled: computed(() => idCobranca.value !== null),
  refetchInterval: (q) => (q.state.data?.situacao === 'PROCESSANDO' ? 5000 : false),
})
const cobranca = computed(() => consultaCobranca.data.value)
const gerando = ref(false)

async function recarregar() {
  await queryClient.invalidateQueries({ queryKey: chavesCobrancas.todas })
}
async function gerar() {
  if (!ctx.value || gerando.value) return
  gerando.value = true
  try {
    const nova = await emitirCobranca(http, {
      ucId: ctx.value.ucId,
      competencia: competencia.value,
      tarifaKwh: pedeTarifa.value ? tarifa.value : undefined,
      vencimento: vencimento.value || undefined,
    })
    queryClient.setQueryData(chavesCobrancas.detalhe(nova.id), nova)
    idCobranca.value = nova.id
    etapa.value = 4
    await recarregar()
  } catch (e) {
    const texto = e instanceof ApiError && e.problem?.detail ? e.problem.detail : 'Tente de novo.'
    avisar('Não foi possível gerar a cobrança', texto, undefined, 'erro')
    await contexto.refetch()
  } finally {
    gerando.value = false
  }
}
async function tentarDeNovo() {
  if (!idCobranca.value) return
  queryClient.setQueryData(
    chavesCobrancas.detalhe(idCobranca.value),
    await novaTentativa(http, idCobranca.value),
  )
  await recarregar()
}

const disponibilizarAberta = ref(false)
async function aoDisponibilizar(canais: string[]) {
  if (!idCobranca.value) return
  queryClient.setQueryData(
    chavesCobrancas.detalhe(idCobranca.value),
    await disponibilizar(http, idCobranca.value, canais),
  )
  await recarregar()
  avisar('Envio confirmado', 'Registro adicionado ao histórico.')
}

function cancelar() {
  void router.push({ name: 'cobrancas' })
}
function baixar() {
  if (idCobranca.value) window.open(urlPdf(idCobranca.value), '_blank', 'noopener')
}
async function copiar(meio: string, codigo: string | null) {
  if (codigo) await navigator.clipboard?.writeText(codigo).catch(() => undefined)
  avisar(`Código do ${meio} copiado`, undefined, undefined, 'info')
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numeroBr = (v?: number | null, casas = 6) =>
  v === undefined || v === null
    ? '—'
    : Number(v).toLocaleString('pt-BR', { maximumFractionDigits: casas })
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
        <CampoEscolhaFiltro
          v-model="competencia"
          rotulo="Competência"
          formulario
          :icone="calendario19"
          :opcoes="COMPETENCIAS.map((c) => ({ valor: c, rotulo: c }))"
        />
        <CampoSelecao v-model="ucId" rotulo="Unidade consumidora" obrigatorio :opcoes="opcoesUc" />
        <p v-if="ucs.data.value && !ucs.data.value.length" class="nota">
          Nenhuma UC tem fatura da concessionária registrada em {{ competencia }}.
        </p>
        <AvisoCaixa v-if="ctx?.aptidao === 'EMITIDA'" tom="erro" compacto>
          {{ ctx.motivos[0] }}. Não é possível gerar outra para o mesmo contexto.
          <template v-if="ctx.cobrancaExistenteId" #acao>
            <RouterLink
              :to="{ name: 'cobranca', params: { id: ctx.cobrancaExistenteId } }"
              class="link-aviso"
            >
              Abrir a cobrança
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
              {{ ctx?.faturaId ? `Fatura #${ctx.faturaId} · ${competencia}` : 'Não registrada' }}
            </dd>
          </div>
          <div>
            <dt>Energia compensada</dt>
            <dd>{{ numeroBr(ctx?.energiaKwh, 3) }} kWh (conforme fatura)</dd>
          </div>
          <div>
            <dt>Tarifa</dt>
            <dd>
              {{
                ctx?.tarifaOrigem === 'FATURA'
                  ? `R$ ${numeroBr(ctx.tarifaKwh)} /kWh (preço com tributos da fatura)`
                  : 'Não consta na fatura — informe abaixo'
              }}
            </dd>
          </div>
          <div>
            <dt>Desconto padrão</dt>
            <dd>{{ ctx?.descontoPercentual ?? '—' }}% (parâmetro do sistema)</dd>
          </div>
          <div>
            <dt>Modelo comercial</dt>
            <dd>{{ ctx?.modeloComercial ?? 'Não informado' }}</dd>
          </div>
          <div>
            <dt>Meios de pagamento</dt>
            <dd>Boleto e Pix · emitidos pela Solução 360 (cartão: fora do escopo atual)</dd>
          </div>
        </dl>
        <CampoTexto
          v-if="pedeTarifa"
          id="tarifa-cobranca"
          v-model="tarifa"
          rotulo="Tarifa (R$/kWh, até 6 casas)"
          ajuda="Pré-preenchida com a última tarifa usada nesta UC. Fica gravada na cobrança."
        />
        <p class="subtitulo">Impeditivos para emissão</p>
        <ul class="checklist">
          <li v-if="!impeditivos.length">
            <img :src="checkCirculo20" alt="" width="20.4" height="20.4" />
            <span>Fatura conferida, modelo comercial, tarifa, desconto e dados do pagador</span>
            <strong>Concluído</strong>
          </li>
          <li v-for="i in impeditivos" :key="i" class="erro">
            <img :src="alerta20" alt="" width="20.4" height="20.4" />
            <span>{{ i }}</span>
            <strong>Erro</strong>
          </li>
        </ul>
        <template v-if="alertas.length">
          <p class="subtitulo">Informações a conferir — não impedem a emissão</p>
          <ul class="checklist">
            <li v-for="i in alertas" :key="i" class="pendente">
              <img :src="relogio20" alt="" width="20.4" height="20.4" />
              <span>{{ i }}</span>
              <strong>Pendente</strong>
            </li>
          </ul>
        </template>
        <AvisoCaixa v-if="!podeContinuar2" tom="erro" compacto>
          Resolva os impeditivos na origem (cadastro, fatura ou parâmetros). Nenhuma cobrança foi
          criada.
          <template #acao>
            <RouterLink :to="{ name: 'pendencias' }" class="link-aviso">Ver pendências</RouterLink>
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
                >{{ numeroBr(ctx?.energiaKwh, 3) }} kWh × R$ {{ numeroBr(ctx?.tarifaKwh) }} × (1 −
                {{ ctx?.descontoPercentual }}%)</span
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
        <label class="vencimento">
          <span>Vencimento</span>
          <input v-model="vencimento" type="date" :min="new Date().toISOString().slice(0, 10)" />
          <small>Sugerido pelo dia de vencimento configurado · editável</small>
        </label>
        <dl class="pares">
          <div>
            <dt>Após gerar</dt>
            <dd>Envio à Solução 360 para emissão de boleto e Pix</dd>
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
                  @click="copiar(m.tipo, m.codigo)"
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
            <span>boleto-{{ cobranca.codigo }}.pdf · documento final pronto</span>
            <img :src="baixar19" alt="Baixar" width="19.2" height="19.2" />
          </button>
        </template>
      </section>

      <aside class="cartao contexto" aria-labelledby="titulo-contexto">
        <h2 id="titulo-contexto">Contexto</h2>
        <dl class="pares">
          <div>
            <dt>Associado</dt>
            <dd>{{ ctx?.associadoNome ?? '—' }}</dd>
          </div>
          <div>
            <dt>UC</dt>
            <dd>{{ ctx?.ucNumero ?? '—' }}</dd>
          </div>
          <div>
            <dt>Competência</dt>
            <dd>{{ competencia }}</dd>
          </div>
          <div v-if="etapa >= 3">
            <dt>Vencimento</dt>
            <dd>{{ vencimentoTela }}</dd>
          </div>
          <div v-if="cobranca">
            <dt>Situação</dt>
            <dd>{{ ROTULOS_SITUACAO[cobranca.situacao] }}</dd>
          </div>
          <div v-else>
            <dt>Cobrança existente</dt>
            <dd>
              {{
                ctx?.aptidao === 'EMITIDA'
                  ? 'Já existe para este contexto'
                  : 'Nenhuma para este contexto'
              }}
            </dd>
          </div>
        </dl>
      </aside>
    </div>

    <footer class="acoes">
      <BotaoAcao variante="texto" :icone="fechar19" @click="cancelar">Cancelar</BotaoAcao>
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
        <BotaoAcao
          variante="primario"
          :icone="fatura19"
          :desabilitado="!conferido || gerando || !podeContinuar2"
          @click="gerar"
        >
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
            v-if="cobranca.situacao === 'FALHA' || cobranca.emissaoIncerta"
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

    <JanelaDisponibilizar
      v-if="cobranca"
      v-model:aberta="disponibilizarAberta"
      :codigo="cobranca.codigo"
      :associado="cobranca.associado"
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

<style scoped>
.vencimento {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 14px;
}

.vencimento input {
  width: 200px;
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  font: inherit;
}

.vencimento small {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
