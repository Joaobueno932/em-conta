<script setup lang="ts">
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-texto.svg'
import atualizar19Branco from '@/shared/assets/figma/atualizar-19-branco.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-destaque.svg'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import baixar19Destaque from '@/shared/assets/figma/baixar-19-destaque.svg'
import carregando22 from '@/shared/assets/figma/carregando-22-info.svg'
import casa17 from '@/shared/assets/figma/casa-raio-17-texto2.svg'
import check16 from '@/shared/assets/figma/check-circulo-16-destaque.svg'
import check22 from '@/shared/assets/figma/check-circulo-22-destaque.svg'
import codigoBarras20 from '@/shared/assets/figma/codigo-barras-20-texto.svg'
import copiar18 from '@/shared/assets/figma/copiar-18-destaque.svg'
import enviar19 from '@/shared/assets/figma/enviar-19-branco.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import pix20 from '@/shared/assets/figma/pix-20-texto.svg'
import relogio22 from '@/shared/assets/figma/relogio-22-texto3.svg'
import renegociar19 from '@/shared/assets/figma/renegociar-19-branco.svg'
import x22 from '@/shared/assets/figma/x-circulo-22-erro.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'
import { useHttpClient } from '@/app/injection'

import {
  chavesCobrancas,
  disponibilizar,
  novaTentativa,
  obterCobranca,
  saldo,
  urlPdf,
  type Cobranca,
} from './cobrancas-api'
import JanelaDisponibilizar from './JanelaDisponibilizar.vue'
import SeloCobranca from './SeloCobranca.vue'

/**
 * Detalhe da cobrança (FD-01 lido pelo MCP figma; FD-02 a FD-04 pelo PDF): resumo financeiro,
 * composição do valor, pagamentos e conciliação, histórico de emissão e, na lateral, associado e
 * UCs, datas, documento da fatura, meios de pagamento e integração. Em processamento, a fatura não é
 * disponibilizada (FD-02); com falha, "Tentar novamente" reaproveita a mesma cobrança (FD-03, FD-04).
 */
const route = useRoute()
const queryClient = useQueryClient()
const http = useHttpClient()
const id = computed(() => Number(route.params.id))

