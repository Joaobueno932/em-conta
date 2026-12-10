<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import atualizar14 from '@/shared/assets/figma/atualizar-14-texto2.svg'
import calendario18 from '@/shared/assets/figma/calendario-18-texto.svg'
import funil31 from '@/shared/assets/figma/funil-31-destaque.svg'
import informacao17 from '@/shared/assets/figma/informacao-17-info.svg'
import kanban19 from '@/shared/assets/figma/kanban-19-texto.svg'
import setaAbaixo17 from '@/shared/assets/figma/seta-abaixo-17-texto.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'

import {
  chavesFunil,
  contarAbertas,
  ORIGENS_FILTRO,
  resumoFunil,
  rotuloEtapa,
  type Origem,
} from './funil-api'

/**
 * Funil de vendas — Visão geral (FV-01 lido pelo MCP figma; FV-02 a FV-06 pelo PDF e pelo estado
 * vazio de FV-05): indicadores da coorte (oportunidades criadas no mês), o funil por etapa
 * alcançada com a reconciliação, perdidas por motivo, não se encaixam por critério e abertas por
 * etapa. Dados da API (/funil/resumo, M10); mês, responsável e origem vivem na URL.
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

const doisDigitos = (n: number) => String(n).padStart(2, '0')
/** Os últimos 6 meses (AAAA-MM), do atual para trás. */
const PERIODOS = (() => {
  const hoje = new Date()
  return Array.from({ length: 6 }, (_, i) => {
    const d = new Date(hoje.getFullYear(), hoje.getMonth() - i, 1)
    const fim = i === 0 ? hoje : new Date(d.getFullYear(), d.getMonth() + 1, 0)
    const valor = `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}`
    const br = (x: Date) =>
      `${doisDigitos(x.getDate())}/${doisDigitos(x.getMonth() + 1)}/${x.getFullYear()}`
    const iso = (x: Date) =>
      `${x.getFullYear()}-${doisDigitos(x.getMonth() + 1)}-${doisDigitos(x.getDate())}`
    return { valor, rotulo: `${br(d)} – ${br(fim)}`, inicio: iso(d), fim: iso(fim) }
  })
})()
const ATUAL = PERIODOS[0]!.valor
const texto = (v: unknown) => (typeof v === 'string' ? v : '')
const filtro = computed(() => ({
  periodo: PERIODOS.some((p) => p.valor === texto(route.query.periodo))
    ? texto(route.query.periodo)
    : ATUAL,
  responsavel: /^\d+$/.test(texto(route.query.responsavel)) ? texto(route.query.responsavel) : '',
  origem: (ORIGENS_FILTRO as string[]).includes(texto(route.query.origem))
    ? (texto(route.query.origem) as Origem)
    : ('' as const),
}))
const periodo = computed(() => PERIODOS.find((p) => p.valor === filtro.value.periodo)!)
function aplicar(mudancas: Partial<{ periodo: string; responsavel: string; origem: string }>) {
  const f = { ...filtro.value, ...mudancas }
  const q = Object.fromEntries(
    Object.entries({ ...f, periodo: f.periodo === ATUAL ? '' : f.periodo }).filter(([, v]) => v),
  )
  void router.push({ query: q })
}
const temFiltro = computed(() => !!(filtro.value.responsavel || filtro.value.origem))

const equipe = useQuery({ queryKey: ['funil', 'equipe'], queryFn: () => listarEquipe(http) })
const abertas = useQuery({ queryKey: chavesFunil.abertas, queryFn: () => contarAbertas(http) })
const consulta = useQuery({
  queryKey: computed(() => chavesFunil.resumo(filtro.value)),
  queryFn: () =>
    resumoFunil(http, {
      inicio: periodo.value.inicio,
      fim: periodo.value.fim,
      responsavelId: filtro.value.responsavel,
      origem: filtro.value.origem,
    }),
})
const r = computed(() => consulta.data.value)
const carregando = computed(() => consulta.isPending.value)
const vazio = computed(() => !!r.value && r.value.entradas === 0)
const atualizadoEm = computed(() => {
  const d = new Date(consulta.dataUpdatedAt.value || Date.now())
  return `${doisDigitos(d.getDate())}/${doisDigitos(d.getMonth() + 1)}/${d.getFullYear()} às ${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`
})

const pct = (a: number, b: number) =>
  b
    ? `${((a / b) * 100).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`
    : '—'
