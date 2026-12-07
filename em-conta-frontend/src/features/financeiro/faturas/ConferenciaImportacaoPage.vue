<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  acaoImportacao,
  chavesFaturas,
  competenciaTela,
  confirmarImportacao,
  enderecoOriginal,
  identificarUc,
  obterImportacao,
  type DadosFatura,
  type Importacao,
  type RotaImportacao,
} from './faturas-api'

/**
 * Conferência de uma importação (FE-02, IM-04 e IM-05): o operador abre o original, confere ou corrige
 * os dados extraídos e confirma; o servidor registra a fatura ou deixa a importação em conflito com a
 * fatura já registrada da UC e competência. No conflito, a importação pode virar a segunda via (a
 * anterior é preservada e a nova fica com a conferência pendente), ser corrigida ou descartada.
 * Reprocessar lê de novo o original guardado. Tudo pelas rotas da UC (faturas-concessionaria:importar).
 */
const route = useRoute()
const http = useHttpClient()
const queryClient = useQueryClient()
const rota = computed<RotaImportacao>(() => ({
  associadoId: Number(route.params.associadoId),
  ucId: Number(route.params.ucId),
  importacaoId: Number(route.params.importacaoId),
}))

const consulta = useQuery({
  queryKey: computed(() => chavesFaturas.importacao(rota.value.importacaoId)),
  queryFn: () => obterImportacao(http, rota.value),
})
const importacao = computed(() => consulta.data.value ?? null)
const situacao = computed(() => importacao.value?.resumo.situacao)
const emAberto = computed(
  () => situacao.value === 'AGUARDANDO_CONFERENCIA' || situacao.value === 'EM_CONFLITO',
)
const ucPendente = computed(
  () =>
    importacao.value?.resumo.ucNoDocumento === 'NAO_IDENTIFICADA' &&
    !importacao.value.identificacaoUc,
)
const ucDivergente = computed(() => importacao.value?.resumo.ucNoDocumento === 'NAO_ENCONTRADA')

const ROTULOS: Record<string, string> = {
  competencia: 'Competência',
  valorConta: 'Valor da conta',
  vencimento: 'Vencimento',
  leituraInicio: 'Início da leitura',
  leituraFim: 'Fim da leitura',
  consumoKwh: 'Consumo (kWh)',
  energiaCompensadaKwh: 'Energia compensada (kWh)',
  tarifaKwh: 'Tarifa (R$/kWh)',
  numeroUc: 'Número da UC',
}

const form = reactive({
  competencia: '',
  valorConta: '',
  vencimento: '',
  leituraInicio: '',
  leituraFim: '',
  consumoKwh: '',
  energiaCompensadaKwh: '',
  tarifaKwh: '',
})
watch(
  importacao,
  (i) => {
    if (!i) return
    const d = i.dadosConferidos ?? i.dadosExtraidos
    form.competencia = d.competencia ?? ''
    form.valorConta = d.valorConta == null ? '' : String(d.valorConta)
    form.vencimento = d.vencimento ?? ''
    form.leituraInicio = d.leituraInicio ?? ''
    form.leituraFim = d.leituraFim ?? ''
    form.consumoKwh = d.consumoKwh == null ? '' : String(d.consumoKwh)
    form.energiaCompensadaKwh = d.energiaCompensadaKwh == null ? '' : String(d.energiaCompensadaKwh)
    form.tarifaKwh = d.tarifaKwh == null ? '' : String(d.tarifaKwh)
  },
  { immediate: true },
)
const numero = (t: string) => (t.trim() ? Number(t.trim().replace(',', '.')) : undefined)
const dados = (): DadosFatura => ({
  competencia: form.competencia.trim() || undefined,
  valorConta: numero(form.valorConta),
  vencimento: form.vencimento || undefined,
  leituraInicio: form.leituraInicio || undefined,
  leituraFim: form.leituraFim || undefined,
  consumoKwh: numero(form.consumoKwh),
  energiaCompensadaKwh: numero(form.energiaCompensadaKwh),
  tarifaKwh: numero(form.tarifaKwh),
})

function atualizar(nova?: Importacao) {
  if (nova) queryClient.setQueryData(chavesFaturas.importacao(rota.value.importacaoId), nova)
  void queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
}

