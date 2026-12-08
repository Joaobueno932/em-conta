<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { formatarData } from '@/features/associados/associados-api'
import { chavesContratos, listarContratos } from '@/features/associados/contratos/contratos-api'
import {
  chavesAtendimento,
  formatarHora,
  iniciais,
  INTERVALO_MS,
  listarFila,
} from '@/features/atendimento/atendimento-api'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import arquivo24 from '@/shared/assets/figma/arquivo-24-destaque.svg'
import calendario24 from '@/shared/assets/figma/calendario-24-texto.svg'
import conversa24 from '@/shared/assets/figma/conversa-24-destaque.svg'
import grafico from '@/shared/assets/figma/painel-grafico-772.svg'
import maisCirculo24 from '@/shared/assets/figma/mais-circulo-24-branco.svg'
import ponto10Amarelo from '@/shared/assets/figma/ponto-10-amarelo.svg'
import ponto10Destaque from '@/shared/assets/figma/ponto-10-destaque.svg'
import ponto10Vermelho from '@/shared/assets/figma/ponto-10-vermelho.svg'
import ponto12Destaque from '@/shared/assets/figma/ponto-12-destaque.svg'
import ponto12VerdeClaro from '@/shared/assets/figma/ponto-12-verde-claro.svg'
import ponto9 from '@/shared/assets/figma/ponto-9-destaque.svg'
import reticencias24 from '@/shared/assets/figma/reticencias-24-texto2.svg'
import setaAbaixo17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import setaAbaixo24 from '@/shared/assets/figma/seta-abaixo-24-texto.svg'
import seta24 from '@/shared/assets/figma/seta-direita-24-texto2.svg'

import { MESES_GRAFICO, PAINEL_DEMO, type SituacaoCobranca } from './painel.mock'

/**
 * Painel ("🏠 Painel", quadro 2:282 lido pelo MCP figma). Faturamento, recebimentos, clientes
 * ativos, atraso, o gráfico e as últimas cobranças ainda não existem no backend: vêm de
 * `painel.mock.ts`, com os números do próprio quadro, que os marca como "Dados ilustrativos".
 * Contratos para assinatura vêm da API de contratos (para quem pode consultá-los); as conversas são
 * as da fila real do Atendimento, para quem pode consultá-lo.
 */
const http = useHttpClient()
const router = useRouter()
const { data: usuario } = useSessao()
const pode = (p: string) => temPermissao(usuario.value, p)
const verAtendimento = computed(() => pode('atendimento:consultar'))

const painel = PAINEL_DEMO
const moeda = (valor: number) =>
  valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const variacao = (v: number) => `${v < 0 ? '–' : '+'} ${Math.abs(v)}%`
const percentualRecebido = Math.round((painel.recebido / painel.faturado) * 100)

const SITUACOES: Record<SituacaoCobranca, { rotulo: string; ponto: string }> = {
  PAGO: { rotulo: 'Pago', ponto: ponto10Destaque },
  PENDENTE: { rotulo: 'Pendente', ponto: ponto10Amarelo },
  VENCIDA: { rotulo: 'Vencida', ponto: ponto10Vermelho },
}

const filtroAguardandoAssinatura = {
  aba: 'aguardando' as const,
  situacoes: [],
  documentos: [],
  de: '',
  ate: '',
  busca: '',
  ordem: '' as const,
  pagina: 0,
  tamanho: 1,
}
const contratos = useQuery({
  queryKey: chavesContratos.lista(filtroAguardandoAssinatura),
  queryFn: () => listarContratos(http, filtroAguardandoAssinatura),
  enabled: computed(() => pode('contratos:consultar')),
})
const paraAssinatura = computed(() => contratos.data.value?.contagens.aguardando)

// Mesma consulta do contador do menu (fila "Aguardando"), atualizada no mesmo intervalo.
const aguardando = useQuery({
  queryKey: chavesAtendimento.fila('AGUARDANDO', '', 0),
  queryFn: () => listarFila(http, 'AGUARDANDO', '', 0),
  enabled: verAtendimento,
  refetchInterval: INTERVALO_MS,
})
const emAndamento = useQuery({
  queryKey: chavesAtendimento.fila('EM_ANDAMENTO', '', 0),
  queryFn: () => listarFila(http, 'EM_ANDAMENTO', '', 0),
  enabled: verAtendimento,
  refetchInterval: INTERVALO_MS,
})
const semResposta = computed(() => aguardando.data.value?.contagens.aguardando)
const UM_DIA_MS = 24 * 60 * 60 * 1000
// "Última há mais de 24 horas" só quando é verdade para alguma conversa da fila.
const antigaNaFila = computed(() =>
  (aguardando.data.value?.itens ?? []).some(
    (c) => c.ultimaMensagemEm && Date.now() - new Date(c.ultimaMensagemEm).getTime() > UM_DIA_MS,
  ),
)
const conversas = computed(() =>
  [...(aguardando.data.value?.itens ?? []), ...(emAndamento.data.value?.itens ?? [])]
    .sort((a, b) => (b.ultimaMensagemEm ?? '').localeCompare(a.ultimaMensagemEm ?? ''))
    .slice(0, 3),
)

