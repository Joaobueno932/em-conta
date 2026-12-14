<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import planilha19 from '@/shared/assets/figma/planilha-19-texto.svg'
import AbasSegmento from '@/shared/components/AbasSegmento.vue'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import FiltrosAplicados from '@/shared/components/FiltrosAplicados.vue'

import {
  consultaDoFiltro,
  dataTela,
  filtroDaUrl,
  hojeIso,
  moeda,
  obterIndicadores,
  percentualTela,
  ROTULO_ACAO,
  ROTULO_CANAL,
  ROTULO_ORIGEM,
  ROTULO_RECORTE,
  ROTULO_RESULTADO,
  urlExportacaoIndicadores,
  type FiltroQuadro,
  type MetaIndicador,
} from './inadimplencia-api'

/**
 * Financeiro — Inadimplência — Indicadores (etapa 6). Período e filtros vivem na URL; os filtros são os mesmos do
 * quadro (a aba leva os parâmetros de um lado para o outro). Cada indicador mostra período, fórmula, fonte, filtros
 * e a data de atualização (RN-BI-02). A taxa de recuperação e a evolução mensal usam a foto diária da carteira, que
 * começa na implantação: antes disso ficam sem dado.
 */
const route = useRoute()
const router = useRouter()
const http = useHttpClient()

const inicioDoMes = () => `${hojeIso().slice(0, 8)}01`
const dataValida = (v: unknown) => (typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) ? v : '')
const de = computed(() => dataValida(route.query.de) || inicioDoMes())
const ate = computed(() => dataValida(route.query.ate) || hojeIso())
const filtro = computed(() => filtroDaUrl(route.query))

function irPara(mudancas: { de?: string; ate?: string; filtro?: FiltroQuadro }) {
  void router.push({
    query: {
      ...consultaDoFiltro(mudancas.filtro ?? filtro.value),
      de: mudancas.de ?? de.value,
      ate: mudancas.ate ?? ate.value,
    },
  })
}

const consulta = useQuery({
  queryKey: computed(() => ['inadimplencia', 'indicadores', de.value, ate.value, filtro.value]),
  queryFn: () => obterIndicadores(http, de.value, ate.value, filtro.value),
  placeholderData: keepPreviousData,
})
const i = computed(() => consulta.data.value?.indicadores)
const nomeResponsavel = (id?: number | null) =>
  id == null
    ? 'Sem responsável'
    : (consulta.data.value?.responsaveis.find((r) => r.id === id)?.nome ?? `#${id}`)

const filtrosAtivos = computed(() => {
  const f = filtro.value
  const a: { chave: string; rotulo: string }[] = []
  if (f.busca) a.push({ chave: 'busca', rotulo: `Busca: ${f.busca}` })
  if (f.instituicaoId) a.push({ chave: 'instituicaoId', rotulo: `Investidor #${f.instituicaoId}` })
  if (f.usinaId) a.push({ chave: 'usinaId', rotulo: `Usina #${f.usinaId}` })
  if (f.responsavel)
    a.push({
      chave: 'responsavel',
      rotulo: f.responsavel === 'sem' ? 'Sem responsável' : `Responsável #${f.responsavel}`,
    })
  if (f.diasMinimo || f.diasMaximo)
    a.push({ chave: 'dias', rotulo: `Dias: ${f.diasMinimo || '0'} a ${f.diasMaximo || '…'}` })
  if (f.valorMinimo || f.valorMaximo)
    a.push({ chave: 'valor', rotulo: `Valor: ${f.valorMinimo || '0'} a ${f.valorMaximo || '…'}` })
  if (f.origem) a.push({ chave: 'origem', rotulo: `Origem: ${ROTULO_ORIGEM[f.origem]}` })
  f.recortes.forEach((r) => a.push({ chave: `recorte:${r}`, rotulo: ROTULO_RECORTE[r] }))
  return a
})
function removerFiltro(chave: string) {
  const f = { ...filtro.value }
  if (chave === 'dias') Object.assign(f, { diasMinimo: '', diasMaximo: '' })
  else if (chave === 'valor') Object.assign(f, { valorMinimo: '', valorMaximo: '' })
  else if (chave.startsWith('recorte:'))
    f.recortes = f.recortes.filter((r) => `recorte:${r}` !== chave)
  else Object.assign(f, { [chave]: '' })
  irPara({ filtro: f })
}
const limparFiltros = () => irPara({ filtro: filtroDaUrl({}) })

function exportar() {
  window.location.assign(urlExportacaoIndicadores(de.value, ate.value, filtro.value))
}