const consulta = useQuery({
  queryKey: computed(() => chavesCobrancas.detalhe(id.value)),
  queryFn: () => obterCobranca(http, id.value),
  retry: false,
})
const cobranca = computed(() => consulta.data.value ?? null)
/** Boleto registrado na Solução 360 (linha digitável recebida). */
const emitida = computed(
  () =>
    !!cobranca.value && !['PROCESSANDO', 'FALHA', 'CANCELADA'].includes(cobranca.value.situacao),
)
const fatura = computed(() =>
  cobranca.value?.faturaId
    ? {
        id: cobranca.value.faturaId,
        codigo: cobranca.value.faturaOrigem ?? `#${cobranca.value.faturaId}`,
      }
    : undefined,
)
const encargos = computed(() => {
  const c = cobranca.value?.composicao
  return c ? (c.juros ?? 0) + (c.multa ?? 0) + (c.acrescimo ?? 0) - (c.desconto ?? 0) : 0
})
const sincronizacao = computed(() =>
  consulta.dataUpdatedAt.value
    ? new Date(consulta.dataUpdatedAt.value).toLocaleString('pt-BR', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    : '—',
)

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`
const ICONE_PASSO = { CONCLUIDO: check22, FALHA: x22, PENDENTE: relogio22, ANDAMENTO: carregando22 }

function legendaSaldo(c: Cobranca) {
  if (!['AGUARDANDO', 'VENCIDA', 'PARCIAL', 'PAGA'].includes(c.situacao))
    return 'Disponível após emissão'
  if (!saldo(c)) return 'Quitada'
  if (c.situacao === 'VENCIDA' || c.situacao === 'PARCIAL') {
    const [dia, mes, ano] = (c.vencimento ?? '').split('/').map(Number)
    return `Vencido desde ${new Date(ano!, mes! - 1, dia! + 1).toLocaleDateString('pt-BR')}`
  }
  return `Vence em ${c.vencimento}`
}
const ultimoPagamento = (c: Cobranca) =>
  c.pagamentos[c.pagamentos.length - 1]?.data.slice(0, 10) ?? '—'

async function atualizar() {
  await queryClient.invalidateQueries({ queryKey: chavesCobrancas.todas })
}
const enviando = ref(false)
async function aoTentarNovamente() {
  if (!cobranca.value || enviando.value) return
  enviando.value = true
  try {
    queryClient.setQueryData(
      chavesCobrancas.detalhe(id.value),
      await novaTentativa(http, cobranca.value.id),
    )
    await atualizar()
  } catch {
    avisar(
      'Não foi possível tentar novamente',
      'Recarregue a página e tente de novo.',
      undefined,
      'info',
    )
  } finally {
    enviando.value = false
  }
}
async function aoAtualizarSituacao() {
  await consulta.refetch()
  avisar(
    'Situação consultada',
    cobranca.value?.situacao === 'PROCESSANDO'
      ? 'A Solução 360 ainda não retornou boleto e Pix. A consulta automática continua.'
      : 'Situação atualizada.',
    undefined,
    'info',
  )
}
function baixar() {
  if (!cobranca.value) return
  window.open(urlPdf(cobranca.value.id), '_blank', 'noopener')
}
async function copiar(meio: string, codigo: string | null) {
  if (codigo) await navigator.clipboard?.writeText(codigo).catch(() => undefined)
  avisar(`Código do ${meio} copiado`, undefined, undefined, 'info')
}

const disponibilizarAberta = ref(false)
async function aoDisponibilizar(canais: string[]) {
  if (!cobranca.value) return
  try {
    queryClient.setQueryData(
      chavesCobrancas.detalhe(id.value),
      await disponibilizar(http, cobranca.value.id, canais),
    )
    await atualizar()
    avisar('Envio confirmado', 'Registro adicionado ao histórico.')
  } catch {
    avisar(
      'Não foi possível disponibilizar',
      'O boleto ainda não foi registrado.',
      undefined,
      'info',
    )
  }
}
</script>

<template>
  <main class="pagina-cobranca">
    <p v-if="consulta.isPending.value" class="carregando" role="status">Carregando cobrança…</p>
    <p v-else-if="!cobranca" class="carregando" role="alert">
      Cobrança não encontrada.
      <RouterLink :to="{ name: 'cobrancas' }">Voltar para Cobranças</RouterLink>
    </p>
    <template v-else>
      <header class="cabecalho">
        <TrilhaNavegacao
          :itens="[
            { rotulo: 'Financeiro', para: { name: 'faturas' } },
            { rotulo: 'Cobranças', para: { name: 'cobrancas' } },
            { rotulo: cobranca.codigo },
          ]"
        />
        <div class="identificacao">
          <div class="textos">
            <div class="titulo">
              <h1>{{ cobranca.codigo }} · {{ cobranca.associado }}</h1>
              <SeloCobranca :situacao="cobranca.situacao" />
            </div>
            <p class="contexto">
              Competência {{ cobranca.competencia }} · UC {{ cobranca.ucs[0]?.uc }} · Gerada por
              {{ cobranca.responsavel }}
            </p>
          </div>
          <template v-if="cobranca.situacao === 'PROCESSANDO'">
            <BotaoAcao :icone="atualizar19" @click="aoAtualizarSituacao">
              Atualizar situação
            </BotaoAcao>
          </template>
          <template v-else-if="cobranca.situacao === 'FALHA' || cobranca.emissaoIncerta">
            <BotaoAcao
              variante="primario"
              :icone="atualizar19Branco"
              :desabilitado="enviando"
              @click="aoTentarNovamente"
            >
              Tentar novamente
            </BotaoAcao>
          </template>
          <template v-else>
            <BotaoAcao :icone="baixar19" :desabilitado="!emitida" @click="baixar">
              Baixar fatura
            </BotaoAcao>
            <BotaoAcao
              v-if="cobranca.disponibilizacao"
              variante="primario"
              :icone="renegociar19"
              :desabilitado="!saldo(cobranca)"
              :para="
                saldo(cobranca)
                  ? { name: 'renegociacao', query: { associado: String(cobranca.associadoId) } }
                  : undefined
              "
            >
              Renegociar débitos
            </BotaoAcao>
            <BotaoAcao
              v-else
              variante="primario"
              :icone="enviar19"
              :desabilitado="!emitida"
              @click="disponibilizarAberta = true"
            >
              Disponibilizar ao associado
            </BotaoAcao>
          </template>
        </div>
      </header>

      <AvisoCaixa v-if="cobranca.aviso" :tom="cobranca.aviso.tom" compacto>
        {{ cobranca.aviso.texto }}
        <template v-if="cobranca.aviso.acao" #acao>
          <RouterLink :to="{ name: 'pendencias' }" class="acao-aviso">
            {{ cobranca.aviso.acao }}
          </RouterLink>
        </template>
      </AvisoCaixa>

      <div class="colunas">
        <div class="principal">
          <section class="cartao" aria-labelledby="titulo-resumo">
            <h2 id="titulo-resumo">Resumo financeiro</h2>
            <div class="valores">
              <CartaoValor
                rotulo="Valor da cobrança"
                :valor="moeda(cobranca.valor)"
                :legenda="`Competência ${cobranca.competencia}`"
                definicao="Total da cobrança conforme a regra de cobrança configurada."
              />
              <CartaoValor
                rotulo="Recebido"
                :valor="cobranca.recebido === null ? '—' : moeda(cobranca.recebido)"
                :legenda="
                  !emitida
                    ? 'Disponível após emissão'
                    : cobranca.pagamentos.length
                      ? plural(
                          cobranca.pagamentos.length,
                          'pagamento confirmado',
                          'pagamentos confirmados',
                        )
                      : 'Nenhum pagamento confirmado'
                "
                definicao="Baixas confirmadas pela integração."
              />
              <CartaoValor
                rotulo="Saldo restante"
                :tom="saldo(cobranca) ? 'erro' : undefined"
                :valor="saldo(cobranca) === null ? '—' : moeda(saldo(cobranca)!)"
                :legenda="legendaSaldo(cobranca)"
                definicao="Valor da cobrança − recebido."
              />
            </div>
          </section>

          <section class="cartao" aria-labelledby="titulo-composicao">
            <div class="titulo-cartao">
              <h2 id="titulo-composicao">Composição do valor</h2>
              <span>Modelo Associação: kWh compensado × tarifa × (1 − desconto)</span>
            </div>
            <dl class="composicao">
              <div>
                <dt>
                  Valor da energia compensada
                  <span>{{ cobranca.base }}</span>
                </dt>
                <dd>{{ moeda(cobranca.valor) }}</dd>
              </div>
              <div>
                <dt>
                  Juros, multa e acréscimos pagos
                  <span>{{
                    encargos
                      ? 'Valores discriminados pela Solução 360 na baixa'
                      : 'Nenhum valor aplicado nesta cobrança'
                  }}</span>
                </dt>
                <dd class="ajuste">{{ moeda(encargos) }}</dd>
              </div>
              <div class="total">
                <dt>Total da cobrança</dt>
                <dd>{{ moeda(cobranca.valor + encargos) }}</dd>
              </div>
            </dl>
          </section>

          <section class="cartao" aria-labelledby="titulo-pagamentos">
            <div class="titulo-cartao">
              <h2 id="titulo-pagamentos">Pagamentos e conciliação</h2>
              <span>Somente confirmações válidas da integração atualizam o saldo</span>
            </div>
            <table v-if="cobranca.pagamentos.length" class="pagamentos">
              <colgroup>
                <col style="width: 140px" />
                <col style="width: 140px" />
                <col style="width: 130px" />
                <col />
                <col style="width: 170px" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col">Data</th>
                  <th scope="col">Meio</th>
                  <th scope="col">Valor</th>
                  <th scope="col">Referência da integração</th>
                  <th scope="col">Conciliação</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="p in cobranca.pagamentos" :key="p.referencia">
                  <td>{{ p.data }}</td>
                  <td>{{ p.meio }}</td>
                  <td class="forte">{{ moeda(p.valor) }}</td>
                  <td>{{ p.referencia }}</td>
                  <td>
                    <span class="conciliado">
                      <img :src="check16" alt="" width="15.6" height="15.6" />
                      Conciliado
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
            <p v-else class="vazio">Nenhum pagamento confirmado.</p>
            <AvisoCaixa
              v-if="cobranca.situacao === 'PARCIAL'"
              tom="info"
              compacto
              :icone="informacao18"
            >
              Pagamento parcial confirmado. O saldo de {{ moeda(saldo(cobranca) ?? 0) }} permanece
              em aberto.
            </AvisoCaixa>
          </section>

          <section class="cartao" aria-labelledby="titulo-historico">
            <h2 id="titulo-historico">Histórico de emissão, disponibilização e pagamentos</h2>
            <ol class="passos">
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
          </section>
        </div>

        <aside class="lateral">
          <section class="cartao" aria-labelledby="titulo-associado">
            <h2 id="titulo-associado">Associado e UCs</h2>
            <RouterLink
              :to="{ name: 'associados', query: { busca: cobranca.associado } }"
              class="nome"
            >
              {{ cobranca.associado }}
            </RouterLink>
            <span v-for="u in cobranca.ucs" :key="u.uc" class="uc">
              <img :src="casa17" alt="" width="16.8" height="16.8" />
              {{ u.nome }} · UC {{ u.uc }}{{ u.concessionaria ? ` · ${u.concessionaria}` : '' }}
            </span>
            <RouterLink
              v-if="fatura"
              :to="{ name: 'fatura', params: { id: fatura.id } }"
              class="origem"
            >
              Fatura de origem: {{ fatura.codigo }} →
            </RouterLink>
          </section>

          <section class="cartao" aria-labelledby="titulo-datas">
            <h2 id="titulo-datas">Datas</h2>
            <dl class="pares">
              <div>
                <dt>Emissão</dt>
                <dd>{{ cobranca.emissao ?? '—' }}</dd>
              </div>
              <div>
                <dt>Disponibilização</dt>
                <dd>{{ cobranca.disponibilizacao ?? '—' }}</dd>
              </div>
              <div>
                <dt>Vencimento</dt>
                <dd>
                  {{ cobranca.vencimento || '—' }}
                </dd>
              </div>
              <div v-if="emitida">
                <dt>Último pagamento</dt>
                <dd>{{ ultimoPagamento(cobranca) }}</dd>
              </div>
            </dl>
          </section>

          <section class="cartao" aria-labelledby="titulo-documento">
            <h2 id="titulo-documento">Documento da fatura</h2>
            <button v-if="emitida" type="button" class="arquivo" @click="baixar">
              <img :src="arquivo19" alt="" width="19.2" height="19.2" />
              <span>
                <strong>boleto-{{ cobranca.codigo }}.pdf</strong>
                <span>{{
                  cobranca.disponibilizacao
                    ? `Documento final · disponibilizado em ${cobranca.disponibilizacao}`
                    : 'Documento final pronto · aguardando a disponibilização'
                }}</span>
              </span>
              <img :src="baixar19Destaque" alt="Baixar" width="19.2" height="19.2" />
            </button>
            <AvisoCaixa v-else-if="!emitida" tom="alerta" suave>
              Documento final indisponível: a fatura só pode ser disponibilizada após o retorno do
              boleto e do Pix.
            </AvisoCaixa>
          </section>

          <section class="cartao" aria-labelledby="titulo-meios">
            <h2 id="titulo-meios">Meios de pagamento</h2>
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
              <template v-if="m.codigo">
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
              </template>
              <template v-else>
                <span class="codigo-meio pendente">Aguardando retorno do sistema externo</span>
                <span class="rodape-meio">Indisponível</span>
              </template>
            </div>
            <p v-if="emitida" class="nota">
              Reemissão de meios após o vencimento depende de regra ainda não definida.
            </p>
          </section>

          <section class="cartao" aria-labelledby="titulo-integracao">
            <h2 id="titulo-integracao">Integração</h2>
            <dl class="pares">
              <div>
                <dt>Sistema externo</dt>
                <dd>Solução 360 (Devex)</dd>
              </div>
              <div>
                <dt>ID externo</dt>
                <dd>{{ cobranca.idExterno || '—' }}</dd>
              </div>
              <div>
                <dt>Última sincronização</dt>
                <dd>{{ sincronizacao }}</dd>
              </div>
            </dl>
          </section>
        </aside>
      </div>

      <JanelaDisponibilizar
        v-model:aberta="disponibilizarAberta"
        :codigo="cobranca.codigo"
        :associado="cobranca.associado"
        @confirmar="aoDisponibilizar"
      />
    </template>
  </main>
</template>

<style scoped>
.pagina-cobranca {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
}

/* Identificação (FD-01): trilha de 13 px, título de 28 px Bold com o selo e a linha de 14 px. */
.cabecalho {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.cabecalho :deep(.trilha-navegacao a) {
  color: var(--cor-destaque);
}

.identificacao {
  display: flex;
  align-items: center;
  gap: 14px;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.titulo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 14px;
}

.titulo h1 {
  margin: 0;
  font-size: 28px;
  font-weight: 700;
}

.contexto {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.acao-aviso {
  color: inherit;
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.colunas {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.principal,
.lateral {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.principal {
  flex: 1 0 0;
  min-width: 0;
}

.lateral {
  flex: 0 0 400px;
}

/* Cartões: 16 × 18 px, raio de 14 px e a sombra 0 3 14; título de 16 px SemiBold. */
.cartao {
  display: flex;
  flex-direction: column;
  gap: 10px;
  box-sizing: border-box;
  margin: 0;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.cartao h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.titulo-cartao {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.titulo-cartao span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.valores {
  display: flex;
  gap: 12px;
}

/* Composição: o quadro tem um espaçador de 100 px por engano; aqui são 6 px (divergência anotada). */
.composicao {
  margin: 6px 0 0;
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

.pagamentos {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
}

.pagamentos th {
  padding: 8px 10px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

.pagamentos th:first-child {
  border-radius: 6px 0 0 6px;
}

.pagamentos th:last-child {
  border-radius: 0 6px 6px 0;
}

.pagamentos td {
  padding: 10px;
  border: none;
  font-size: 13px;
}

.forte {
  font-weight: 600;
}

.conciliado {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-destaque-forte);
}

.conciliado img {
  display: block;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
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

.lateral .cartao {
  gap: 8px;
}

.nome {
  color: var(--cor-destaque);
  font-size: 14px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.documento {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.uc {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--cor-fundo);
  font-size: 13px;
}

.uc img {
  display: block;
}

.origem {
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.pares {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
}

.pares div {
  display: flex;
  gap: 8px;
  padding: 5px 0;
  font-size: 13px;
}

.pares dt {
  flex: 1 0 0;
  color: var(--cor-texto-2);
}

.pares dd {
  margin: 0;
  font-weight: 500;
  text-align: right;
}

.arquivo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: none;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.arquivo img {
  display: block;
  flex-shrink: 0;
}

.arquivo > span {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 1px;
}

.arquivo strong {
  font-size: 13px;
  font-weight: 500;
}

.arquivo span span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.meio {
  display: flex;
  flex-direction: column;
  gap: 8px;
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

.cabeca-meio img {
  display: block;
}

.codigo-meio {
  font-size: 12px;
}

.codigo-meio.pendente,
.rodape-meio {
  color: var(--cor-texto-2);
}

.rodape-meio {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
}

.rodape-meio button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.rodape-meio img {
  display: block;
}

.espaco {
  flex: 1 0 0;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