const numero = (n?: number) => (n === undefined ? '—' : n.toLocaleString('pt-BR'))
const ATENCAO = computed(() => [
  {
    titulo: `${painel.faturasVencidas} faturas vencidas`,
    texto: `Total de ${moeda(painel.emAtraso)}`,
    icone: arquivo24,
    para: { name: 'cobrancas', query: { situacao: 'VENCIDA,PARCIAL' } },
  },
  {
    titulo: `${numero(paraAssinatura.value)} contratos para assinatura`,
    texto: 'Aguardando sua ação',
    icone: arquivo24,
    para: { name: 'contratos', query: { situacao: 'aguardando' } },
  },
  ...(verAtendimento.value
    ? [
        {
          titulo: `${numero(semResposta.value)} conversas sem resposta`,
          texto: antigaNaFila.value ? 'Última há mais de 24 horas' : 'Na fila do atendimento',
          icone: conversa24,
          para: { name: 'atendimento' },
        },
      ]
    : []),
])

/** Hora para hoje; "Ontem" ou a data para os demais dias. */
function quando(instante?: string | null) {
  if (!instante) return ''
  const data = new Date(instante)
  const hoje = new Date()
  const ontem = new Date(hoje.getFullYear(), hoje.getMonth(), hoje.getDate() - 1)
  if (data.toDateString() === hoje.toDateString()) return formatarHora(instante)
  if (data.toDateString() === ontem.toDateString()) return 'Ontem'
  return formatarData(instante)
}

const nomeDe = (c: {
  associado?: { nome: string }
  contatoNome?: string
  contatoNumero?: string
}) => c.associado?.nome ?? c.contatoNome ?? c.contatoNumero ?? 'Cliente (app)'
const POSICOES_MESES = [56, 208, 362, 510.5, 664.5, 816]
</script>

