<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import alerta14 from '@/shared/assets/figma/alerta-14-erro.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import calendario19 from '@/shared/assets/figma/calendario-19-texto2.svg'
import carregando22 from '@/shared/assets/figma/carregando-22-info.svg'
import check14 from '@/shared/assets/figma/check-circulo-14-destaque-forte.svg'
import check18 from '@/shared/assets/figma/check-18-branco.svg'
import checkCirculo22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import fatura19 from '@/shared/assets/figma/fatura-19-branco.svg'
import fatura19Texto from '@/shared/assets/figma/fatura-19-texto.svg'
import fechar19 from '@/shared/assets/figma/fechar-19-texto.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import setaEsquerda19 from '@/shared/assets/figma/seta-esquerda-19-texto.svg'
import x14 from '@/shared/assets/figma/x-circulo-14-erro.svg'
import { useHttpClient } from '@/app/injection'
import { competenciasRecentes } from '@/features/financeiro/faturas/faturas-api'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import IndicadorEtapas from '@/shared/components/IndicadorEtapas.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  chavesCobrancas,
  conferirLote,
  gerarLote,
  novaTentativa,
  ucsDoLote,
  type Conferencia,
} from './cobrancas-api'

/**
 * Gerar cobrança em lote (GL-01 a GL-06), lido da API (M12): UCs com fatura vigente na competência → aptidão
 * conferida no backend item a item → revisão → resultado por item. Reprocessar só as falhas reaproveita cada
 * cobrança (nova tentativa, mesmo identificador). Limite técnico de 200 UCs por lote (decisão provisória).
 */
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const http = useHttpClient()

const ETAPAS = ['Seleção', 'Aptidão', 'Revisão do lote', 'Resultado']
const COMPETENCIAS = competenciasRecentes()
const etapa = ref(1)
const MAXIMO = 200

const competencia = ref(
  typeof route.query.competencia === 'string' && COMPETENCIAS.includes(route.query.competencia)
    ? route.query.competencia
    : COMPETENCIAS[1]!,
)
const marcadas = ref<number[]>([])
// UCs sem classificação tarifária ficam impeditivas; o filtro ajuda a achá-las para corrigir o cadastro.
const semClassificacao = ref(false)
const ucs = useQuery({
  queryKey: computed(() => chavesCobrancas.lote(competencia.value, semClassificacao.value)),
  queryFn: () => ucsDoLote(http, competencia.value, semClassificacao.value),
})
const visiveis = computed(() => ucs.data.value ?? [])
watch(visiveis, (lista) => {
  marcadas.value = lista.slice(0, MAXIMO).map((u) => u.ucId)
})
const todasMarcadas = computed(
  () => !!visiveis.value.length && visiveis.value.every((u) => marcadas.value.includes(u.ucId)),
)
function selecionarTodas() {
  marcadas.value = todasMarcadas.value ? [] : visiveis.value.slice(0, MAXIMO).map((u) => u.ucId)
}

type Aptidao = Conferencia['aptidao']
interface ItemConferido {
  ucId: number
  uc: string
  associado: string
  aptidao: Aptidao
  motivo: string
  valor: number
  vencimento: string
}
// GL-02 e GL-03.
const conferidos = ref<ItemConferido[]>([])
const conferindo = ref(false)
async function conferir() {
  conferindo.value = true
  try {
    conferidos.value = (await conferirLote(http, competencia.value, marcadas.value)).map((c) => ({
      ucId: c.ucId,
      uc: c.ucNumero,
      associado: c.associadoNome,
      aptidao: c.aptidao,
      motivo:
        c.motivos.join('; ') || 'Fatura conferida, classificação, desconto e pagador completos',
      valor: Number(c.valor ?? 0),
      vencimento: c.vencimento ? c.vencimento.split('-').reverse().join('/') : '—',
    }))
    etapa.value = 2
  } catch {
    avisar('Não foi possível conferir o lote', 'Tente de novo.', undefined, 'erro')
  } finally {
    conferindo.value = false
  }
}
const contar = (a: Aptidao) => conferidos.value.filter((i) => i.aptidao === a).length
const aEmitir = computed(() =>
  conferidos.value.filter((i) => i.aptidao === 'APTA' || i.aptidao === 'ALERTA'),
)
const valorTotal = computed(() => aEmitir.value.reduce((s, i) => s + i.valor, 0))
const conferiu = ref(false)
const SELO_APTIDAO: Record<Aptidao, { rotulo: string; tom: string; icone: string }> = {
  APTA: { rotulo: 'Apta', tom: 'destaque', icone: check14 },
  ALERTA: { rotulo: 'Apta com alerta', tom: 'alerta', icone: alerta14 },
  IMPEDITIVA: { rotulo: 'Impeditiva', tom: 'erro', icone: x14 },
  EMITIDA: { rotulo: 'Excluída: já emitida', tom: 'neutro', icone: check14 },
}

