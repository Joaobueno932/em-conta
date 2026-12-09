<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { ApiError } from '@/shared/api/http-client'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import CartaoValor from '@/shared/components/CartaoValor.vue'
import ModalPainel from '@/shared/components/ModalPainel.vue'
import SeloSituacao from '@/shared/components/SeloSituacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  aprovarMes,
  chavesComercial,
  type Comissao,
  dataBr,
  estornar,
  type FiltroComissoes,
  listarComissoes,
  mesAtual,
  obterComissao,
  reais,
  registrarPagamento,
  rotuloSituacao,
  SITUACOES,
  type SituacaoComissao,
  sincronizarComissoes,
  ultimosMeses,
  urlExportacaoComissoes,
} from './comercial-api'

/**
 * Comercial › Comissões (M13): uma por associado, sobre o principal pago da 1ª cobrança paga, com o
 * percentual do parâmetro (vazio deixa as comissões previstas). Aprovar o mês aprova as apuradas,
 * menos as do próprio aprovador, e fecha o mês quando não sobra nenhuma; estorno de aprovada ou paga
 * vira ajuste negativo no mês aberto seguinte. Sem protótipo: segue o padrão das listas do Funil.
 */
const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const { data: usuario } = useSessao()
const pode = (p: string) => !!usuario.value && temPermissao(usuario.value, p)

const MESES = ultimosMeses()
const texto = (v: unknown) => (typeof v === 'string' ? v : '')
const filtro = computed<FiltroComissoes>(() => ({
  competencia: /^\d{4}-\d{2}$/.test(texto(route.query.mes)) ? texto(route.query.mes) : mesAtual(),
  vendedorId: /^\d+$/.test(texto(route.query.vendedor)) ? texto(route.query.vendedor) : '',
  situacao: SITUACOES.some((s) => s.valor === route.query.situacao)
    ? (route.query.situacao as SituacaoComissao)
    : '',
}))
function aplicar(m: Partial<{ mes: string; vendedor: string; situacao: string }>) {
  const f = {
    mes: filtro.value.competencia,
    vendedor: filtro.value.vendedorId,
    situacao: filtro.value.situacao as string,
    ...m,
  }
  void router.push({
    query: Object.fromEntries(
      Object.entries({ ...f, mes: f.mes === mesAtual() ? '' : f.mes }).filter(([, v]) => v),
    ),
  })
}

const equipe = useQuery({ queryKey: ['comercial', 'equipe'], queryFn: () => listarEquipe(http) })
const lista = useQuery({
  queryKey: computed(() => chavesComercial.comissoes(filtro.value)),
  queryFn: () => listarComissoes(http, filtro.value),
})
const previstas = computed(
  () => lista.data.value?.itens.filter((c) => c.situacao === 'PREVISTA').length ?? 0,
)
const apuradas = computed(
  () => lista.data.value?.itens.filter((c) => c.situacao === 'APURADA').length ?? 0,
)
const invalidar = () => queryClient.invalidateQueries({ queryKey: chavesComercial.todas })
const mensagem = (e: unknown) =>
  e instanceof ApiError ? e.message : 'Não foi possível concluir. Tente de novo.'
const tom = (s: SituacaoComissao) =>
  s === 'PAGA' || s === 'APROVADA'
    ? 'sucesso'
    : s === 'APURADA'
      ? 'info'
      : s === 'ESTORNADA'
        ? 'erro'
        : 'neutro'

const aprovar = useMutation({
  mutationFn: () => aprovarMes(http, filtro.value.competencia),
  onSuccess: (r) => {
    avisar(
      r.mesFechado ? 'Mês aprovado e fechado' : 'Comissões aprovadas',
      r.aguardandoOutroAprovador
        ? `${r.aprovadas} aprovadas. ${r.aguardandoOutroAprovador} suas precisam de outro aprovador; o mês continua aberto.`
        : `${r.aprovadas} aprovadas. Metas e comissões do mês ficaram congeladas.`,
    )
    void invalidar()
  },
  onError: (e) => avisar('Aprovação não concluída', mensagem(e), undefined, 'erro'),
})
const sincronizar = useMutation({
  mutationFn: () => sincronizarComissoes(http),
  onSuccess: (r) => {
    avisar('Comissões conferidas', `${r.associadosConferidos} associados com cobrança.`)
    void invalidar()
  },
  onError: (e) => avisar('Reprocessamento não concluído', mensagem(e), undefined, 'erro'),
})