<template>
  <main v-if="usuario" class="pagina-painel">
    <header class="cabecalho">
      <div class="titulos">
        <h1>Visão geral</h1>
        <p>Acompanhe sua operação.</p>
      </div>
      <label class="seletor seletor--grande">
        <span class="visualmente-oculto">Competência</span>
        <img :src="calendario24" alt="" width="24" height="24" />
        <select>
          <option>{{ painel.competencia }}</option>
        </select>
        <img :src="setaAbaixo24" alt="" width="24" height="24" />
      </label>
      <RouterLink
        v-if="pode('associados:cadastrar')"
        :to="{ name: 'associado-novo' }"
        class="novo-cliente"
      >
        <img :src="maisCirculo24" alt="" width="24" height="24" />
        Novo cliente
      </RouterLink>
    </header>

    <ul class="indicadores" aria-label="Indicadores do mês">
      <li class="indicador">
        <span class="rotulo">Faturado no mês</span>
        <strong>{{ moeda(painel.faturado) }}</strong>
        <span class="delta">
          <b>{{ variacao(painel.variacaoFaturado) }}</b> vs. mês anterior
        </span>
      </li>
      <li class="indicador">
        <span class="rotulo">Recebido</span>
        <strong>{{ moeda(painel.recebido) }}</strong>
        <span class="nota">{{ percentualRecebido }}% do faturado</span>
        <span
          class="progresso"
          role="progressbar"
          aria-label="Recebido do faturado"
          :aria-valuenow="percentualRecebido"
          aria-valuemin="0"
          aria-valuemax="100"
        >
          <span :style="{ width: `${percentualRecebido}%` }" />
        </span>
      </li>
      <li class="indicador">
        <span class="rotulo">Clientes ativos</span>
        <strong>{{ numero(painel.clientesAtivos) }}</strong>
        <span class="delta">
          <b>{{ variacao(painel.variacaoClientes) }}</b> vs. mês anterior
        </span>
      </li>
      <li class="indicador">
        <span class="rotulo">Em atraso</span>
        <strong>{{ moeda(painel.emAtraso) }}</strong>
        <span class="delta">
          <b>{{ variacao(painel.variacaoAtraso) }}</b> vs. mês anterior
        </span>
      </li>
    </ul>

    <div class="fileira">
      <section class="cartao grafico" aria-labelledby="titulo-grafico">
        <div class="topo-cartao">
          <h2 id="titulo-grafico">Faturamento e recebimentos</h2>
          <span class="legenda"><img :src="ponto12Destaque" alt="" />Faturado</span>
          <span class="legenda"><img :src="ponto12VerdeClaro" alt="" />Recebido</span>
          <label class="seletor seletor--pequeno">
            <span class="visualmente-oculto">Período do gráfico</span>
            <select>
              <option>Últimos 6 meses</option>
            </select>
            <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
          </label>
        </div>
        <figure class="area-grafico">
          <img
            class="plot"
            :src="grafico"
            :alt="`Faturado e recebido de ${MESES_GRAFICO[0]} a ${MESES_GRAFICO[5]} (dados ilustrativos)`"
            width="772"
            height="162"
          />
          <span class="eixo-y" style="top: -2px; left: 8px">400 mil</span>
          <span class="eixo-y" style="top: 35.5px; left: 8px">300 mil</span>
          <span class="eixo-y" style="top: 73px; left: 8px">200 mil</span>
          <span class="eixo-y" style="top: 110.5px; left: 10px">100 mil</span>
          <span class="eixo-y" style="top: 148px; left: 45px">0</span>
          <span
            v-for="(mes, i) in MESES_GRAFICO"
            :key="mes"
            class="eixo-x"
            :style="{ left: `${POSICOES_MESES[i]}px` }"
            >{{ mes }}</span
          >
        </figure>
      </section>

      <section class="cartao atencao" aria-labelledby="titulo-atencao">
        <div class="topo-cartao">
          <h2 id="titulo-atencao">Precisa de atenção</h2>
          <img :src="seta24" alt="" width="24" height="24" />
        </div>
        <RouterLink v-for="a in ATENCAO" :key="a.texto" :to="a.para" class="item-atencao">
          <span class="circulo"><img :src="a.icone" alt="" width="24" height="24" /></span>
          <span class="textos">
            <strong>{{ a.titulo }}</strong>
            <span>{{ a.texto }}</span>
          </span>
          <img :src="seta24" alt="" width="24" height="24" />
        </RouterLink>
      </section>
    </div>

    <div class="fileira fileira--topo">
      <section class="cartao cobrancas" aria-labelledby="titulo-cobrancas">
        <div class="topo-cartao">
          <h2 id="titulo-cobrancas">Últimas faturas</h2>
          <RouterLink :to="{ name: 'cobrancas' }" class="ver"> Ver todas </RouterLink>
        </div>
        <table>
          <thead>
            <tr>
              <th scope="col">Cliente</th>
              <th scope="col">Referência</th>
              <th scope="col">Vencimento</th>
              <th scope="col">Valor</th>
              <th scope="col">Status</th>
              <th scope="col"><span class="visualmente-oculto">Ações</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in painel.ultimasCobrancas" :key="c.cliente">
              <td>{{ c.cliente }}</td>
              <td class="secundario">{{ c.referencia }}</td>
              <td class="secundario">{{ c.vencimento }}</td>
              <td>{{ moeda(c.valor) }}</td>
              <td>
                <span class="situacao">
                  <img :src="SITUACOES[c.situacao].ponto" alt="" width="10" height="10" />
                  {{ SITUACOES[c.situacao].rotulo }}
                </span>
              </td>
              <td class="col-acoes">
                <RouterLink
                  :to="{ name: 'em-breve', params: { modulo: 'cobrancas' } }"
                  :aria-label="`Ações da fatura de ${c.cliente}`"
                >
                  <img :src="reticencias24" alt="" width="24" height="24" />
                </RouterLink>
              </td>
            </tr>
          </tbody>
        </table>
      </section>

      <section v-if="verAtendimento" class="cartao conversas" aria-labelledby="titulo-atendimento">
        <div class="topo-cartao">
          <h2 id="titulo-atendimento">Atendimento</h2>
          <RouterLink :to="{ name: 'atendimento' }" class="ver">Ver todas</RouterLink>
        </div>
        <p v-if="aguardando.isPending.value" role="status" class="vazio">Carregando…</p>
        <p v-else-if="!conversas.length" class="vazio">Nenhuma conversa em curso.</p>
        <template v-else>
          <button
            v-for="c in conversas"
            :key="c.id"
            type="button"
            class="conversa"
            @click="router.push({ name: 'atendimento', query: { id: String(c.id) } })"
          >
            <span class="avatar" aria-hidden="true">{{ iniciais(nomeDe(c)) }}</span>
            <span class="textos">
              <span class="linha">
                <strong>{{ nomeDe(c) }}</strong>
                <time v-if="c.ultimaMensagemEm" :datetime="c.ultimaMensagemEm">
                  {{ quando(c.ultimaMensagemEm) }}
                </time>
              </span>
              <span class="linha linha--secundaria">
                <span class="resumo">
                  {{
                    c.situacao === 'AGUARDANDO'
                      ? 'Aguardando atendimento'
                      : `Com ${c.responsavel?.nome ?? 'responsável'}`
                  }}
                </span>
                <img v-if="c.situacao === 'AGUARDANDO'" :src="ponto9" alt="" width="9" height="9" />
              </span>
            </span>
          </button>
        </template>
      </section>
    </div>

    <p class="nota-rodape">Dados ilustrativos</p>
  </main>
