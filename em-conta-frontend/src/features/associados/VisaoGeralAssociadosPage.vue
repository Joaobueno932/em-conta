<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRouter, type RouteLocationRaw } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import alerta15 from '@/shared/assets/figma/alerta-15-alerta.svg'
import alerta24 from '@/shared/assets/figma/alerta-24-alerta.svg'
import arquivo24 from '@/shared/assets/figma/arquivo-24-destaque.svg'
import assinatura17 from '@/shared/assets/figma/assinatura-17-destaque.svg'
import assinatura24 from '@/shared/assets/figma/assinatura-24-destaque.svg'
import checkCirculo17 from '@/shared/assets/figma/check-circulo-17-destaque.svg'
import checkCirculo24 from '@/shared/assets/figma/check-circulo-24-destaque.svg'
import editar17 from '@/shared/assets/figma/editar-17-texto.svg'
import maisCirculo17 from '@/shared/assets/figma/mais-circulo-17-destaque.svg'
import maisCirculo19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import pessoas24 from '@/shared/assets/figma/pessoas-24-destaque.svg'
import relogio24 from '@/shared/assets/figma/relogio-24-info.svg'
import seta17 from '@/shared/assets/figma/seta-direita-17-texto2.svg'
import seta24 from '@/shared/assets/figma/seta-direita-24-texto2.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'

import { chaves, formatarData, listarAssociados, type FiltroAssociados } from './associados-api'
import { chavesContratos, listarContratos } from './contratos/contratos-api'
import { chavesHistoricoGeral, consultarHistoricoGeral } from './historico/historico-api'
import type { FiltroHistorico, RegistroHistorico } from './historico/historico-tipos'
import { CATEGORIAS } from './pendencias/categoria'
import {
  chavesPendencias,
  listarPendencias,
  type FiltroPendencias,
} from './pendencias/pendencias-api'
import { dataCurta, HOJE_DEMO } from './simulacao.mock'

/**
 * Visão geral de Associados (AS-01, lida pelo MCP figma): indicadores, associados recentes, o que
 * precisa de atenção, pendências e histórico recentes. Total, PF/PJ e os cadastros recentes vêm da
 * API, assim como as pendências, o histórico e as assinaturas parciais (contratos). A situação do cliente (ativo, aguardando ativação, em contratação, inativo)
 * ainda não existe no backend: os indicadores e a coluna mostram "—" (docs/lacunas-backend.md).
 */
const http = useHttpClient()
const router = useRouter()
const { data: sessao } = useSessao()
const podeCadastrar = computed(() => temPermissao(sessao.value, 'associados:cadastrar'))

const consulta = (mudancas: Partial<FiltroAssociados>): FiltroAssociados => ({
  busca: '',
  tipo: '',
  ordenacao: 'NOME',
  pagina: 0,
  tamanho: 1,
  ...mudancas,
})
const contagem = (filtro: FiltroAssociados) =>
  useQuery({ queryKey: chaves.lista(filtro), queryFn: () => listarAssociados(http, filtro) })
const total = contagem(consulta({}))
const pf = contagem(consulta({ tipo: 'PF' }))
const pj = contagem(consulta({ tipo: 'PJ' }))
const recentes = contagem(consulta({ ordenacao: 'CADASTRO_RECENTE', tamanho: 5 }))

const filtroPendencias: FiltroPendencias = {
  aba: 'abertas',
  busca: '',
  categoria: '',
  responsavel: '',
  associado: '',
  de: '',
  ate: '',
  ordem: '-identificada',
  pagina: 0,
  tamanho: 4,
}
const pendencias = useQuery({
  queryKey: chavesPendencias.lista(filtroPendencias),
  queryFn: () => listarPendencias(http, filtroPendencias),
})
const filtroParciais = {
  aba: 'todos' as const,
  situacoes: ['PARCIAL' as const],
  documentos: [],
  de: '',
  ate: '',
  busca: '',
  ordem: '' as const,
  pagina: 0,
  tamanho: 1,
}
const parciais = useQuery({
  queryKey: chavesContratos.lista(filtroParciais),
  queryFn: () => listarContratos(http, filtroParciais),
  enabled: computed(() => temPermissao(sessao.value, 'contratos:consultar')),
})
const filtroHistorico: FiltroHistorico = {
  busca: '',
  categoria: '',
  associado: '',
  autor: '',
  acao: '',
  origem: '',
  // Os mais recentes, sem limite de período.
  de: '',
  ate: '',
  ordem: '',
  pagina: 0,
  tamanho: 4,
}
const historico = useQuery({
  queryKey: chavesHistoricoGeral.lista(filtroHistorico),
  queryFn: () => consultarHistoricoGeral(http, filtroHistorico),
  enabled: computed(() => temPermissao(sessao.value, 'associados:consultar-historico')),
})