// ------------------------------------------------------------------ detalhe, pagamento e estorno
const selecionada = ref<number | null>(null)
const detalhe = useQuery({
  queryKey: computed(() => chavesComercial.comissao(selecionada.value ?? 0)),
  queryFn: () => obterComissao(http, selecionada.value!),
  enabled: computed(() => selecionada.value !== null),
})
const acao = ref<{
  tipo: 'pagamento' | 'estorno'
  data: string
  texto: string
  erro: string | null
}>({ tipo: 'pagamento', data: '', texto: '', erro: null })
const acaoAberta = ref(false)
function abrirAcao(tipo: 'pagamento' | 'estorno') {
  acao.value = { tipo, data: new Date().toISOString().slice(0, 10), texto: '', erro: null }
  acaoAberta.value = true
}
const executar = useMutation({
  mutationFn: (c: Comissao) =>
    acao.value.tipo === 'pagamento'
      ? registrarPagamento(http, c, { data: acao.value.data, referencia: acao.value.texto })
      : estornar(http, c, acao.value.texto),
  onSuccess: () => {
    acaoAberta.value = false
    avisar(acao.value.tipo === 'pagamento' ? 'Pagamento registrado' : 'Estorno registrado')
    void invalidar()
  },
  onError: (e) => {
    acao.value.erro = mensagem(e)
  },
})
</script>