const num = (n: number | undefined) => (carregando.value || n === undefined ? '—' : n)
const segmentos = computed(() => {
  const x = r.value
  if (!x) return []
  return [
    {
      rotulo: 'Oportunidades recebidas',
      valor: x.entradas,
      taxa: '100%',
      base: 'das entradas',
      largura: 620,
      cor: 'var(--cor-destaque)',
    },
    {
      rotulo: 'Chegaram a Em negociação',
      valor: x.funil.negociacao,
      taxa: pct(x.funil.negociacao, x.entradas),
      base: 'das recebidas',
      largura: 484,
      cor: '#2da852',
    },
    {
      rotulo: 'Chegaram a Pendente assinatura',
      valor: x.funil.pendente,
      taxa: pct(x.funil.pendente, x.funil.negociacao),
      base: 'de Em negociação',
      largura: 360,
      cor: '#45b566',
    },
    {
      rotulo: 'Convertidas em associados',
      valor: x.convertidas,
      taxa: pct(x.convertidas, x.funil.pendente),
      base: 'de Pendente assinatura',
      largura: 260,
      cor: 'var(--cor-destaque-forte)',
    },
  ]
})
const largura = (total: number, maior: number) =>
  maior ? `${Math.round((total / maior) * 100)}%` : '0%'
const estadoVazio = computed(() =>
  filtro.value.responsavel
    ? {
        titulo: 'Nenhuma oportunidade do responsável',
        texto: 'Não há oportunidades desse responsável. Ajuste o filtro para ver o funil.',
        acao: 'Limpar filtro',
      }
    : filtro.value.origem
      ? {
          titulo: 'Nenhuma oportunidade da origem',
          texto: 'Não há oportunidades dessa origem. Ajuste o filtro para ver o funil.',
          acao: 'Limpar filtro',
        }
      : {
          titulo: 'Nenhuma oportunidade no período',
          texto: `Não houve entradas entre ${periodo.value.rotulo.replace(' – ', ' e ')}. Ajuste o período para ver o funil.`,
          acao: 'Ver período anterior',
        },
)
function acaoVazio() {
  if (temFiltro.value) aplicar({ responsavel: '', origem: '' })
  else {
    const i = PERIODOS.findIndex((p) => p.valor === filtro.value.periodo)
    aplicar({ periodo: PERIODOS[Math.min(i + 1, PERIODOS.length - 1)]!.valor })
  }
}
</script>