const numero = (n: number | undefined) => (n === undefined ? '—' : n.toLocaleString('pt-BR'))
const comPendencias = computed(() => pendencias.data.value?.contagens.associados)

const INDICADORES = computed(() => [
  {
    rotulo: 'Total de associados',
    valor: numero(total.data.value?.totalItens),
    nota:
      pf.data.value && pj.data.value
        ? `${numero(pf.data.value.totalItens)} PF · ${numero(pj.data.value.totalItens)} PJ`
        : '—',
    icone: pessoas24,
    para: { name: 'associados' },
  },
  {
    rotulo: 'Ativos',
    valor: '—',
    nota: '1ª fatura emitida acima de R$ 0,00',
    icone: checkCirculo24,
    para: { name: 'associados' },
  },
  {
    rotulo: 'Aguardando ativação',
    valor: '—',
    nota: 'Sem 1ª fatura emitida',
    icone: relogio24,
    para: { name: 'associados' },
  },
  {
    rotulo: 'Em contratação',
    valor: '—',
    nota: 'Cadastro ou contrato em andamento',
    icone: arquivo24,
    para: { name: 'associados' },
  },
  {
    rotulo: 'Com pendências',
    valor: numero(comPendencias.value),
    nota: 'Cadastrais — independem da situação',
    icone: alerta24,
    para: { name: 'pendencias' },
  },
])

const plural = (n: number | undefined, um: string, varios: string) =>
  `${numero(n)} ${n === 1 ? um : varios}`
const ATENCAO = computed(() => [
  {
    titulo: plural(comPendencias.value, 'associado com pendências', 'associados com pendências'),
    texto: plural(
      pendencias.data.value?.contagens.abertas,
      'pendência cadastral em aberto',
      'pendências cadastrais em aberto',
    ),
    icone: alerta24,
    tom: 'alerta',
    para: { name: 'pendencias' } as RouteLocationRaw,
  },
  {
    titulo: '— aguardando ativação',
    texto: 'Sem 1ª fatura emitida',
    icone: relogio24,
    tom: 'info',
    para: { name: 'associados' } as RouteLocationRaw,
  },
  {
    titulo: plural(parciais.data.value?.totalItens, 'assinatura parcial', 'assinaturas parciais'),
    texto: 'Contratos aguardando signatários',
    icone: assinatura24,
    tom: 'destaque',
    para: { name: 'contratos', query: { assinatura: 'parcial' } } as RouteLocationRaw,
  },
])

// Hora do histórico como no quadro: "Hoje, 08:10", "Ontem, 16:42" e "17/10, 11:05".
function quando(iso: string): string {
  const dia = iso.slice(0, 10)
  const hora = iso.slice(11, 16)
  const ontem = new Date(`${HOJE_DEMO}T12:00:00`)
  ontem.setDate(ontem.getDate() - 1)
  if (dia === HOJE_DEMO) return `Hoje, ${hora}`
  if (dia === ontem.toISOString().slice(0, 10)) return `Ontem, ${hora}`
  return `${dataCurta(iso).slice(0, 5)}, ${hora}`
}
function iconeDo(r: RegistroHistorico): string {
  if (r.acao === 'CRIACAO' && r.categoria === 'CADASTRO') return maisCirculo17
  if (r.categoria === 'CONTRATOS') return assinatura17
  if (r.acao === 'MUDANCA_SITUACAO' || r.origem === 'AUTOMATICA') return checkCirculo17
  return editar17
}
</script>