<template>
  <main class="pagina-comissoes">
    <CabecalhoPagina
      titulo="Comissões"
      subtitulo="Uma comissão por associado, sobre o recebido na 1ª cobrança paga."
    >
      <template #acoes>
        <a class="exportar" :href="urlExportacaoComissoes(filtro)">Exportar CSV</a>
        <BotaoAcao
          v-if="pode('comissoes:aprovar')"
          variante="contorno"
          :desabilitado="sincronizar.isPending.value"
          @click="sincronizar.mutate()"
        >
          Reprocessar
        </BotaoAcao>
        <BotaoAcao
          v-if="pode('comissoes:aprovar')"
          :desabilitado="aprovar.isPending.value || !apuradas"
          @click="aprovar.mutate()"
        >
          Aprovar mês
        </BotaoAcao>
      </template>
    </CabecalhoPagina>

    <p
      v-if="lista.data.value && lista.data.value.percentualVigente == null"
      class="aviso"
      role="status"
    >
      O percentual da comissão ainda não foi definido (Configurações › Parâmetros ›
      COMISSAO_PERCENTUAL). Enquanto isso, as comissões ficam previstas e nada é apurado.
    </p>

    <div class="filtros">
      <label class="seletor">
        <select
          aria-label="Mês"
          :value="filtro.competencia"
          @change="aplicar({ mes: ($event.target as HTMLSelectElement).value })"
        >
          <option v-for="m in MESES" :key="m.valor" :value="m.valor">{{ m.rotulo }}</option>
        </select>
      </label>
      <label class="seletor">
        <select
          aria-label="Vendedor"
          :value="filtro.vendedorId"
          @change="aplicar({ vendedor: ($event.target as HTMLSelectElement).value })"
        >
          <option value="">Vendedor: todos</option>
          <option v-for="u in equipe.data.value ?? []" :key="u.id" :value="String(u.id)">
            Vendedor: {{ u.nome }}
          </option>
        </select>
      </label>
      <label class="seletor">
        <select
          aria-label="Situação"
          :value="filtro.situacao"
          @change="aplicar({ situacao: ($event.target as HTMLSelectElement).value })"
        >
          <option value="">Situação: todas</option>
          <option v-for="s in SITUACOES" :key="s.valor" :value="s.valor">
            Situação: {{ s.rotulo }}
          </option>
        </select>
      </label>
    </div>

    <section class="indicadores" aria-label="Totais do filtro">
      <CartaoValor
        rotulo="Total de comissões"
        :valor="reais(lista.data.value?.total)"
        legenda="Apuradas, aprovadas e pagas, com ajustes"
        definicao="Soma do valor das comissões da lista, com os ajustes negativos de estorno."
      />
      <CartaoValor
        rotulo="Percentual vigente"
        :valor="
          lista.data.value?.percentualVigente == null
            ? '—'
            : `${lista.data.value.percentualVigente}%`
        "
        legenda="Gravado em cada comissão apurada"
        definicao="Alterar o parâmetro não recalcula comissões já apuradas."
      />
      <CartaoValor
        rotulo="Aguardando aprovação"
        :valor="apuradas"
        legenda="Apuradas no mês"
        definicao="Quem aprova não aprova a própria comissão."
      />
      <CartaoValor
        rotulo="Previstas"
        :valor="previstas"
        legenda="1ª cobrança ainda não paga"
        definicao="Nascem na 1ª cobrança emitida; apuram na baixa da 1ª cobrança paga."
      />
    </section>

    <p v-if="lista.isPending.value" class="nota" role="status">Carregando as comissões…</p>
    <p v-else-if="!lista.data.value?.itens.length" class="nota">Nenhuma comissão no filtro.</p>
    <table v-else class="tabela">
      <thead>
        <tr>
          <th>Associado</th>
          <th>Vendedor</th>
          <th>Cobrança</th>
          <th>Situação</th>
          <th class="numero">Base</th>
          <th class="numero">%</th>
          <th class="numero">Comissão</th>
          <th><span class="sr-only">Detalhe</span></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="c in lista.data.value.itens" :key="c.id">
          <td>
            <RouterLink :to="{ name: 'associado', params: { id: c.associadoId } }">
              {{ c.associadoNome }}
            </RouterLink>
            <small v-if="c.tipo === 'AJUSTE'"> · ajuste da #{{ c.comissaoOrigemId }}</small>
          </td>
          <td>{{ c.vendedor.nome }}</td>
          <td>{{ c.cobrancaCodigo }}</td>
          <td>
            <SeloSituacao :tom="tom(c.situacao)">{{ rotuloSituacao(c.situacao) }}</SeloSituacao>
          </td>
          <td class="numero">{{ reais(c.baseValor) }}</td>
          <td class="numero">{{ c.percentual ?? '—' }}</td>
          <td class="numero">{{ reais(c.valor) }}</td>
          <td>
            <button type="button" class="link" @click="selecionada = c.id">Detalhe</button>
          </td>
        </tr>
      </tbody>
    </table>

    <ModalPainel
      :aberto="selecionada !== null"
      :titulo="detalhe.data.value ? `Comissão #${detalhe.data.value.comissao.id}` : 'Comissão'"
      :subtitulo="detalhe.data.value?.comissao.associadoNome"
      :largura="640"
      @fechar="selecionada = null"
    >
      <template v-if="detalhe.data.value">
        <dl class="dados">
          <dt>Situação</dt>
          <dd>{{ rotuloSituacao(detalhe.data.value.comissao.situacao) }}</dd>
          <dt>Mês</dt>
          <dd>{{ detalhe.data.value.comissao.competencia ?? '—' }}</dd>
          <dt>Base e percentual</dt>
          <dd>
            {{ reais(detalhe.data.value.comissao.baseValor) }} ×
            {{ detalhe.data.value.comissao.percentual ?? '—' }}% =
            {{ reais(detalhe.data.value.comissao.valor) }}
          </dd>
          <dt v-if="detalhe.data.value.comissao.motivo">Motivo</dt>
          <dd v-if="detalhe.data.value.comissao.motivo">
            {{ detalhe.data.value.comissao.motivo }}
          </dd>
          <dt v-if="detalhe.data.value.comissao.aprovadaPor">Aprovada por</dt>
          <dd v-if="detalhe.data.value.comissao.aprovadaPor">
            {{ detalhe.data.value.comissao.aprovadaPor.nome }} em
            {{ dataBr(detalhe.data.value.comissao.aprovadaEm) }}
          </dd>
          <dt v-if="detalhe.data.value.comissao.pagaEm">Pagamento</dt>
          <dd v-if="detalhe.data.value.comissao.pagaEm">
            {{ dataBr(detalhe.data.value.comissao.pagaEm) }} ·
            {{ detalhe.data.value.comissao.pagamentoReferencia }}
          </dd>
        </dl>
        <h3>Histórico</h3>
        <ol class="historico">
          <li v-for="(e, i) in detalhe.data.value.eventos" :key="i">
            <strong>{{ e.tipo }}</strong> · {{ dataBr(e.ocorridoEm) }}
            <span v-if="e.autor"> · {{ e.autor.nome }}</span>
            <br />
            <small>{{ e.detalhe }}</small>
          </li>
        </ol>
      </template>
      <template v-if="detalhe.data.value" #rodape>
        <BotaoAcao
          v-if="
            pode('comissoes:aprovar') &&
            ['APURADA', 'APROVADA', 'PAGA'].includes(detalhe.data.value.comissao.situacao) &&
            detalhe.data.value.comissao.tipo === 'NORMAL'
          "
          variante="perigo"
          @click="abrirAcao('estorno')"
        >
          Estornar
        </BotaoAcao>
        <BotaoAcao
          v-if="pode('comissoes:pagar') && detalhe.data.value.comissao.situacao === 'APROVADA'"
          @click="abrirAcao('pagamento')"
        >
          Registrar pagamento
        </BotaoAcao>
      </template>
    </ModalPainel>

    <ModalPainel
      :aberto="acaoAberta"
      :titulo="acao.tipo === 'pagamento' ? 'Registrar pagamento' : 'Estornar comissão'"
      :subtitulo="
        acao.tipo === 'estorno'
          ? 'Aprovada ou paga: o mês fechado não muda; nasce um ajuste negativo no mês aberto.'
          : undefined
      "
      @fechar="acaoAberta = false"
    >
      <form
        id="form-acao"
        class="formulario"
        @submit.prevent="detalhe.data.value && executar.mutate(detalhe.data.value.comissao)"
      >
        <label v-if="acao.tipo === 'pagamento'">
          Data do pagamento
          <input v-model="acao.data" type="date" required />
        </label>
        <label>
          {{ acao.tipo === 'pagamento' ? 'Referência (folha, recibo…)' : 'Motivo' }}
          <input
            v-model="acao.texto"
            :maxlength="acao.tipo === 'pagamento' ? 120 : 300"
            :minlength="acao.tipo === 'pagamento' ? 1 : 5"
            required
          />
        </label>
        <p v-if="acao.erro" class="erro" role="alert">{{ acao.erro }}</p>
      </form>
      <template #rodape>
        <BotaoAcao variante="contorno" @click="acaoAberta = false">Cancelar</BotaoAcao>
        <BotaoAcao tipo="submit" form="form-acao" :desabilitado="executar.isPending.value">
          Confirmar
        </BotaoAcao>
      </template>
    </ModalPainel>
  </main>
