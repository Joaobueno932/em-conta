<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { formatarDataHora } from '@/features/associados/associados-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  alterarConfiguracao,
  CAMPOS_INSTITUCIONAIS,
  chavesSimulador,
  configuracaoVigente,
  gravar,
  GRUPOS_NUMERICOS,
  ler,
  paraNumero,
  paraTexto,
  versaoConfiguracao,
  versoesConfiguracao,
  type ConfiguracaoSimulador,
  type VersaoConfiguracao,
} from './simulador-config-api'

/**
 * Configuração do simulador (permissão simulador:configurar): tarifas sem tributos, impostos, bandeiras, COSIP,
 * consumo mínimo, usina, projeção e textos da proposta. Salvar grava uma versão nova com justificativa (auditoria
 * campo a campo); as cobranças emitidas depois usam a tarifa da versão vigente. Versões anteriores só para consulta.
 */
const http = useHttpClient()
const queryClient = useQueryClient()

const vigente = useQuery({
  queryKey: chavesSimulador.vigente,
  queryFn: () => configuracaoVigente(http),
})
const versoes = useQuery({
  queryKey: chavesSimulador.versoes,
  queryFn: () => versoesConfiguracao(http),
})

// Edita-se a partir da versão mais recente (que pode estar agendada para o futuro); as demais só para consulta.
const ultimaNumero = computed(() => versoes.data.value?.[0]?.versao ?? null)
const ultima = useQuery({
  queryKey: computed(() => chavesSimulador.versao(ultimaNumero.value ?? 0)),
  queryFn: () => versaoConfiguracao(http, ultimaNumero.value!),
  enabled: computed(() => ultimaNumero.value !== null),
})
const consultada = ref<number | null>(null)
const anterior = useQuery({
  queryKey: computed(() => chavesSimulador.versao(consultada.value ?? 0)),
  queryFn: () => versaoConfiguracao(http, consultada.value!),
  enabled: computed(() => consultada.value !== null),
})
const exibida = computed<VersaoConfiguracao | undefined>(() =>
  consultada.value !== null ? anterior.data.value : ultima.data.value,
)
const hoje = () => new Date().toLocaleDateString('sv-SE')
const vigenteDesde = ref(hoje())
const dataBr = (d?: string | null) => (d ? d.split('-').reverse().join('/') : '—')
function situacaoVersao(v: { vigente: boolean; vigenteDesde: string }) {
  if (v.vigente) return 'Vigente hoje'
  return v.vigenteDesde > hoje() ? 'Agendada' : 'Substituída'
}
const somenteLeitura = computed(() => consultada.value !== null)

interface FaixaTexto {
  minimo: string
  maximo: string
  valor: string
}
const formulario = reactive({
  vigenciaTarifas: '',
  campos: {} as Record<string, string>,
  cosipResidencial: [] as FaixaTexto[],
  cosipDemais: [] as FaixaTexto[],
  observacoes: [] as string[],
})
const justificativa = ref('')
const original = ref('')

const TODOS_CAMPOS = [
  ...GRUPOS_NUMERICOS.flatMap((g) => g.campos.map((c) => c.caminho)),
  ...CAMPOS_INSTITUCIONAIS.map((c) => c.caminho),
]
const NUMERICOS = new Set(GRUPOS_NUMERICOS.flatMap((g) => g.campos.map((c) => c.caminho)))

const faixaTexto = (f: { minimo: number; maximo: number; valor: number }): FaixaTexto => ({
  minimo: paraTexto(f.minimo),
  maximo: paraTexto(f.maximo),
  valor: paraTexto(f.valor),
})

function preencher(c: ConfiguracaoSimulador) {
  formulario.vigenciaTarifas = c.vigenciaTarifas
  formulario.campos = Object.fromEntries(TODOS_CAMPOS.map((k) => [k, paraTexto(ler(c, k))]))
  formulario.cosipResidencial = c.cosipResidencial.map(faixaTexto)
  formulario.cosipDemais = c.cosipDemais.map(faixaTexto)
  formulario.observacoes = [...c.observacoesProposta]
  justificativa.value = ''
  vigenteDesde.value = hoje()
  original.value = JSON.stringify(formulario)
}
watch(exibida, (v) => v && preencher(v.configuracao as ConfiguracaoSimulador), { immediate: true })