<template>
  <main class="pagina-conteudo">
    <CabecalhoPagina
      variante="modulo"
      titulo="Visão geral"
      subtitulo="Acompanhe a base de associados da Em Conta."
    >
      <template #acoes>
        <BotaoAcao
          v-if="podeCadastrar"
          variante="primario"
          :icone="maisCirculo19"
          :para="{ name: 'associado-novo' }"
        >
          Novo associado
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <nav class="indicadores" aria-label="Indicadores de associados">
      <RouterLink v-for="i in INDICADORES" :key="i.rotulo" :to="i.para" class="indicador">
        <img :src="i.icone" alt="" />
        <span class="textos">
          <span class="rotulo">{{ i.rotulo }}</span>
          <strong>{{ i.valor }}</strong>
          <span class="nota">{{ i.nota }}</span>
        </span>
      </RouterLink>
    </nav>

    <div class="fileira">
      <section class="cartao recentes" aria-labelledby="titulo-recentes">
        <div class="titulo">
          <h2 id="titulo-recentes">Associados recentes</h2>
          <RouterLink :to="{ name: 'associados' }" class="ver">Ver todos</RouterLink>
        </div>
        <table>
          <thead>
            <tr>
              <th scope="col">Associado</th>
              <th scope="col" class="col-tipo">Tipo</th>
              <th scope="col" class="col-situacao">Situação do cliente</th>
              <th scope="col" class="col-data">Cadastrado em</th>
              <th scope="col" class="col-abrir"><span class="visualmente-oculto">Abrir</span></th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="a in recentes.data.value?.itens ?? []"
              :key="a.id"
              @click="router.push({ name: 'associado', params: { id: a.id } })"
            >
              <td class="nome">
                <RouterLink :to="{ name: 'associado', params: { id: a.id } }" @click.stop>
                  {{ a.nome }}
                </RouterLink>
              </td>
              <td class="secundario">{{ a.tipo }}</td>
              <td class="sem-dado">—</td>
              <td class="secundario">{{ formatarData(a.criadoEm) }}</td>
              <td class="col-abrir"><img :src="seta17" alt="" /></td>
            </tr>
          </tbody>
        </table>
        <p v-if="recentes.data.value && !recentes.data.value.itens.length" class="vazio">
          Nenhum associado cadastrado ainda.
        </p>
      </section>

      <section class="cartao atencao" aria-labelledby="titulo-atencao">
        <div class="titulo">
          <h2 id="titulo-atencao">Precisa de atenção</h2>
        </div>
        <RouterLink v-for="a in ATENCAO" :key="a.texto" :to="a.para" class="item-atencao">
          <span class="circulo" :class="`circulo--${a.tom}`"><img :src="a.icone" alt="" /></span>
          <span class="textos">
            <strong>{{ a.titulo }}</strong>
            <span>{{ a.texto }}</span>
          </span>
          <img :src="seta24" alt="" />
        </RouterLink>
      </section>
    </div>

    <div class="fileira">
      <section class="cartao" aria-labelledby="titulo-pendencias">
        <div class="titulo">
          <h2 id="titulo-pendencias">Pendências recentes</h2>
          <RouterLink :to="{ name: 'pendencias' }" class="ver">Ver pendências</RouterLink>
        </div>
        <ul class="lista">
          <li v-for="p in pendencias.data.value?.itens ?? []" :key="p.id">
            <RouterLink :to="{ name: 'pendencias' }" class="item-pendencia">
              <span class="textos">
                <strong>{{ p.associado }}</strong>
                <span>{{ p.descricao }}</span>
              </span>
              <span class="pendencia">
                <img :src="alerta15" alt="" />
                {{ CATEGORIAS[p.categoria].rotulo }}
              </span>
              <span class="data">{{ dataCurta(p.identificadaEm) }}</span>
              <img :src="seta17" alt="" />
            </RouterLink>
          </li>
        </ul>
      </section>

      <section class="cartao historico" aria-labelledby="titulo-historico">
        <div class="titulo">
          <h2 id="titulo-historico">Histórico recente</h2>
          <RouterLink :to="{ name: 'historico-alteracoes' }" class="ver">Ver histórico</RouterLink>
        </div>
        <ul class="lista">
          <li v-for="r in historico.data.value?.itens ?? []" :key="r.id">
            <RouterLink :to="{ name: 'historico-alteracoes' }" class="item-historico">
              <span class="ponto"><img :src="iconeDo(r)" alt="" /></span>
              <span class="textos">
                <strong>{{ r.titulo }} — {{ r.associado }}</strong>
                <span>{{ r.complemento }}</span>
              </span>
              <span class="data">{{ quando(r.em) }}</span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </div>

    <p class="nota-dados">
      Pendências e contratos: dados ilustrativos. Situação do cliente ainda sem dados.
    </p>
  </main>