</template>

<style scoped>
.pagina-comissoes {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
}

.pagina-comissoes > :deep(.cabecalho-pagina) {
  margin: 0;
}

.filtros,
.indicadores {
  display: flex;
  align-items: center;
  gap: 10px;
}

.indicadores {
  gap: 12px;
}

.seletor {
  display: inline-flex;
  padding: 8px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
}

.seletor select {
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
}

.exportar {
  align-self: center;
  color: var(--cor-texto);
  font-size: 14px;
}

.aviso {
  margin: 0;
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
  font-size: 13px;
}

.tabela {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.tabela th,
.tabela td {
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  text-align: left;
}

.tabela th {
  color: var(--cor-texto-2);
  font-weight: 500;
}

.numero {
  text-align: right !important;
  white-space: nowrap;
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  text-decoration: underline;
  cursor: pointer;
}

.dados {
  display: grid;
  grid-template-columns: 160px 1fr;
  gap: 6px 12px;
  margin: 0 0 12px;
  font-size: 13px;
}

.dados dt {
  color: var(--cor-texto-2);
}

.dados dd {
  margin: 0;
}

h3 {
  margin: 8px 0;
  font-size: 14px;
}

.historico {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  font-size: 13px;
  list-style: none;
}

small,
.nota {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.formulario {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.formulario label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
  font-weight: 500;
}

.formulario input {
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
}

.erro {
  margin: 0;
  color: var(--cor-erro);
  font-size: 13px;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
}
</style>