const confirmar = useMutation({
  mutationFn: () => confirmarImportacao(http, rota.value, importacao.value!.versao, dados()),
  onSuccess: (nova) => {
    atualizar(nova)
    avisar('Fatura registrada', `${nova.fatura?.identificador ?? 'Fatura'} conferida e registrada.`)
  },
  onError: (erro) => {
    if (codigoDoErro(erro) === 'CONFLITO_COMPETENCIA') void consulta.refetch()
  },
})
const ucImpressa = ref('')
const identificar = useMutation({
  mutationFn: () => identificarUc(http, rota.value, importacao.value!.versao, ucImpressa.value),
  onSuccess: (nova) => {
    atualizar(nova)
    avisar('UC conferida', 'A UC informada corresponde à UC da importação.')
  },
})
const motivo = ref('')
const acao = useMutation({
  mutationFn: (a: 'segunda-via' | 'reprocessamento' | 'descarte') =>
    acaoImportacao(http, rota.value, a, importacao.value!.versao, motivo.value || undefined),
  onSuccess: (nova, a) => {
    atualizar(nova)
    avisar(
      a === 'segunda-via'
        ? 'Segunda via registrada'
        : a === 'reprocessamento'
          ? 'Arquivo lido de novo'
          : 'Importação descartada',
      a === 'segunda-via'
        ? 'A versão anterior ficou preservada; confira a nova.'
        : a === 'reprocessamento'
          ? 'Os dados extraídos foram atualizados.'
          : 'O original fica guardado.',
    )
  },
})
const erros = computed(() => camposDoErro(confirmar.error.value))
const erroGeral = computed(() => {
  for (const m of [confirmar, identificar, acao]) {
    const erro = m.error.value
    if (!erro || Object.keys(camposDoErro(erro)).length) continue
    if (codigoDoErro(erro) === 'CONFLITO_COMPETENCIA') return ''
    return codigoDoErro(erro) === 'CONFLITO_CONCORRENTE'
      ? 'A importação mudou desde que a tela foi aberta. Recarregue e confira de novo.'
      : describeApiError(erro)
  }
  return ''
})
const ocupado = computed(
  () => confirmar.isPending.value || identificar.isPending.value || acao.isPending.value,
)
</script>