</template>

<style scoped>
/* Content (2:460): 14 px acima e abaixo, 36/32 nas laterais, 16 px entre os blocos. */
.pagina-painel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 14px 32px 14px 36px;
  line-height: normal;
}

.cabecalho {
  display: flex;
  align-items: center;
  gap: 22px;
}

.titulos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.titulos h1 {
  margin: 0;
  font-size: 46px;
  font-weight: 700;
  letter-spacing: -0.92px;
  line-height: normal;
}

.titulos p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 20px;
}

/* Select do protótipo: grande (13 × 18/16 px, ícones de 24 px) e pequeno (8 × 14/12 px). */
.seletor {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.seletor img {
  display: block;
  pointer-events: none;
}

.seletor select {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-weight: 500;
  appearance: none;
  cursor: pointer;
}

.seletor select:focus-visible {
  outline: none;
}

.seletor:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.seletor--grande {
  gap: 14px;
  padding: 13px 16px 13px 18px;
}

.seletor--grande select {
  font-size: 18px;
}

.seletor--pequeno {
  gap: 10px;
  padding: 8px 12px 8px 14px;
}

.seletor--pequeno select {
  font-size: 14px;
}

/* Button/Primary: 15 × 30 px, ícone de 24 px a 12 px do texto de 19 px, sombra verde. */
.novo-cliente {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 12px;
  padding: 15px 30px;
  border-radius: 10px;
  background: var(--gradiente-primario);
  color: var(--cor-texto-sobre-destaque);
  font-size: 19px;
  font-weight: 500;
  text-decoration: none;
  filter: drop-shadow(0 6px 7px rgb(26 140 64 / 25%));
}

.novo-cliente img {
  display: block;
}

/* KPIs: 16 px entre os cartões; o traço verde de 82 px aparece colado no topo (1 px visível). */
.indicadores {
  position: relative;
  display: flex;
  gap: 16px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.indicadores::before {
  position: absolute;
  top: 0;
  left: 2px;
  width: 82px;
  height: 1px;
  background: var(--cor-destaque);
  content: '';
}

.indicador {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  padding: 22px 28px 22px 30px;
  border: 1px solid var(--cor-borda);
  border-radius: 16px;
  background: var(--cor-superficie);
  filter: drop-shadow(0 4px 9px rgb(20 64 31 / 6%));
  white-space: nowrap;
}

.indicador .rotulo {
  font-size: 18px;
}

.indicador strong {
  font-size: 37px;
  font-weight: 600;
}

.delta,
.nota {
  color: var(--cor-texto-2);
  font-size: 18px;
}

.delta b {
  margin-right: 4px;
  color: var(--cor-destaque);
  font-weight: 600;
}

.progresso {
  display: block;
  width: 260px;
  max-width: 100%;
  height: 10px;
  overflow: hidden;
  border-radius: 5px;
  background: var(--cor-superficie-2);
}

.progresso span {
  display: block;
  height: 10px;
  border-radius: 5px;
  background: linear-gradient(90deg, #1c8a3a, #4cc764);
}

.fileira {
  display: flex;
  gap: 18px;
  align-items: stretch;
}

.fileira--topo {
  align-items: flex-start;
}

.cartao {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  min-width: 0;
  margin: 0;
  padding: 20px 22px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 16px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
}

.cartao.grafico {
  flex: 1 0 0;
  justify-content: space-between;
}

.cartao.atencao {
  flex: 0 0 400px;
  gap: 4px;
}

.cartao.cobrancas {
  flex: 1 0 0;
  gap: 10px;
}

.cartao.conversas {
  flex: 0 0 400px;
  align-self: stretch;
  gap: 2px;
}

.topo-cartao {
  display: flex;
  align-items: center;
  gap: 20px;
}

.topo-cartao h2 {
  flex: 1 0 0;
  margin: 0;
  font-size: 21px;
  font-weight: 600;
}

.topo-cartao img {
  display: block;
}

.legenda {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--cor-texto-2);
  font-size: 14px;
}

.ver {
  color: var(--cor-destaque);
  font-size: 15px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
}

/* Chart (2:548): 840 × 192, plot de 772 × 162 a 62 px da esquerda e os rótulos dos eixos. */
.area-grafico {
  position: relative;
  width: 840px;
  max-width: 100%;
  height: 192px;
  margin: 0;
  overflow: hidden;
}

.plot {
  position: absolute;
  top: 0;
  left: 62px;
  display: block;
}

.eixo-y,
.eixo-x {
  position: absolute;
  color: var(--cor-texto-2);
  white-space: nowrap;
}

.eixo-y {
  font-size: 13px;
}

.eixo-x {
  top: 170px;
  font-size: 14px;
}

/* List/Attention Item: 12 px acima e abaixo, círculo de 56 px a 20 px do texto. */
.item-atencao {
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  text-decoration: none;
}

.item-atencao:last-child {
  border-bottom: none;
}

.item-atencao img {
  display: block;
  flex-shrink: 0;
}

.circulo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  border-radius: 28px;
  background: var(--cor-destaque-suave);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.item-atencao strong {
  font-size: 18px;
  font-weight: 500;
  white-space: nowrap;
}

.item-atencao .textos > span {
  color: var(--cor-texto-2);
  font-size: 15px;
}

/* Últimas faturas: cabeçalho de 31 px e linhas de 38 px (7 px acima e abaixo). */
table {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
}

th {
  padding: 7px 0;
  border: none;
  border-bottom: 10px solid transparent;
  background: var(--cor-superficie-2);
  background-clip: padding-box;
  color: var(--cor-texto-2);
  font-size: 14px;
  font-weight: 400;
  text-align: left;
}

th:first-child {
  width: 199px;
  padding-left: 6px;
  border-radius: 6px 0 0 6px;
}

th:nth-child(2) {
  width: 143px;
}

th:nth-child(3) {
  width: 146px;
}

th:nth-child(4) {
  width: 150px;
}

th:last-child {
  width: 38px;
  border-radius: 0 6px 6px 0;
}

/* As linhas são filhas do cartão no quadro: 10 px entre elas, depois da divisória. */
td {
  padding: 7px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 15px;
  white-space: nowrap;
}

tbody tr:not(:first-child) td {
  padding-top: 17px;
}

tbody tr:last-child td {
  border-bottom: none;
}

td:first-child {
  padding-left: 6px;
}

td:last-child {
  padding-right: 14px;
}

.secundario {
  color: var(--cor-texto-2);
}

.situacao {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.col-acoes {
  line-height: 0;
}

.col-acoes a {
  display: inline-block;
}

/* List/Chat Item: 9 px acima e abaixo, avatar de 50 px a 14 px do texto. */
.conversa {
  display: flex;
  align-items: center;
  gap: 14px;
  width: 100%;
  padding: 9px 0;
  border: none;
  border-bottom: 1px solid var(--cor-borda);
  background: none;
  color: var(--cor-texto);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.conversa:last-child {
  border-bottom: none;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 50px;
  height: 50px;
  border-radius: 25px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 17px;
  font-weight: 500;
}

.linha {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.linha strong {
  flex: 1 0 0;
  overflow: hidden;
  font-size: 17px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.linha time {
  color: var(--cor-texto-2);
  font-size: 14px;
  white-space: nowrap;
}

.linha--secundaria .resumo {
  flex: 1 0 0;
  overflow: hidden;
  color: var(--cor-texto-2);
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.linha--secundaria img {
  display: block;
  flex-shrink: 0;
}

.vazio {
  margin: 0;
  padding: 12px 0;
  color: var(--cor-texto-2);
  font-size: 15px;
}

.nota-rodape {
  align-self: flex-end;
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 12px;
}
</style>