<template>
  <main class="pagina-funil">
    <CabecalhoPagina
      titulo="Funil de vendas"
      subtitulo="Entrada, negociação e conversão de oportunidades em associados."
    >
      <template #acoes>
        <BotaoAcao :icone="kanban19" :para="{ name: 'oportunidades' }">Ver oportunidades</BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Funil de vendas"
      :abas="[
        { rotulo: 'Visão geral', para: { name: 'funil' }, ativa: true },
        {
          rotulo: 'Oportunidades',
          contagem: `${abertas.data.value ?? '—'} abertas`,
          para: { name: 'oportunidades' },
          ativa: false,
        },
      ]"
    />

    <div class="filtros">
      <label class="seletor">
        <img :src="calendario18" alt="" width="18" height="18" />
        <select
          aria-label="Período de entrada"
          :value="filtro.periodo"
          @change="aplicar({ periodo: ($event.target as HTMLSelectElement).value })"
        >
          <option v-for="p in PERIODOS" :key="p.valor" :value="p.valor">{{ p.rotulo }}</option>
        </select>
        <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
      </label>
      <label class="seletor">
        <select
          aria-label="Responsável"
          :value="filtro.responsavel"
          @change="aplicar({ responsavel: ($event.target as HTMLSelectElement).value })"
        >
          <option value="">Responsável: todos</option>
          <option v-for="u in equipe.data.value ?? []" :key="u.id" :value="String(u.id)">
            Responsável: {{ u.nome }}
          </option>
        </select>
        <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
      </label>
      <label class="seletor">
        <select
          aria-label="Origem"
          :value="filtro.origem"
          @change="aplicar({ origem: ($event.target as HTMLSelectElement).value })"
        >
          <option value="">Origem: todas</option>
          <option v-for="o in ORIGENS_FILTRO" :key="o" :value="o">Origem: {{ o }}</option>
        </select>
        <img :src="setaAbaixo17" alt="" width="16.8" height="16.8" />
      </label>
      <button
        v-if="temFiltro"
        type="button"
        class="limpar"
        @click="aplicar({ responsavel: '', origem: '' })"
      >
        Limpar filtros
      </button>
      <span class="espaco" />
      <span class="atualizado">
        <img :src="atualizar14" alt="" width="14.4" height="14.4" />
        Atualizado em {{ atualizadoEm }} · coorte = entradas do período
      </span>
    </div>

    <section class="indicadores" aria-label="Indicadores da coorte">
      <CartaoValor
        rotulo="Entradas"
        :valor="num(r?.entradas)"
        legenda="Oportunidades recebidas no período"
        definicao="Oportunidades que entraram no período (coorte)."
      />
      <CartaoValor
        rotulo="Convertidas em associados"
        :valor="num(r?.convertidas)"
        :legenda="`${r && r.entradas ? pct(r.convertidas, r.entradas) : '—'} das entradas · contrato assinado`"
        definicao="Oportunidades da coorte com todas as assinaturas concluídas."
      />
      <CartaoValor
        rotulo="Abertas"
        :valor="num(r?.abertas)"
        legenda="Ainda em andamento nesta coorte"
        definicao="Em Oportunidades, Em negociação ou Pendente assinatura."
      />
      <CartaoValor
        rotulo="Perdidas"
        :valor="num(r?.perdidas)"
        legenda="Desistência antes da assinatura"
        definicao="Encerradas com motivo de perda."
      />
      <CartaoValor
        rotulo="Não se encaixam"
        :valor="num(r?.naoEncaixam)"
        legenda="Fora dos critérios de elegibilidade"
        definicao="Encerradas por critério não atendido."
      />
    </section>

    <div class="conteudo">
      <section class="cartao funil" aria-labelledby="titulo-funil">
        <div class="titulo">
          <h2 id="titulo-funil">Funil de vendas</h2>
          <span class="espaco" />
          <span class="nota">Cada oportunidade é contada uma vez por etapa alcançada</span>
        </div>
        <p v-if="carregando" class="carregando" role="status">Carregando o funil…</p>
        <div v-else-if="vazio" class="estado">
          <EstadoSemResultados
            :titulo="estadoVazio.titulo"
            :texto="estadoVazio.texto"
            :icone="funil31"
            :escala="0.8"
            :acao="estadoVazio.acao"
            @acao="acaoVazio"
          />
        </div>
        <template v-else-if="r">
          <ol class="etapas">
            <li v-for="s in segmentos" :key="s.rotulo">
              <span class="alinhamento">
                <RouterLink
                  :to="{ name: 'oportunidades' }"
                  class="segmento"
                  :style="{ width: `${s.largura}px`, background: s.cor }"
                >
                  <span>{{ s.rotulo }}</span>
                  <strong>{{ s.valor }}</strong>
                </RouterLink>
              </span>
              <span class="taxa">
                <strong>{{ s.taxa }}</strong>
                <span>{{ s.base }}</span>
              </span>
            </li>
          </ol>
          <p class="reconciliacao">
            <img :src="informacao17" alt="" width="16.8" height="16.8" />
            Reconciliação: {{ r.entradas }} entradas = {{ r.convertidas }} associados +
            {{ r.perdidas }} perdidas + {{ r.naoEncaixam }} não se encaixam +
            {{ r.abertas }} abertas. As contagens de avanço ({{ r.entradas }} ›
            {{ r.funil.negociacao }} › {{ r.funil.pendente }} › {{ r.convertidas }}) não são
            somadas.
          </p>
          <p class="explicacao">
            Taxa de conversão = convertidas ÷ entradas da coorte ({{ r.convertidas }} ÷
            {{ r.entradas }} = {{ pct(r.convertidas, r.entradas) }}). Associado convertido ≠ cliente
            Ativo: a ativação ocorre com a 1ª fatura Em Conta acima de R$ 0,00.
          </p>
        </template>
      </section>

      <div class="lateral">
        <section class="cartao" aria-labelledby="titulo-perdidas">
          <div class="titulo">
            <h2 id="titulo-perdidas">Perdidas</h2>
            <span class="espaco" />
            <span class="nota">{{ vazio || !r ? '—' : r.perdidas }} · saída do processo</span>
          </div>
          <RouterLink
            v-for="p in r?.perdas ?? []"
            :key="p.motivo"
            :to="{ name: 'oportunidades', query: { etapas: 'PERDIDO' } }"
            class="motivo"
          >
            <span class="linha-motivo">
              <span>{{ p.motivo }}</span>
              <strong>
                {{ vazio ? '—' : p.total }}
                <small v-if="!vazio && r?.perdidas">({{ pct(p.total, r.perdidas) }})</small>
              </strong>
            </span>
            <span class="barra"
              ><span class="erro" :style="{ width: largura(p.total, r?.perdidas ?? 0) }"
            /></span>
          </RouterLink>
        </section>
        <section class="cartao" aria-labelledby="titulo-nao-encaixam">
          <div class="titulo">
            <h2 id="titulo-nao-encaixam">Não se encaixam</h2>
            <span class="espaco" />
            <span class="nota">{{ vazio || !r ? '—' : r.naoEncaixam }} · saída do processo</span>
          </div>
          <RouterLink
            v-for="c in r?.naoEncaixa ?? []"
            :key="c.criterio"
            :to="{ name: 'oportunidades', query: { etapas: 'NAO_ENCAIXA' } }"
            class="motivo"
          >
            <span class="linha-motivo">
              <span>{{ c.criterio }}</span>
              <strong>
                {{ vazio ? '—' : c.total }}
                <small v-if="!vazio && r?.naoEncaixam">({{ pct(c.total, r.naoEncaixam) }})</small>
              </strong>
            </span>
            <span class="barra"
              ><span class="neutra" :style="{ width: largura(c.total, r?.naoEncaixam ?? 0) }"
            /></span>
          </RouterLink>
        </section>
        <section class="cartao cartao--abertas" aria-labelledby="titulo-abertas">
          <div class="titulo">
            <h2 id="titulo-abertas">Abertas agora</h2>
            <span class="espaco" />
            <span class="nota">situação atual · não cumulativa</span>
          </div>
          <RouterLink
            v-for="a in r?.porEtapa ?? []"
            :key="a.etapa"
            :to="{ name: 'oportunidades', query: { etapas: a.etapa } }"
            class="aberta"
          >
            <span>{{ rotuloEtapa(a.etapa) }}</span>
            <strong>
              {{ vazio ? '—' : a.total }}
              <small v-if="!vazio && r?.abertas">({{ pct(a.total, r.abertas) }})</small>
            </strong>
          </RouterLink>
        </section>
      </div>
    </div>
  </main>
