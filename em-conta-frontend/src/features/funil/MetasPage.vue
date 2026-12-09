<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import { ApiError } from '@/shared/api/http-client'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import DialogoConfirmacao from '@/shared/components/DialogoConfirmacao.vue'
import ModalPainel from '@/shared/components/ModalPainel.vue'
import SeloSituacao from '@/shared/components/SeloSituacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  apurarMetas,
  chavesComercial,
  criarMeta,
  dataBr,
  detalharIndicador,
  editarMeta,
  excluirMeta,
  formatarUnidade,
  listarIndicadores,
  listarMetas,
  mesAtual,
  type Meta,
  type MetaApurada,
  ultimosMeses,
  urlExportacaoMetas,
} from './comercial-api'

/**
 * Comercial › Metas (M13): metas da equipe e por pessoa, de qualquer indicador do catálogo, com o
 * realizado ao vivo no mês aberto e congelado no mês fechado (a aprovação das comissões fecha o
 * mês). Cada total abre os registros que o compõem (RN-BI-05). Sem protótipo: segue o padrão das
 * listas do Funil.
 */
const http = useHttpClient()
const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()

const MESES = ultimosMeses()
const mes = computed(() =>
  typeof route.query.mes === 'string' && /^\d{4}-\d{2}$/.test(route.query.mes)
    ? route.query.mes
    : mesAtual(),
)
const trocarMes = (valor: string) =>
  void router.push({ query: valor === mesAtual() ? {} : { mes: valor } })

const indicadores = useQuery({
  queryKey: chavesComercial.indicadores,
  queryFn: () => listarIndicadores(http),
})
const equipe = useQuery({ queryKey: ['comercial', 'equipe'], queryFn: () => listarEquipe(http) })
const metas = useQuery({
  queryKey: computed(() => chavesComercial.metas(mes.value)),
  queryFn: () => listarMetas(http, mes.value),
})
const apuracao = useQuery({
  queryKey: computed(() => chavesComercial.apuracao(mes.value)),
  queryFn: () => apurarMetas(http, mes.value),
})
const fechado = computed(() => !!apuracao.data.value?.fechada)
const rotuloIndicador = (codigo: string) =>
  indicadores.data.value?.find((i) => i.codigo === codigo)?.rotulo ?? codigo
const metaDe = (a: MetaApurada) => metas.data.value?.find((m) => m.id === a.metaId)
const invalidar = () => queryClient.invalidateQueries({ queryKey: chavesComercial.todas })
const mensagem = (e: unknown) =>
  e instanceof ApiError ? e.message : 'Não foi possível concluir. Tente de novo.'

// ------------------------------------------------------------------ nova meta / edição
const formulario = ref<{
  aberto: boolean
  meta: Meta | null
  alvo: 'EQUIPE' | 'USUARIO'
  usuarioId: number | null
  indicador: string
  valor: string
  erro: string | null
}>({
  aberto: false,
  meta: null,
  alvo: 'EQUIPE',
  usuarioId: null,
  indicador: 'RECEBIDO_PRIMEIRA_COBRANCA',
  valor: '',
  erro: null,
})
function nova() {
  formulario.value = {
    aberto: true,
    meta: null,
    alvo: 'EQUIPE',
    usuarioId: null,
    indicador: 'RECEBIDO_PRIMEIRA_COBRANCA',
    valor: '',
    erro: null,
  }
}
function editar(m: Meta) {
  formulario.value = {
    aberto: true,
    meta: m,
    alvo: m.alvo,
    usuarioId: m.pessoa?.id ?? null,
    indicador: m.indicador,
    valor: String(m.valorAlvo),
    erro: null,
  }
}
const salvar = useMutation({
  mutationFn: () => {
    const f = formulario.value
    const valor = Number(f.valor.replace(',', '.'))
    if (!Number.isFinite(valor) || valor <= 0) throw new Error('Informe um valor maior que zero.')
    return f.meta
      ? editarMeta(http, f.meta, valor)
      : criarMeta(http, {
          alvo: f.alvo,
          usuarioId: f.usuarioId,
          indicador: f.indicador,
          competencia: mes.value,
          valorAlvo: valor,
        })
  },
  onSuccess: () => {
    formulario.value.aberto = false
    avisar(formulario.value.meta ? 'Meta atualizada' : 'Meta criada')
    void invalidar()
  },
  onError: (e) => {
    formulario.value.erro = e instanceof ApiError ? e.message : (e as Error).message
  },
})