</template>

<style scoped>
.indicadores {
  display: flex;
  gap: 14px;
}

/* Indicadores (AS-01): 18 × 16 px de respiro, ícone de 24 px a 14 px do texto. */
.indicador {
  display: flex;
  flex: 1 0 0;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
  padding: 18px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  line-height: normal;
  text-decoration: none;
}

.indicador:hover {
  border-color: var(--cor-destaque-borda);
}

.indicador img,
.cartao img {
  display: block;
  flex-shrink: 0;
}

.indicador .textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.indicador .rotulo {
  font-size: 13px;
}

.indicador strong {
  font-size: 24px;
  font-weight: 600;
}

.indicador .nota {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.fileira {
  display: flex;
  gap: 16px;
  align-items: stretch;
}

.cartao {
  box-sizing: border-box;
  margin: 0;
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
  line-height: normal;
}

.cartao.atencao {
  flex: 0 0 430px;
  gap: 4px;
}

.cartao.historico {
  gap: 2px;
}

.titulo {
  display: flex;
  align-items: center;
  gap: 10px;
}

.titulo h2 {
  flex: 1 0 0;
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.ver {
  color: var(--cor-destaque);
  font-size: 14px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
}

/* Associados recentes: cabeçalho de 31 px e linhas de 40 px. */
table {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
}

th {
  padding: 8px 0;
  border-bottom: 12px solid transparent;
  background: var(--cor-superficie-2);
  background-clip: padding-box;
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

th:first-child {
  padding-left: 10px;
  border-radius: 6px 0 0 6px;
}

th:last-child {
  padding-right: 10px;
  border-radius: 0 6px 6px 0;
}

.col-tipo {
  width: 60px;
}

.col-situacao {
  width: 200px;
}

.col-data {
  width: 130px;
}

.col-abrir {
  width: 34px;
}

td {
  padding: 11px 0;
  overflow: hidden;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* As linhas são filhas do cartão no quadro: 12 px entre elas, depois da divisória. */
tbody tr:not(:first-child) td {
  padding-top: 23px;
}

tbody tr:last-child td {
  border-bottom: none;
}

td:first-child {
  padding-left: 10px;
}

td:last-child {
  padding-right: 10px;
}

tbody tr {
  cursor: pointer;
}

tbody tr:hover td {
  background: var(--cor-fundo);
}

.nome a {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  text-decoration: none;
}

.secundario {
  color: var(--cor-texto-2);
}

.sem-dado {
  color: var(--cor-texto-3);
  font-size: 14px;
}

.vazio {
  margin: 0;
  padding: 12px 10px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

/* Precisa de atenção: itens de 80 px com círculo de 56 px. */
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

.circulo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  border-radius: 28px;
}

.circulo--alerta {
  background: var(--cor-alerta-suave);
}

.circulo--info {
  background: var(--cor-info-fundo);
}

.circulo--destaque {
  background: var(--cor-destaque-suave);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  min-width: 0;
}

.item-atencao .textos {
  gap: 4px;
}

.item-atencao strong {
  font-size: 18px;
  font-weight: 500;
}

.item-atencao .textos span {
  color: var(--cor-texto-2);
  font-size: 15px;
}

/* Pendências: 12 px entre os itens; histórico: 2 px (gap dos cartões no quadro). */
.lista {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.historico .lista {
  gap: 2px;
}

.lista li:not(:last-child) a {
  border-bottom: 1px solid var(--cor-borda);
}

.item-pendencia,
.item-historico {
  display: flex;
  gap: 12px;
  padding: 10px 0;
  color: var(--cor-texto);
  text-decoration: none;
}

.item-pendencia {
  align-items: center;
}

.item-historico {
  align-items: flex-start;
  gap: 14px;
}

.item-pendencia .textos,
.item-historico .textos {
  gap: 2px;
}

.item-pendencia strong,
.item-historico strong {
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-pendencia .textos span,
.item-historico .textos span {
  overflow: hidden;
  color: var(--cor-texto-2);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pendencia {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-alerta);
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
}

.data {
  color: var(--cor-texto-3);
  font-size: 12px;
  white-space: nowrap;
}

.ponto {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 16px;
  background: var(--cor-destaque-suave);
}
</style>