// GL-04 a GL-06.
type Resultado = 'EMITIDA' | 'PROCESSANDO' | 'REPROCESSADA' | 'FALHA' | 'NAO_GERADA'
interface ItemLote {
  uc: string
  associado: string
  codigo: string
  idCobranca: number | null
  resultado: Resultado
  erro: string | null
}
interface Lote {
  codigo: string
  iniciado: string
  itens: ItemLote[]
}
const lote = ref<Lote | null>(null)
const reprocessando = ref(false)
const reprocessado = ref(false)
const gerando = ref(false)
const falhas = computed(() => (lote.value?.itens ?? []).filter((i) => i.resultado === 'FALHA'))
const naoGeradas = computed(() =>
  (lote.value?.itens ?? []).filter((i) => i.resultado === 'NAO_GERADA'),
)
const emitidas = computed(
  () => (lote.value?.itens.length ?? 0) - falhas.value.length - naoGeradas.value.length,
)

async function recarregar() {
  await queryClient.invalidateQueries({ queryKey: chavesCobrancas.todas })
}
async function gerar() {
  gerando.value = true
  try {
    const porUc = new Map(aEmitir.value.map((i) => [i.ucId, i]))
    const resultado = await gerarLote(http, competencia.value, [...porUc.keys()])
    const agora = new Date()
    lote.value = {
      codigo: `Lote de ${agora.toLocaleDateString('pt-BR')}`,
      iniciado: agora.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' }),
      itens: resultado.map((r) => ({
        uc: porUc.get(r.ucId)?.uc ?? String(r.ucId),
        associado: porUc.get(r.ucId)?.associado ?? '—',
        codigo: r.codigo ?? '—',
        idCobranca: r.cobrancaId ?? null,
        resultado: !r.cobrancaId
          ? 'NAO_GERADA'
          : r.situacao === 'FALHA'
            ? 'FALHA'
            : r.situacao === 'PROCESSANDO'
              ? 'PROCESSANDO'
              : 'EMITIDA',
        erro: r.erro ?? null,
      })),
    }
    etapa.value = 4
    await recarregar()
  } catch {
    avisar(
      'Não foi possível gerar o lote',
      'Nenhuma cobrança nova foi confirmada. Tente de novo.',
      undefined,
      'erro',
    )
  } finally {
    gerando.value = false
  }
}
async function reprocessar() {
  if (!lote.value) return
  reprocessando.value = true
  for (const f of falhas.value) {
    try {
      const c = await novaTentativa(http, f.idCobranca!)
      f.resultado = c.situacao === 'FALHA' ? 'FALHA' : 'REPROCESSADA'
    } catch {
      f.resultado = 'FALHA'
    }
  }
  reprocessando.value = false
  reprocessado.value = true
  await recarregar()
}