const alterado = computed(
  () => !somenteLeitura.value && JSON.stringify(formulario) !== original.value,
)

/** Erros que o navegador já pega (número inválido); as demais regras ficam no backend. */
const errosLocais = computed(() => {
  const erros: Record<string, string> = {}
  for (const k of NUMERICOS) {
    if (Number.isNaN(paraNumero(formulario.campos[k] ?? ''))) erros[k] = 'Informe um número.'
  }
  for (const nome of ['cosipResidencial', 'cosipDemais'] as const) {
    formulario[nome].forEach((f, i) => {
      for (const p of ['minimo', 'maximo', 'valor'] as const) {
        if (Number.isNaN(paraNumero(f[p]))) erros[`${nome}[${i}].${p}`] = 'Informe um número.'
      }
    })
  }
  return erros
})

function montar(): ConfiguracaoSimulador {
  const c: Record<string, unknown> = { vigenciaTarifas: formulario.vigenciaTarifas }
  for (const k of TODOS_CAMPOS) {
    const texto = formulario.campos[k] ?? ''
    gravar(c, k, NUMERICOS.has(k) ? paraNumero(texto) : texto.trim())
  }
  const faixas = (lista: FaixaTexto[]) =>
    lista.map((f) => ({
      minimo: paraNumero(f.minimo),
      maximo: paraNumero(f.maximo),
      valor: paraNumero(f.valor),
    }))
  c.cosipResidencial = faixas(formulario.cosipResidencial)
  c.cosipDemais = faixas(formulario.cosipDemais)
  c.observacoesProposta = formulario.observacoes.map((o) => o.trim())
  return c as unknown as ConfiguracaoSimulador
}

const salvar = useMutation({
  mutationFn: () =>
    alterarConfiguracao(
      http,
      exibida.value!.versao,
      vigenteDesde.value,
      montar(),
      justificativa.value.trim(),
    ),
  onSuccess: async (nova) => {
    queryClient.setQueryData(chavesSimulador.versao(nova.versao), nova)
    await queryClient.invalidateQueries({ queryKey: chavesSimulador.todas })
    preencher(nova.configuracao as ConfiguracaoSimulador)
    avisar(
      `Versão ${nova.versao} gravada`,
      `Vigente a partir de ${dataBr(nova.vigenteDesde)}: o simulador a usa a partir dessa data e a cobrança, nas competências desde então. Registrado na auditoria.`,
    )
  },
})
const erros = computed(() => ({ ...camposDoErro(salvar.error.value), ...errosLocais.value }))
const erroGeral = computed(() => {
  if (!salvar.isError.value) return ''
  if (codigoDoErro(salvar.error.value) === 'CONFLITO_CONCORRENTE') {
    return 'A configuração foi alterada por outra pessoa. Recarregue a página para ver a versão atual.'
  }
  const campos = camposDoErro(salvar.error.value)
  const primeiro = Object.entries(campos)[0]
  return primeiro ? `${primeiro[0]}: ${primeiro[1]}` : describeApiError(salvar.error.value)
})
const podeSalvar = computed(
  () =>
    alterado.value &&
    !Object.keys(errosLocais.value).length &&
    justificativa.value.trim().length >= 10 &&
    /^\d{4}-\d{2}-\d{2}$/.test(vigenteDesde.value) &&
    !salvar.isPending.value,
)