const exclusao = ref<Meta | null>(null)
const excluir = useMutation({
  mutationFn: (m: Meta) => excluirMeta(http, m),
  onSuccess: () => {
    exclusao.value = null
    avisar('Meta excluída')
    void invalidar()
  },
  onError: (e) => {
    exclusao.value = null
    avisar('Meta não excluída', mensagem(e), undefined, 'info')
  },
})

// ------------------------------------------------------------------ detalhe (RN-BI-05)
const detalhe = ref<{ indicador: string; pessoaId: number | null; titulo: string } | null>(null)
const registros = useQuery({
  queryKey: computed(() =>
    chavesComercial.detalhe(
      detalhe.value?.indicador ?? '',
      mes.value,
      detalhe.value?.pessoaId ?? null,
    ),
  ),
  queryFn: () =>
    detalharIndicador(http, detalhe.value!.indicador, mes.value, detalhe.value!.pessoaId),
  enabled: computed(() => !!detalhe.value),
})
const unidadeDetalhe = computed(() => registros.data.value?.indicador.unidade ?? 'QUANTIDADE')
</script>

<template>
  <main class="pagina-metas">
    <CabecalhoPagina
      titulo="Metas"
      subtitulo="Metas comerciais da equipe e por pessoa, com o realizado de cada indicador."
    >
      <template #acoes>
        <a class="exportar" :href="urlExportacaoMetas(mes)">Exportar CSV</a>
        <BotaoAcao v-if="!fechado" @click="nova">Nova meta</BotaoAcao>
      </template>
    </CabecalhoPagina>

    <div class="filtros">
      <label class="seletor">
        <select
          aria-label="Mês"
          :value="mes"
          @change="trocarMes(($event.target as HTMLSelectElement).value)"
        >
          <option v-for="m in MESES" :key="m.valor" :value="m.valor">{{ m.rotulo }}</option>
        </select>
      </label>
      <SeloSituacao v-if="fechado" tom="neutro">
        Mês fechado em {{ dataBr(apuracao.data.value?.fechadaEm) }} · apuração congelada
      </SeloSituacao>
      <SeloSituacao v-else tom="info">Mês aberto · calculado agora</SeloSituacao>
    </div>

    <p v-if="apuracao.isPending.value" class="nota" role="status">Carregando as metas…</p>
    <p v-else-if="!apuracao.data.value?.metas.length" class="vazio">
      Nenhuma meta cadastrada para o mês.
    </p>
    <table v-else class="tabela">
      <thead>
        <tr>
          <th>Alvo</th>
          <th>Indicador</th>
          <th class="numero">Meta</th>
          <th class="numero">Realizado</th>
          <th class="numero">Atingido</th>
          <th>Fórmula e fonte</th>
          <th><span class="sr-only">Ações</span></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="a in apuracao.data.value.metas" :key="a.metaId">
          <td>{{ a.pessoa?.nome ?? 'Equipe' }}</td>
          <td>{{ rotuloIndicador(a.indicador) }}</td>
          <td class="numero">{{ formatarUnidade(a.valorAlvo, a.unidade) }}</td>
          <td class="numero">
            <button
              type="button"
              class="link"
              @click="
                detalhe = {
                  indicador: a.indicador,
                  pessoaId: a.pessoa?.id ?? null,
                  titulo: `${rotuloIndicador(a.indicador)} · ${a.pessoa?.nome ?? 'Equipe'}`,
                }
              "
            >
              {{ formatarUnidade(a.realizado, a.unidade) }}
            </button>
          </td>
          <td class="numero">
            <div class="progresso" :aria-label="`${a.percentualAtingido}% da meta`">
              <span :style="{ width: `${Math.min(100, a.percentualAtingido)}%` }" />
            </div>
            {{ a.percentualAtingido.toLocaleString('pt-BR') }}%
          </td>
          <td class="formula">
            {{ a.formula }}<br /><small
              >{{ a.fonte }} · calculado em {{ dataBr(a.calculadoEm) }}</small
            >
          </td>
          <td class="acoes">
            <template v-if="!fechado && metaDe(a)">
              <button type="button" class="link" @click="editar(metaDe(a)!)">Editar</button>
              <button type="button" class="link perigo" @click="exclusao = metaDe(a)!">
                Excluir
              </button>
            </template>
          </td>
        </tr>
      </tbody>
    </table>

    <ModalPainel
      :aberto="formulario.aberto"
      :titulo="formulario.meta ? 'Editar meta' : 'Nova meta'"
      :subtitulo="`Mês ${mes}`"
      @fechar="formulario.aberto = false"
    >
      <form id="form-meta" class="formulario" @submit.prevent="salvar.mutate()">
        <label>
          Alvo
          <select v-model="formulario.alvo" :disabled="!!formulario.meta">
            <option value="EQUIPE">Equipe</option>
            <option value="USUARIO">Pessoa</option>
          </select>
        </label>
        <label v-if="formulario.alvo === 'USUARIO'">
          Pessoa
          <select v-model="formulario.usuarioId" :disabled="!!formulario.meta" required>
            <option v-for="u in equipe.data.value ?? []" :key="u.id" :value="u.id">
              {{ u.nome }}
            </option>
          </select>
        </label>
        <label>
          Indicador
          <select v-model="formulario.indicador" :disabled="!!formulario.meta">
            <option v-for="i in indicadores.data.value ?? []" :key="i.codigo" :value="i.codigo">
              {{ i.rotulo }}
            </option>
          </select>
        </label>
        <label>
          Valor-alvo
          <input v-model="formulario.valor" inputmode="decimal" required />
        </label>
        <p class="nota">
          {{ indicadores.data.value?.find((i) => i.codigo === formulario.indicador)?.formula }}
        </p>
        <p v-if="formulario.erro" class="erro" role="alert">{{ formulario.erro }}</p>
      </form>
      <template #rodape>
        <BotaoAcao variante="contorno" @click="formulario.aberto = false">Cancelar</BotaoAcao>
        <BotaoAcao tipo="submit" :desabilitado="salvar.isPending.value" form="form-meta">
          Salvar
        </BotaoAcao>
      </template>
    </ModalPainel>

    <DialogoConfirmacao
      :aberto="!!exclusao"
      titulo="Excluir meta?"
      confirmar="Excluir"
      @confirmar="exclusao && excluir.mutate(exclusao)"
      @cancelar="exclusao = null"
    >
      A meta sai do mês. O realizado do indicador não muda.
    </DialogoConfirmacao>

    <ModalPainel
      :aberto="!!detalhe"
      :titulo="detalhe?.titulo ?? ''"
      subtitulo="Registros que compõem o total"
      :largura="760"
      @fechar="detalhe = null"
    >
      <p v-if="registros.isPending.value" class="nota" role="status">Carregando…</p>
      <template v-else-if="registros.data.value">
        <p class="nota">
          Total {{ formatarUnidade(registros.data.value.total, unidadeDetalhe) }} ·
          {{ registros.data.value.indicador.formula }}
        </p>
        <table class="tabela">
          <thead>
            <tr>
              <th>Registro</th>
              <th>Descrição</th>
              <th>Pessoa</th>
              <th>Data</th>
              <th class="numero">Valor</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="r in registros.data.value.registros" :key="r.referencia">
              <td>{{ r.referencia }}</td>
              <td>{{ r.descricao }}</td>
              <td>{{ r.pessoa?.nome ?? '—' }}</td>
              <td>{{ dataBr(r.data) }}</td>
              <td class="numero">
                {{ formatarUnidade(r.valor, unidadeDetalhe === 'REAIS' ? 'REAIS' : 'QUANTIDADE') }}
              </td>
            </tr>
          </tbody>
        </table>
      </template>
    </ModalPainel>
  </main>
</template>

<style scoped>
.pagina-metas {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
}

.pagina-metas > :deep(.cabecalho-pagina) {
  margin: 0;
}

.filtros {
  display: flex;
  align-items: center;
  gap: 10px;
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
  vertical-align: top;
}

.tabela th {
  color: var(--cor-texto-2);
  font-weight: 500;
}

.numero {
  text-align: right !important;
  white-space: nowrap;
}

.formula {
  max-width: 360px;
  color: var(--cor-texto-2);
}

.acoes {
  display: flex;
  gap: 12px;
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

.link.perigo {
  color: var(--cor-erro);
}

.progresso {
  display: inline-block;
  width: 60px;
  height: 6px;
  margin-right: 6px;
  overflow: hidden;
  border-radius: 3px;
  background: var(--cor-superficie-2);
  vertical-align: middle;
}

.progresso span {
  display: block;
  height: 6px;
  background: var(--cor-destaque);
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

.formulario select,
.formulario input {
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
}

.nota,
.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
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