const SELO_RESULTADO: Record<Resultado, { rotulo: string; tom: string; icone: string }> = {
  EMITIDA: { rotulo: 'Emitida', tom: 'destaque', icone: check14 },
  PROCESSANDO: { rotulo: 'Aguardando boleto e Pix', tom: 'neutro', icone: check14 },
  REPROCESSADA: { rotulo: 'Emitida (reprocessada)', tom: 'destaque', icone: check14 },
  FALHA: { rotulo: 'Falha na emissão', tom: 'erro', icone: x14 },
  NAO_GERADA: { rotulo: 'Não gerada', tom: 'erro', icone: x14 },
}
const reprocessadas = computed(
  () => lote.value?.itens.filter((i) => i.resultado === 'REPROCESSADA') ?? [],
)

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`
function cancelar() {
  void router.push({ name: 'cobrancas' })
}
</script>

<template>
  <main class="pagina-lote">
    <header class="cabecalho">
      <TrilhaNavegacao
        :itens="[
          { rotulo: 'Financeiro', para: { name: 'faturas' } },
          { rotulo: 'Cobranças', para: { name: 'cobrancas' } },
          { rotulo: 'Gerar em lote' },
        ]"
      />
      <h1>Gerar cobranças em lote</h1>
      <p>
        Uma cobrança por associado, UC e competência. Cada item é emitido e acompanhado
        individualmente pelo sistema externo.
      </p>
    </header>

    <IndicadorEtapas :etapas="ETAPAS" :atual="etapa" grande />

    <!-- GL-01 -->
    <section v-if="etapa === 1" class="cartao" aria-label="Seleção das UCs">
      <div class="filtros">
        <CampoEscolhaFiltro
          v-model="competencia"
          rotulo="Competência"
          formulario
          :icone="calendario19"
          :opcoes="COMPETENCIAS.map((c) => ({ valor: c, rotulo: c }))"
        />
        <label class="filtro-classificacao">
          <input v-model="semClassificacao" type="checkbox" class="caixa" />
          Só UCs sem classificação tarifária
        </label>
      </div>
      <div class="contagem">
        <strong>
          {{ plural(visiveis.length, 'UC encontrada', 'UCs encontradas') }} ·
          {{ plural(marcadas.length, 'selecionada', 'selecionadas') }}
        </strong>
        <button type="button" class="link" @click="selecionarTodas">
          {{ todasMarcadas ? 'Limpar seleção' : 'Selecionar todas' }}
        </button>
      </div>
      <table class="tabela">
        <colgroup>
          <col style="width: 44px" />
          <col style="width: 130px" />
          <col style="width: 260px" />
          <col style="width: 150px" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col"><span class="visualmente-oculto">Selecionar</span></th>
            <th scope="col">UC</th>
            <th scope="col">Associado</th>
            <th scope="col">Classificação</th>
            <th scope="col">Fatura da concessionária {{ competencia }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="u in visiveis" :key="u.ucId">
            <td>
              <input
                v-model="marcadas"
                type="checkbox"
                class="caixa"
                :value="u.ucId"
                :aria-label="`Selecionar UC ${u.ucNumero}`"
              />
            </td>
            <td>{{ u.ucNumero }}</td>
            <td>{{ u.associadoNome }}</td>
            <td>
              <RouterLink
                v-if="!u.classificacaoTarifaria"
                :to="{ name: 'associado', params: { id: u.associadoId } }"
                class="selo selo--erro"
              >
                Sem classificação
              </RouterLink>
              <template v-else>{{ u.classificacaoTarifaria }}</template>
            </td>
            <td>
              <span class="selo selo--destaque">
                <img :src="check14" alt="" width="14.4" height="14.4" />
                Registrada
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      <AvisoCaixa tom="info" compacto>
        Até {{ MAXIMO }} UCs por lote (limite técnico provisório; RN-FAT-15 não define o número).
        {{ plural(visiveis.length, 'UC com fatura', 'UCs com fatura') }} em {{ competencia }}.
      </AvisoCaixa>
    </section>

    <!-- GL-02 -->
    <template v-else-if="etapa === 2">
      <section class="indicadores" aria-label="Aptidão do lote">
        <CartaoValor
          rotulo="Aptas"
          :valor="contar('APTA')"
          legenda="Seguem para emissão"
          definicao="Itens sem impeditivo nem pendência."
        />
        <CartaoValor
          rotulo="Aptas com alerta"
          :valor="contar('ALERTA')"
          legenda="Informação incompleta não impeditiva"
          definicao="Seguem para emissão com uma informação incompleta."
        />
        <CartaoValor
          rotulo="Impeditivas"
          :valor="contar('IMPEDITIVA')"
          legenda="Fora do lote até correção"
          definicao="Itens com impeditivo para emitir."
        />
        <CartaoValor
          rotulo="Já emitidas"
          :valor="contar('EMITIDA')"
          legenda="Excluídas para evitar duplicidade"
          definicao="UCs que já têm cobrança na competência."
        />
      </section>
      <section class="cartao" aria-labelledby="titulo-verificacao">
        <h2 id="titulo-verificacao" class="titulo-tabela">
          Verificação por item (RN-FAT-03): aptidão da UC, desconto, usina, cadastro e compensação
        </h2>
        <table class="tabela">
          <colgroup>
            <col style="width: 130px" />
            <col style="width: 270px" />
            <col style="width: 170px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">UC</th>
              <th scope="col">Associado</th>
              <th scope="col">Resultado</th>
              <th scope="col">Motivo</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="i in conferidos" :key="i.ucId">
              <td>{{ i.uc }}</td>
              <td>{{ i.associado }}</td>
              <td>
                <span class="selo" :class="`selo--${SELO_APTIDAO[i.aptidao].tom}`">
                  <img :src="SELO_APTIDAO[i.aptidao].icone" alt="" width="14.4" height="14.4" />
                  {{ SELO_APTIDAO[i.aptidao].rotulo }}
                </span>
              </td>
              <td class="motivo">{{ i.motivo }}</td>
            </tr>
          </tbody>
        </table>
        <AvisoCaixa tom="info" compacto>
          A situação “Ativo” do associado não é pré-requisito: ela só passa a valer após a 1ª fatura
          acima de R$ 0,00. Os critérios que tornam uma pendência impeditiva ainda precisam de
          definição.
        </AvisoCaixa>
      </section>
    </template>

    <!-- GL-03 -->
    <template v-else-if="etapa === 3">
      <section class="indicadores" aria-label="Resumo do lote">
        <CartaoValor
          rotulo="Itens a emitir"
          :valor="aEmitir.length"
          :legenda="`${contar('APTA')} aptas + ${contar('ALERTA')} com alerta`"
          definicao="Aptas e aptas com alerta."
        />
        <CartaoValor
          rotulo="Valor total do lote"
          :valor="moeda(valorTotal)"
          legenda="Soma das composições individuais"
          definicao="Soma dos valores calculados item a item."
        />
        <CartaoValor
          rotulo="Fora do lote"
          :valor="contar('IMPEDITIVA') + contar('EMITIDA')"
          :legenda="`${plural(contar('IMPEDITIVA'), 'impeditiva', 'impeditivas')} · ${plural(contar('EMITIDA'), 'já emitida', 'já emitidas')}`"
          definicao="Impeditivas e já emitidas."
        />
      </section>
      <section class="cartao" aria-labelledby="titulo-composicao">
        <h2 id="titulo-composicao" class="titulo-tabela">Composição por item</h2>
        <table class="tabela">
          <colgroup>
            <col style="width: 130px" />
            <col style="width: 240px" />
            <col style="width: 150px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">UC</th>
              <th scope="col">Associado</th>
              <th scope="col">Valor</th>
              <th scope="col">Vencimento</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="i in aEmitir" :key="i.ucId">
              <td>{{ i.uc }}</td>
              <td>{{ i.associado }}</td>
              <td>{{ moeda(i.valor) }}</td>
              <td>{{ i.vencimento }} · dia configurado</td>
            </tr>
          </tbody>
        </table>
        <label class="conferido">
          <input v-model="conferiu" type="checkbox" class="visualmente-oculto" />
          <span class="caixa-conferido" :class="{ marcada: conferiu }" aria-hidden="true">
            <img v-if="conferiu" :src="check18" alt="" width="18" height="18" />
          </span>
          Conferi os itens, valores e exclusões do lote.
        </label>
        <AvisoCaixa tom="info" compacto>
          Cada item vira uma cobrança própria enviada ao sistema externo. A disponibilização ao
          associado só ocorre após o retorno de boleto e Pix de cada item.
        </AvisoCaixa>
      </section>
    </template>

    <!-- GL-05 -->
    <section v-else-if="reprocessando" class="cartao" aria-labelledby="titulo-reprocessando">
      <h2 id="titulo-reprocessando" class="titulo-cartao">
        Reprocessando {{ plural(falhas.length, 'item com falha', 'itens com falha') }}
      </h2>
      <ol class="passos" aria-live="polite">
        <li>
          <img :src="checkCirculo22" alt="" width="21.6" height="21.6" />
          <span>
            <strong>{{
              plural(emitidas, 'item já emitido mantido', 'itens já emitidos mantidos')
            }}</strong>
            <span>não reenviados (mesma operação)</span>
          </span>
        </li>
        <li v-for="f in falhas" :key="f.codigo" class="passo--ANDAMENTO">
          <img :src="carregando22" alt="" width="21.6" height="21.6" />
          <span>
            <strong>{{ f.codigo }} · {{ f.associado }}</strong>
            <span>reenviando com o mesmo identificador</span>
          </span>
        </li>
      </ol>
    </section>

    <!-- GL-04 e GL-06 -->
    <template v-else-if="lote">
      <section class="indicadores" aria-label="Resultado do lote">
        <CartaoValor
          rotulo="Emitidas"
          :valor="emitidas"
          :legenda="
            reprocessadas.length
              ? `incluindo ${plural(reprocessadas.length, 'reprocessada', 'reprocessadas')}`
              : 'boleto e Pix retornados'
          "
          definicao="Itens com boleto e Pix retornados."
        />
        <CartaoValor
          rotulo="Com falha"
          :valor="falhas.length"
          :legenda="falhas.length ? 'podem ser reprocessadas' : `${naoGeradas.length} não geradas`"
          definicao="Itens que o sistema externo não emitiu."
        />
        <CartaoValor
          v-if="reprocessado"
          rotulo="Não duplicadas"
          :valor="emitidas - reprocessadas.length"
          legenda="já emitidas não foram reenviadas"
          definicao="Itens emitidos antes do reprocessamento."
        />
        <CartaoValor
          v-else
          rotulo="Lote"
          :valor="lote.codigo"
          :legenda="`${plural(lote.itens.length, 'item', 'itens')} · iniciado ${lote.iniciado}`"
          definicao="Identificador da operação do lote."
        />
      </section>
      <AvisoCaixa v-if="reprocessado" tom="info" compacto>
        Reprocessamento concluído:
        {{ reprocessadas.map((i) => i.codigo).join(', ') || 'nenhum item' }}
        emitida{{ reprocessadas.length > 1 ? 's' : '' }}.
        <template v-if="falhas.length">
          {{ falhas.map((i) => i.codigo).join(', ') }} continua com falha; confira o motivo na
          cobrança.
        </template>
        <template v-if="falhas.length" #acao>
          <RouterLink :to="{ name: 'pendencias' }" class="link-aviso">Corrigir cadastro</RouterLink>
        </template>
      </AvisoCaixa>
      <AvisoCaixa v-else-if="falhas.length" tom="alerta" suave>
        Lote concluído com sucesso parcial: {{ emitidas }} de {{ lote.itens.length }} cobranças
        emitidas. Reprocessar envia apenas
        {{ plural(falhas.length, 'o item', `os ${falhas.length} itens`) }}
        com falha — as já emitidas não são reenviadas.
      </AvisoCaixa>
      <AvisoCaixa v-else tom="sucesso" compacto>
        Lote concluído: {{ plural(emitidas, 'cobrança emitida', 'cobranças emitidas') }}.
      </AvisoCaixa>
      <section class="cartao" aria-label="Itens do lote">
        <table class="tabela">
          <colgroup>
            <col style="width: 130px" />
            <col style="width: 240px" />
            <col style="width: 140px" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">UC</th>
              <th scope="col">Associado</th>
              <th scope="col">Cobrança</th>
              <th scope="col">Resultado do item</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="i in lote.itens" :key="i.uc">
              <td>{{ i.uc }}</td>
              <td>{{ i.associado }}</td>
              <td>
                <RouterLink
                  v-if="i.idCobranca"
                  :to="{ name: 'cobranca', params: { id: i.idCobranca } }"
                  class="codigo"
                >
                  {{ i.codigo }}
                </RouterLink>
                <span v-else :title="i.erro ?? undefined">—</span>
              </td>
              <td>
                <span class="selo" :class="`selo--${SELO_RESULTADO[i.resultado].tom}`">
                  <img :src="SELO_RESULTADO[i.resultado].icone" alt="" width="14.4" height="14.4" />
                  {{ SELO_RESULTADO[i.resultado].rotulo }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
        <p class="mostrando">
          Mostrando {{ lote.itens.length }} de {{ plural(lote.itens.length, 'item', 'itens') }}
        </p>
      </section>
    </template>

    <footer class="acoes">
      <BotaoAcao variante="texto" :icone="fechar19" @click="cancelar">Cancelar</BotaoAcao>
      <span class="espaco" />
      <BotaoAcao
        v-if="etapa === 1"
        variante="primario"
        :icone="setaDireita19"
        :desabilitado="!marcadas.length || conferindo"
        @click="conferir"
      >
        Conferir aptidão ({{ marcadas.length }})
      </BotaoAcao>
      <template v-else-if="etapa === 2">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 1">Voltar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="setaDireita19"
          :desabilitado="!aEmitir.length"
          @click="etapa = 3"
        >
          Revisar lote ({{ aEmitir.length }})
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 3">
        <BotaoAcao :icone="setaEsquerda19" @click="etapa = 2">Voltar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="fatura19"
          :desabilitado="!conferiu || gerando"
          @click="gerar"
        >
          Gerar lote ({{ plural(aEmitir.length, 'cobrança', 'cobranças') }})
        </BotaoAcao>
      </template>
      <template v-else-if="!reprocessando">
        <BotaoAcao :icone="fatura19Texto" :para="{ name: 'cobrancas' }">Ver cobranças</BotaoAcao>
        <BotaoAcao
          v-if="falhas.length"
          variante="primario"
          :icone="atualizar19"
          @click="reprocessar"
        >
          Reprocessar falhas ({{ falhas.length }})
        </BotaoAcao>
      </template>
    </footer>
  </main>
</template>

<style scoped>
.pagina-lote {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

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

.cartao {
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-sizing: border-box;
  margin: 0;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.filtros,
.indicadores {
  display: flex;
  gap: 12px;
}

.filtros > * {
  flex: 1 0 0;
  min-width: 0;
}

.filtro-classificacao {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  cursor: pointer;
}

.contagem {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.contagem strong {
  font-size: 14px;
  font-weight: 600;
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.titulo-tabela,
.titulo-cartao {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.titulo-cartao {
  font-size: 16px;
}

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
}

.tabela th {
  padding: 10px 12px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

.tabela th:first-child {
  border-radius: 6px 0 0 6px;
}

.tabela th:last-child {
  border-radius: 0 6px 6px 0;
}

.tabela td {
  padding: 12px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.motivo {
  color: var(--cor-texto);
}

.caixa {
  display: block;
  width: 18px;
  height: 18px;
  margin: 0;
  accent-color: var(--cor-destaque);
  cursor: pointer;
}

.selo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px 4px 9px;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}

.selo img,
.passos img,
.caixa-conferido img {
  display: block;
}

.selo--destaque {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.selo--alerta {
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.selo--erro {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.selo--neutro {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.codigo {
  color: var(--cor-texto);
  text-decoration: none;
}

.codigo:hover {
  text-decoration: underline;
}

.mostrando {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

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
  border: 1.5px solid #c9d1cb;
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

.link-aviso {
  color: var(--cor-info);
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  white-space: nowrap;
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