const rotuloAcao = (v: string) => ROTULO_ACAO[v as keyof typeof ROTULO_ACAO] ?? v
const rotuloCanal = (v: string) => ROTULO_CANAL[v as keyof typeof ROTULO_CANAL] ?? v
const rotuloResultado = (v: string) => ROTULO_RESULTADO[v as keyof typeof ROTULO_RESULTADO] ?? v
const periodo = (m?: MetaIndicador) =>
  m ? (m.de === m.ate ? dataTela(m.de) : `${dataTela(m.de)} a ${dataTela(m.ate)}`) : ''
const atualizado = (m?: MetaIndicador) =>
  m?.atualizadoEm ? new Date(m.atualizadoEm).toLocaleString('pt-BR') : '—'
</script>

<template>
  <main class="pagina-indicadores">
    <CabecalhoPagina
      titulo="Inadimplência"
      subtitulo="Indicadores do período, com fórmula, fonte e data de atualização de cada um."
    >
      <template #acoes>
        <BotaoAcao :icone="planilha19" @click="exportar">Exportar</BotaoAcao>
      </template>
    </CabecalhoPagina>

    <AbasSegmento
      rotulo="Inadimplência"
      :abas="[
        {
          rotulo: 'Quadro',
          para: { name: 'inadimplencia', query: consultaDoFiltro(filtro) },
          ativa: false,
        },
        {
          rotulo: 'Indicadores',
          para: { name: 'inadimplencia-indicadores', query: route.query },
          ativa: true,
        },
      ]"
    />

    <section class="cartao barra" aria-label="Período e filtros">
      <CampoEntrada
        :model-value="de"
        tipo="date"
        rotulo="De"
        :limite="ate"
        @update:model-value="irPara({ de: $event })"
      />
      <CampoEntrada
        :model-value="ate"
        tipo="date"
        rotulo="Até"
        :minimo="de"
        @update:model-value="irPara({ ate: $event })"
      />
      <p class="dica">Os filtros são os do quadro: ajuste-os na aba Quadro.</p>
    </section>
    <FiltrosAplicados
      v-if="filtrosAtivos.length"
      :filtros="filtrosAtivos"
      @remover="removerFiltro"
      @limpar="limparFiltros"
    />

    <p v-if="consulta.isPending.value" role="status">Calculando os indicadores…</p>
    <AlertaMensagem v-else-if="consulta.isError.value" tipo="erro">{{
      describeApiError(consulta.error.value)
    }}</AlertaMensagem>
    <template v-else-if="i">
      <section class="indicadores" aria-label="Resumo">
        <CartaoValor
          rotulo="Carteira em atraso"
          :valor="moeda(i.carteira.total)"
          :legenda="`${i.carteira.casos} casos abertos hoje`"
        />
        <CartaoValor
          rotulo="Regularizados"
          :valor="moeda(i.regularizados.valor)"
          :legenda="`${i.regularizados.casos} casos no período`"
        />
        <CartaoValor
          rotulo="Taxa de recuperação"
          :valor="percentualTela(i.recuperacao.taxa)"
          :legenda="`Recebido ${moeda(i.recuperacao.recebido)}`"
        />
        <CartaoValor
          rotulo="Promessas cumpridas"
          :valor="percentualTela(i.promessas.percentualCumpridas)"
          :legenda="`${i.promessas.cumpridas} de ${i.promessas.cumpridas + i.promessas.descumpridas} decididas`"
        />
      </section>

      <div class="grade">
        <!-- 1. Carteira -->
        <section class="cartao" :aria-label="i.carteira.meta.titulo">
          <h2>1. {{ i.carteira.meta.titulo }}</h2>
          <table class="tabela">
            <thead>
              <tr>
                <th>Coluna</th>
                <th>Casos</th>
                <th>Valor</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="v in i.carteira.porColuna" :key="v.rotulo">
                <td>{{ v.rotulo }}</td>
                <td>{{ v.quantidade }}</td>
                <td>{{ moeda(v.valor) }}</td>
              </tr>
            </tbody>
          </table>
          <table class="tabela">
            <thead>
              <tr>
                <th>Faixa (D+n)</th>
                <th>Casos</th>
                <th>Valor</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="v in i.carteira.porFaixa" :key="v.rotulo">
                <td>{{ v.rotulo }}</td>
                <td>{{ v.quantidade }}</td>
                <td>{{ moeda(v.valor) }}</td>
              </tr>
            </tbody>
          </table>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.carteira.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.carteira.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.carteira.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.carteira.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.carteira.meta) }}</dd>
          </dl>
        </section>

        <!-- 2. Regularizados -->
        <section class="cartao" :aria-label="i.regularizados.meta.titulo">
          <h2>2. {{ i.regularizados.meta.titulo }}</h2>
          <ul class="numeros">
            <li>
              <strong>{{ i.regularizados.casos }}</strong> casos
            </li>
            <li>
              <strong>{{ moeda(i.regularizados.valor) }}</strong> recebidos
            </li>
            <li>
              <strong>{{
                i.regularizados.diasMedios == null
                  ? '—'
                  : i.regularizados.diasMedios.toLocaleString('pt-BR')
              }}</strong>
              dias em média até regularizar
            </li>
          </ul>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.regularizados.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.regularizados.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.regularizados.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.regularizados.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.regularizados.meta) }}</dd>
          </dl>
        </section>

        <!-- 3. Promessas -->
        <section class="cartao" :aria-label="i.promessas.meta.titulo">
          <h2>3. {{ i.promessas.meta.titulo }}</h2>
          <ul class="numeros">
            <li>
              <strong>{{ i.promessas.feitas }}</strong> feitas
            </li>
            <li>
              <strong>{{ i.promessas.cumpridas }}</strong> cumpridas
            </li>
            <li>
              <strong>{{ i.promessas.descumpridas }}</strong> descumpridas
            </li>
            <li>
              <strong>{{ i.promessas.pendentes }}</strong> pendentes
            </li>
            <li>
              <strong>{{ percentualTela(i.promessas.percentualCumpridas) }}</strong> cumpridas
            </li>
          </ul>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.promessas.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.promessas.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.promessas.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.promessas.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.promessas.meta) }}</dd>
          </dl>
        </section>

        <!-- 4. Acordos -->
        <section class="cartao" :aria-label="i.acordos.meta.titulo">
          <h2>4. {{ i.acordos.meta.titulo }}</h2>
          <ul class="numeros">
            <li>
              <strong>{{ i.acordos.feitos }}</strong> acordos ({{ moeda(i.acordos.valorAcordado) }})
            </li>
            <li>
              <strong>{{ i.acordos.parcelasPagasNoPrazo }}</strong> parcelas pagas no prazo
            </li>
            <li>
              <strong>{{ i.acordos.parcelasPagasComAtraso }}</strong> pagas com atraso
            </li>
            <li>
              <strong>{{ i.acordos.parcelasEmAtraso }}</strong> em atraso
            </li>
            <li>
              <strong>{{ moeda(i.acordos.valorRecuperado) }}</strong> recuperados
            </li>
          </ul>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.acordos.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.acordos.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.acordos.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.acordos.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.acordos.meta) }}</dd>
          </dl>
        </section>

        <!-- 5. Ações -->
        <section class="cartao" :aria-label="i.acoes.meta.titulo">
          <h2>5. {{ i.acoes.meta.titulo }}</h2>
          <table class="tabela">
            <thead>
              <tr>
                <th>Ação</th>
                <th>Quantidade</th>
                <th>Custo</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="v in i.acoes.porAcao" :key="v.rotulo">
                <td>{{ rotuloAcao(v.rotulo) }}</td>
                <td>{{ v.quantidade }}</td>
                <td>{{ moeda(v.valor) }}</td>
              </tr>
              <tr v-if="!i.acoes.porAcao.length">
                <td colspan="3">Nenhuma ação no período</td>
              </tr>
            </tbody>
          </table>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.acoes.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.acoes.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.acoes.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.acoes.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.acoes.meta) }}</dd>
          </dl>
        </section>

        <!-- 6. Contatos -->
        <section class="cartao" :aria-label="i.contatos.meta.titulo">
          <h2>6. {{ i.contatos.meta.titulo }}</h2>
          <ul class="numeros">
            <li v-for="v in i.contatos.porCanal" :key="`c-${v.rotulo}`">
              <strong>{{ v.quantidade }}</strong> por {{ rotuloCanal(v.rotulo) }}
            </li>
            <li v-for="v in i.contatos.porResultado" :key="`r-${v.rotulo}`">
              <strong>{{ v.quantidade }}</strong> {{ rotuloResultado(v.rotulo) }}
            </li>
            <li>
              Cobertura do "Contatar hoje":
              <strong>{{ percentualTela(i.contatos.cobertura) }}</strong>
              ({{ i.contatos.contatarFeitos }} de {{ i.contatos.contatarPrevistos }})
            </li>
          </ul>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.contatos.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.contatos.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.contatos.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.contatos.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.contatos.meta) }}</dd>
          </dl>
        </section>

        <!-- 7. Por responsável -->
        <section class="cartao" :aria-label="i.responsaveis.meta.titulo">
          <h2>7. {{ i.responsaveis.meta.titulo }}</h2>
          <table class="tabela">
            <thead>
              <tr>
                <th>Responsável</th>
                <th>Casos</th>
                <th>Valor</th>
                <th>Regularizados</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="l in i.responsaveis.linhas" :key="l.responsavelId ?? 'sem'">
                <td>{{ nomeResponsavel(l.responsavelId) }}</td>
                <td>{{ l.casos }}</td>
                <td>{{ moeda(l.valor) }}</td>
                <td>{{ l.regularizados }}</td>
              </tr>
            </tbody>
          </table>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.responsaveis.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.responsaveis.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.responsaveis.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.responsaveis.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.responsaveis.meta) }}</dd>
          </dl>
        </section>

        <!-- 8. Taxa de recuperação -->
        <section class="cartao" :aria-label="i.recuperacao.meta.titulo">
          <h2>8. {{ i.recuperacao.meta.titulo }}</h2>
          <ul class="numeros">
            <li>
              <strong>{{ percentualTela(i.recuperacao.taxa) }}</strong>
            </li>
            <li>
              <strong>{{ moeda(i.recuperacao.recebido) }}</strong> recebidos
            </li>
            <li>
              <strong>{{ moeda(i.recuperacao.vencidoInicio) }}</strong> vencidos no início do
              período
            </li>
          </ul>
          <AlertaMensagem v-if="i.recuperacao.observacao" tipo="info">{{
            i.recuperacao.observacao
          }}</AlertaMensagem>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.recuperacao.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.recuperacao.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.recuperacao.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.recuperacao.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.recuperacao.meta) }}</dd>
          </dl>
        </section>

        <!-- 9. Evolução mensal -->
        <section class="cartao largo" :aria-label="i.evolucao.meta.titulo">
          <h2>9. {{ i.evolucao.meta.titulo }}</h2>
          <p class="dica">
            {{
              i.evolucao.inicioSerie
                ? `Série desde ${dataTela(i.evolucao.inicioSerie)} (implantação da foto diária).`
                : 'A foto diária ainda não foi tirada: a série começa na implantação.'
            }}
          </p>
          <table class="tabela">
            <thead>
              <tr>
                <th>Mês</th>
                <th>Total vencido</th>
                <th>Casos abertos</th>
                <th>Recebido</th>
                <th>Vencido no início</th>
                <th>Taxa de recuperação</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="m in i.evolucao.meses" :key="m.mes">
                <td>{{ m.mes.split('-').reverse().join('/') }}</td>
                <td>{{ m.totalVencido == null ? 'sem dado' : moeda(m.totalVencido) }}</td>
                <td>{{ m.casosAbertos == null ? 'sem dado' : m.casosAbertos }}</td>
                <td>{{ moeda(m.recebido) }}</td>
                <td>{{ m.vencidoInicio == null ? 'sem dado' : moeda(m.vencidoInicio) }}</td>
                <td>{{ percentualTela(m.taxa) }}</td>
              </tr>
            </tbody>
          </table>
          <dl class="meta">
            <dt>Período</dt>
            <dd>{{ periodo(i.evolucao.meta) }}</dd>
            <dt>Fórmula</dt>
            <dd>{{ i.evolucao.meta.formula }}</dd>
            <dt>Fonte</dt>
            <dd>{{ i.evolucao.meta.fonte }}</dd>
            <dt>Filtros</dt>
            <dd>{{ i.evolucao.meta.filtros }}</dd>
            <dt>Atualizado</dt>
            <dd>{{ atualizado(i.evolucao.meta) }}</dd>
          </dl>
        </section>
      </div>
    </template>
  </main>
</template>

<style scoped>
.pagina-indicadores {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 20px;
}
.indicadores {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.grade {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(380px, 1fr));
  gap: 12px;
}
.cartao {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}
.largo {
  grid-column: 1 / -1;
}
.barra {
  flex-direction: row;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
}
h2 {
  margin: 0;
  font-size: 15px;
}
.dica {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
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
.numeros {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
  padding-left: 18px;
  font-size: 14px;
}
.meta {
  display: grid;
  grid-template-columns: max-content 1fr;
  gap: 2px 10px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
}
.meta dt {
  font-weight: 600;
}
.meta dd {
  margin: 0;
}
</style>