function descartar() {
  if (exibida.value) preencher(exibida.value.configuracao as ConfiguracaoSimulador)
  salvar.reset()
}
function adicionarFaixa(nome: 'cosipResidencial' | 'cosipDemais') {
  formulario[nome].push({ minimo: '', maximo: '', valor: '' })
}
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      A tarifa sem tributos desta configuração é a que a cobrança usa, pela classificação da UC (B4
      tem a sua; B1, B2, B3 e MT usam a de baixa tensão). Cada alteração vira uma versão nova, com
      data de início e justificativa. O simulador usa a versão vigente hoje; a cobrança, a vigente
      na competência (cobranças já emitidas não mudam).
    </AvisoConfiguracao>

    <p v-if="vigente.isPending.value || versoes.isPending.value" role="status">Carregando…</p>
    <AvisoCaixa v-else-if="vigente.isError.value" tom="erro" suave>
      {{ describeApiError(vigente.error.value) }}
    </AvisoCaixa>

    <template v-else-if="exibida">
      <AvisoCaixa v-if="somenteLeitura" tom="alerta" suave>
        Consultando a versão {{ exibida.versao }} (só leitura). A edição parte da mais recente, a
        {{ ultimaNumero }}.
        <template #acao>
          <button type="button" class="link" @click="consultada = null">
            Voltar à mais recente
          </button>
        </template>
      </AvisoCaixa>

      <CartaoConfiguracao
        :titulo="`Versão ${exibida.versao} · vigente a partir de ${dataBr(exibida.vigenteDesde)} · ${situacaoVersao(exibida)}`"
        :subtitulo="
          exibida.criadaPor
            ? `${formatarDataHora(exibida.criadaEm)} · ${exibida.criadaPor.nome}${exibida.justificativa ? ` · ${exibida.justificativa}` : ''}`
            : `${formatarDataHora(exibida.criadaEm)} · valores da planilha do simulador`
        "
      >
        <CampoEntrada
          v-model="formulario.vigenciaTarifas"
          rotulo="Vigência das tarifas (aaaa-mm-dd)"
          :desabilitado="somenteLeitura"
          :erro="erros.vigenciaTarifas"
        />
      </CartaoConfiguracao>

      <CartaoConfiguracao
        v-for="g in GRUPOS_NUMERICOS"
        :key="g.titulo"
        :titulo="g.titulo"
        :subtitulo="g.subtitulo"
      >
        <div class="grade">
          <CampoEntrada
            v-for="c in g.campos"
            :key="c.caminho"
            :model-value="formulario.campos[c.caminho] ?? ''"
            @update:model-value="formulario.campos[c.caminho] = $event"
            :rotulo="c.rotulo"
            :desabilitado="somenteLeitura"
            :erro="erros[c.caminho]"
          />
        </div>
      </CartaoConfiguracao>

      <CartaoConfiguracao
        v-for="t in [
          { nome: 'cosipResidencial' as const, titulo: 'COSIP — residencial (R$)' },
          { nome: 'cosipDemais' as const, titulo: 'COSIP — demais classes (R$)' },
        ]"
        :key="t.nome"
        :titulo="t.titulo"
        subtitulo="Faixas de consumo (kWh) em ordem crescente; vale a primeira cujo máximo cobre o consumo."
      >
        <table class="tabela">
          <thead>
            <tr>
              <th scope="col">Mínimo (kWh)</th>
              <th scope="col">Máximo (kWh)</th>
              <th scope="col">Valor (R$)</th>
              <th scope="col"><span class="visualmente-oculto">Ações</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(f, i) in formulario[t.nome]" :key="i">
              <td v-for="p in ['minimo', 'maximo', 'valor'] as const" :key="p">
                <input
                  v-model="f[p]"
                  class="entrada"
                  :aria-label="`${t.titulo}, faixa ${i + 1}, ${p}`"
                  :aria-invalid="erros[`${t.nome}[${i}].${p}`] ? 'true' : undefined"
                  :disabled="somenteLeitura"
                />
                <small v-if="erros[`${t.nome}[${i}].${p}`]" class="erro">
                  {{ erros[`${t.nome}[${i}].${p}`] }}
                </small>
              </td>
              <td>
                <button
                  v-if="!somenteLeitura && formulario[t.nome].length > 1"
                  type="button"
                  class="link"
                  @click="formulario[t.nome].splice(i, 1)"
                >
                  Remover
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="erros[t.nome]" class="erro">{{ erros[t.nome] }}</p>
        <button v-if="!somenteLeitura" type="button" class="link" @click="adicionarFaixa(t.nome)">
          Adicionar faixa
        </button>
      </CartaoConfiguracao>

      <CartaoConfiguracao titulo="Dados institucionais" subtitulo="Aparecem na proposta.">
        <div class="grade">
          <CampoEntrada
            v-for="c in CAMPOS_INSTITUCIONAIS"
            :key="c.caminho"
            :model-value="formulario.campos[c.caminho] ?? ''"
            @update:model-value="formulario.campos[c.caminho] = $event"
            :rotulo="c.rotulo"
            :maximo="200"
            :desabilitado="somenteLeitura"
            :erro="erros[c.caminho]"
          />
        </div>
      </CartaoConfiguracao>

      <CartaoConfiguracao
        titulo="Observações da proposta"
        subtitulo="Uma por linha no rodapé da proposta; até 300 caracteres cada."
      >
        <div v-for="(_, i) in formulario.observacoes" :key="i" class="observacao">
          <CampoEntrada
            :model-value="formulario.observacoes[i] ?? ''"
            @update:model-value="formulario.observacoes[i] = $event"
            :rotulo="`Observação ${i + 1}`"
            :maximo="300"
            :desabilitado="somenteLeitura"
            :erro="erros[`observacoesProposta[${i}]`]"
          />
          <button
            v-if="!somenteLeitura && formulario.observacoes.length > 1"
            type="button"
            class="link"
            @click="formulario.observacoes.splice(i, 1)"
          >
            Remover
          </button>
        </div>
        <button
          v-if="!somenteLeitura"
          type="button"
          class="link"
          @click="formulario.observacoes.push('')"
        >
          Adicionar observação
        </button>
      </CartaoConfiguracao>

      <CartaoConfiguracao v-if="!somenteLeitura" titulo="Salvar como nova versão">
        <AvisoCaixa v-if="erroGeral" tom="erro" suave>{{ erroGeral }}</AvisoCaixa>
        <CampoEntrada
          v-model="vigenteDesde"
          rotulo="Vigente a partir de"
          tipo="date"
          obrigatorio
          ajuda="Data de início: a cobrança usa esta versão nas competências a partir desta data"
          :erro="erros.vigenteDesde"
        />
        <CampoEntrada
          v-model="justificativa"
          rotulo="Justificativa"
          obrigatorio
          :maximo="500"
          ajuda="Mínimo de 10 caracteres; fica registrada na auditoria"
          :erro="erros.justificativa"
        />
        <div class="acoes">
          <BotaoAcao :desabilitado="!alterado" @click="descartar">Descartar alterações</BotaoAcao>
          <BotaoAcao variante="primario" :desabilitado="!podeSalvar" @click="salvar.mutate()">
            {{ salvar.isPending.value ? 'Salvando…' : 'Salvar nova versão' }}
          </BotaoAcao>
        </div>
      </CartaoConfiguracao>
    </template>

    <CartaoConfiguracao
      titulo="Versões"
      subtitulo="Vale a de início mais recente até a data (empate: a de número maior)."
    >
      <p v-if="versoes.isPending.value" role="status">Carregando…</p>
      <table v-else class="tabela">
        <thead>
          <tr>
            <th scope="col">Versão</th>
            <th scope="col">Vigente a partir de</th>
            <th scope="col">Situação</th>
            <th scope="col">Gravada em</th>
            <th scope="col">Autor</th>
            <th scope="col">Justificativa</th>
            <th scope="col"><span class="visualmente-oculto">Ações</span></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="v in versoes.data.value" :key="v.versao">
            <td>{{ v.versao }}</td>
            <td>{{ dataBr(v.vigenteDesde) }}</td>
            <td>{{ situacaoVersao(v) }}</td>
            <td>{{ formatarDataHora(v.criadaEm) }}</td>
            <td>{{ v.criadaPor?.nome ?? 'Valor inicial' }}</td>
            <td>{{ v.justificativa ?? '—' }}</td>
            <td>
              <button
                v-if="v.versao !== exibida?.versao"
                type="button"
                class="link"
                @click="consultada = v.versao === ultimaNumero ? null : v.versao"
              >
                Consultar
              </button>
              <span v-else>Exibida</span>
            </td>
          </tr>
        </tbody>
      </table>
    </CartaoConfiguracao>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.grade {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 20px;
}

.tabela {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.tabela th {
  padding: 8px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-weight: 500;
  text-align: left;
}

.tabela td {
  padding: 6px 8px;
  border-bottom: 1px solid var(--cor-borda);
  vertical-align: top;
}

.entrada {
  box-sizing: border-box;
  width: 100%;
  padding: 6px 8px;
  border: 1px solid var(--cor-borda);
  border-radius: 6px;
  font: inherit;
}

.erro {
  display: block;
  margin: 2px 0 0;
  color: var(--cor-erro);
  font-size: 12px;
}

.observacao {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.observacao > :first-child {
  flex: 1 0 0;
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  text-decoration: underline;
  cursor: pointer;
}

.acoes {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}
</style>