<template>
  <main class="pagina-conferencia">
    <TrilhaNavegacao
      separador="›"
      :itens="[
        { rotulo: 'Financeiro', para: { name: 'faturas' } },
        { rotulo: 'Faturas', para: { name: 'faturas' } },
        { rotulo: `Importação ${rota.importacaoId}` },
      ]"
    />
    <p v-if="consulta.isPending.value" role="status">Carregando importação…</p>
    <AvisoCaixa v-else-if="consulta.isError.value" tom="erro" suave>
      {{ describeApiError(consulta.error.value) }}
    </AvisoCaixa>
    <template v-else-if="importacao">
      <header class="cabecalho">
        <div>
          <h1>Conferência da fatura</h1>
          <p class="contexto">
            {{ importacao.resumo.nomeArquivo }} · {{ importacao.resumo.paginas }}
            {{ importacao.resumo.paginas === 1 ? 'página' : 'páginas' }} · UC no documento:
            {{ importacao.ucDocumento ?? importacao.identificacaoUc?.ucInformada ?? 'não lida' }}
          </p>
        </div>
        <span class="espaco" />
        <a class="original" :href="enderecoOriginal(rota)" target="_blank" rel="noopener">
          Abrir original
        </a>
        <BotaoAcao v-if="emAberto" :desabilitado="ocupado" @click="acao.mutate('reprocessamento')">
          Reprocessar
        </BotaoAcao>
      </header>

      <AvisoCaixa v-if="erroGeral" tom="erro" suave>{{ erroGeral }}</AvisoCaixa>

      <AvisoCaixa v-if="situacao === 'CONFIRMADA'" tom="sucesso" suave>
        Fatura registrada.
        <RouterLink
          v-if="importacao.resumo.faturaId"
          :to="{ name: 'fatura', params: { id: importacao.resumo.faturaId } }"
        >
          Ver {{ importacao.fatura?.identificador ?? 'fatura' }}
        </RouterLink>
      </AvisoCaixa>
      <AvisoCaixa v-else-if="situacao === 'DESCARTADA'" tom="info" suave>
        Importação descartada{{
          importacao.motivoDescarte ? `: ${importacao.motivoDescarte}` : ''
        }}. O original fica guardado.
      </AvisoCaixa>

      <template v-if="emAberto">
        <AvisoCaixa v-if="ucDivergente" tom="erro" suave>
          O campo Número da UC traz {{ importacao.ucDocumento }}, outra UC. Descarte esta importação
          e importe o arquivo na UC correta.
        </AvisoCaixa>
        <section v-else-if="ucPendente" class="cartao" aria-labelledby="titulo-uc">
          <h2 id="titulo-uc">Identificar a UC</h2>
          <p class="ajuda">
            O campo Número da UC não foi lido. Abra o original e informe a UC como impressa; ela
            precisa corresponder à UC desta importação.
          </p>
          <div class="linha">
            <CampoEntrada v-model="ucImpressa" rotulo="UC impressa na fatura" :maximo="40" />
            <BotaoAcao
              variante="primario"
              :desabilitado="ocupado || !ucImpressa.trim()"
              @click="identificar.mutate()"
            >
              Informar UC
            </BotaoAcao>
          </div>
        </section>

        <section
          v-if="situacao === 'EM_CONFLITO'"
          class="cartao conflito"
          aria-labelledby="titulo-conflito"
        >
          <h2 id="titulo-conflito">Já existe fatura desta UC na competência</h2>
          <p class="ajuda">
            A fatura {{ importacao.faturaEmConflito?.identificador }} foi preservada. Registre este
            arquivo como segunda via (nova versão), corrija a competência ou descarte.
          </p>
          <table v-if="importacao.divergencias.length" class="divergencias">
            <thead>
              <tr>
                <th scope="col">Campo</th>
                <th scope="col">Registrada</th>
                <th scope="col">Este arquivo</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="d in importacao.divergencias" :key="d.campo">
                <td>{{ ROTULOS[d.campo] ?? d.campo }}</td>
                <td>{{ d.existente ?? 'Não identificado' }}</td>
                <td>{{ d.importado ?? 'Não identificado' }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="ajuda">Os dados são os mesmos da fatura registrada.</p>
          <BotaoAcao
            variante="primario"
            :desabilitado="ocupado"
            @click="acao.mutate('segunda-via')"
          >
            Registrar como segunda via
          </BotaoAcao>
        </section>

        <section v-if="!ucDivergente" class="cartao" aria-labelledby="titulo-dados">
          <h2 id="titulo-dados">Dados da fatura</h2>
          <ul v-if="Object.keys(importacao.pendencias).length" class="pendencias">
            <li v-for="(motivoPendencia, campo) in importacao.pendencias" :key="campo">
              <strong>{{ ROTULOS[campo] ?? campo }}:</strong> {{ motivoPendencia }}
            </li>
          </ul>
          <div class="grade">
            <CampoEntrada
              v-model="form.competencia"
              rotulo="Competência (AAAA-MM)"
              obrigatorio
              :maximo="7"
              :erro="erros.competencia"
            />
            <CampoEntrada
              v-model="form.valorConta"
              rotulo="Valor da conta (R$)"
              obrigatorio
              :maximo="14"
              :erro="erros.valorConta"
            />
            <CampoEntrada
              v-model="form.vencimento"
              rotulo="Vencimento (AAAA-MM-DD)"
              :maximo="10"
              :erro="erros.vencimento"
            />
            <CampoEntrada
              v-model="form.leituraInicio"
              rotulo="Início da leitura (AAAA-MM-DD)"
              :maximo="10"
              :erro="erros.leituraInicio"
            />
            <CampoEntrada
              v-model="form.leituraFim"
              rotulo="Fim da leitura (AAAA-MM-DD)"
              :maximo="10"
              :erro="erros.leituraFim"
            />
            <CampoEntrada
              v-model="form.consumoKwh"
              rotulo="Consumo (kWh)"
              :maximo="14"
              :erro="erros.consumoKwh"
            />
            <CampoEntrada
              v-model="form.energiaCompensadaKwh"
              rotulo="Energia compensada (kWh)"
              ajuda="Em branco se não constar — não é zero"
              :maximo="14"
              :erro="erros.energiaCompensadaKwh"
            />
            <CampoEntrada
              v-model="form.tarifaKwh"
              rotulo="Tarifa (R$/kWh)"
              ajuda="Preço unitário com tributos do consumo; base da cobrança"
              :maximo="14"
              :erro="erros.tarifaKwh"
            />
          </div>
          <p class="ajuda">
            Competência lida: {{ competenciaTela(importacao.dadosExtraidos.competencia) }}. Campo em
            branco fica “Não identificado”.
          </p>
          <div class="acoes">
            <CampoEntrada v-model="motivo" rotulo="Motivo do descarte (opcional)" :maximo="500" />
            <span class="espaco" />
            <BotaoAcao :desabilitado="ocupado" @click="acao.mutate('descarte')">
              Descartar
            </BotaoAcao>
            <BotaoAcao
              variante="primario"
              :desabilitado="ocupado || ucPendente"
              @click="confirmar.mutate()"
            >
              Confirmar e registrar
            </BotaoAcao>
          </div>
        </section>
        <section v-else class="cartao">
          <div class="acoes">
            <CampoEntrada v-model="motivo" rotulo="Motivo do descarte (opcional)" :maximo="500" />
            <span class="espaco" />
            <BotaoAcao :desabilitado="ocupado" @click="acao.mutate('descarte')">
              Descartar
            </BotaoAcao>
          </div>
        </section>
      </template>
    </template>
  </main>
</template>

<style scoped>
.pagina-conferencia {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
}

.cabecalho,
.linha,
.acoes {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.cabecalho {
  align-items: center;
}

h1 {
  margin: 0;
  font-size: 22px;
}

h2 {
  margin: 0 0 8px;
  font-size: 16px;
}

.contexto,
.ajuda {
  margin: 4px 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.espaco {
  flex: 1 0 0;
}

.original {
  color: var(--cor-destaque-forte);
  font-size: 14px;
  font-weight: 600;
}

.cartao {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}

.conflito {
  border-color: var(--cor-alerta);
}

.grade {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px 14px;
}

.pendencias {
  margin: 0;
  padding-left: 18px;
  color: var(--cor-alerta-forte, var(--cor-texto-2));
  font-size: 13px;
}

.divergencias {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.divergencias th,
.divergencias td {
  padding: 8px 10px;
  border-bottom: 1px solid var(--cor-borda);
  text-align: left;
}
</style>