</template>

<style scoped>
.pagina-funil {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
  line-height: normal;
}

.pagina-funil > :deep(.cabecalho-pagina) {
  margin: 0;
}

.filtros,
.indicadores,
.conteudo,
.titulo {
  display: flex;
  gap: 10px;
}

.filtros,
.titulo {
  align-items: center;
}

.indicadores {
  gap: 12px;
}

.conteudo {
  align-items: flex-start;
  gap: 16px;
}

.espaco {
  flex: 1 0 0;
}

.seletor {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px 8px 14px;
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
  font-size: 14px;
  font-weight: 500;
  appearance: none;
  cursor: pointer;
}

.seletor:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.seletor select:focus-visible {
  outline: none;
}

.limpar {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-texto-2);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.atualizado {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.atualizado img,
.reconciliacao img {
  display: block;
  flex-shrink: 0;
}

.cartao {
  display: flex;
  flex-direction: column;
  gap: 10px;
  box-sizing: border-box;
  margin: 0;
  padding: 18px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: 0 3px 14px rgb(20 64 31 / 5%);
}

.funil {
  flex: 1 0 0;
  gap: 14px;
  min-width: 0;
  padding: 22px 24px;
}

.lateral {
  display: flex;
  flex: 0 0 440px;
  flex-direction: column;
  gap: 16px;
}

.cartao h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.nota {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.carregando {
  margin: 0;
  color: var(--cor-texto-2);
}

.estado {
  display: flex;
  justify-content: center;
  padding: 24px 0;
}

.etapas {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 6px 0 0;
  list-style: none;
}

.etapas li {
  display: flex;
  align-items: center;
  gap: 16px;
}

.alinhamento {
  display: flex;
  flex: 1 0 0;
  justify-content: center;
  min-width: 0;
}

.segmento {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1px;
  max-width: 100%;
  padding: 14px 20px;
  box-sizing: border-box;
  border-radius: 10px;
  color: var(--cor-texto-sobre-destaque, #fff);
  text-decoration: none;
}

.segmento span {
  font-size: 13px;
  font-weight: 500;
}

.segmento strong {
  font-size: 24px;
  font-weight: 700;
}

.taxa {
  display: flex;
  flex: 0 0 150px;
  flex-direction: column;
  gap: 1px;
}

.taxa strong {
  font-size: 15px;
  font-weight: 600;
}

.taxa span {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.reconciliacao {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
  font-size: 13px;
}

.explicacao {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.motivo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--cor-texto);
  text-decoration: none;
}

.linha-motivo,
.aberta {
  display: flex;
  gap: 8px;
  font-size: 13px;
}

.linha-motivo > span,
.aberta > span {
  flex: 1 0 0;
}

.linha-motivo strong,
.aberta strong {
  font-weight: 600;
}

small {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 400;
}

.barra {
  display: block;
  height: 6px;
  overflow: hidden;
  border-radius: 3px;
  background: var(--cor-superficie-2);
}

.barra span {
  display: block;
  height: 6px;
  border-radius: 3px;
}

.barra .erro {
  background: var(--cor-erro);
}

.barra .neutra {
  background: var(--cor-texto-2);
}

.cartao--abertas {
  gap: 8px;
}

.aberta {
  padding: 6px 0;
  color: var(--cor-texto);
  text-decoration: none;
}

.nota-dados {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 11px;
  text-align: right;
}
</style>
