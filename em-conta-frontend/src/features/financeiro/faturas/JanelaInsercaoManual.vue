<script setup lang="ts">
import { useMutation, useQuery } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import seta19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { buscarUcs, inserirManual } from './faturas-api'

/**
 * Inserir dados manualmente (MN-01 a MN-03, lidos pelo MCP figma e pelo PDF da prancha): só UCs já
 * cadastradas; energia compensada em branco fica "Não identificado" (nunca zero) e deixa a fatura com
 * conferência pendente. A revisão mostra a origem "Inserção manual" com autor e data. A UC é buscada
 * na API (número, titular ou CPF/CNPJ) e a fatura é gravada pela API; o documento de origem não é
 * guardado nesta etapa.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ salva: [id: number, pendente: boolean] }>()
const { data: sessao } = useSessao()
const http = useHttpClient()

const buscaUc = ref('')
const termoUc = ref('')
let espera: ReturnType<typeof setTimeout> | undefined
watch(buscaUc, (v) => {
  clearTimeout(espera)
  espera = setTimeout(() => (termoUc.value = v), 300)
})
const ucs = useQuery({
  queryKey: computed(() => ['faturas', 'ucs', termoUc.value.trim()]),
  queryFn: () => buscarUcs(http, termoUc.value),
  enabled: computed(() => termoUc.value.trim().length >= 2),
})
const OPCOES_UC = computed(() => [
  { valor: '', rotulo: termoUc.value.trim().length >= 2 ? 'Escolha a UC' : 'Busque a UC acima' },
  ...(ucs.data.value ?? []).map((u) => ({
    valor: String(u.id),
    rotulo: `${u.numero} · ${u.associadoNome}`,
  })),
])
const dados = reactive({
  uc: '',
  competencia: '',
  valor: '',
  vencimento: '',
  consumo: '',
  energia: '',
})
const etapa = ref<'formulario' | 'revisao'>('formulario')
const tentou = ref(false)

watch(aberta, (v) => {
  if (!v) return
  Object.assign(dados, {
    uc: '',
    competencia: '',
    valor: '',
    vencimento: '',
    consumo: '',
    energia: '',
  })
  buscaUc.value = ''
  salvar.reset()
  etapa.value = 'formulario'
  tentou.value = false
})

const numero = (t: string) => {
  const limpo = t.trim().replace(/\./g, '').replace(',', '.')
  return limpo && /^\d+(\.\d{1,2})?$/.test(limpo) ? Number(limpo) : null
}
const erros = computed(() => {
  if (!tentou.value) return {}
  const e: Record<string, string> = {}
  if (!dados.uc) e.uc = 'Escolha a UC.'
  if (!dados.competencia.trim()) e.competencia = 'Informe a competência.'
  else if (!/^(0[1-9]|1[0-2])\/\d{4}$/.test(dados.competencia.trim()))
    e.competencia = 'Use o formato MM/AAAA.'
  if (numero(dados.valor) === null) e.valor = 'Valor inválido.'
  if (dados.consumo.trim() && numero(dados.consumo) === null) e.consumo = 'Valor inválido.'
  if (dados.energia.trim() && numero(dados.energia) === null) e.energia = 'Valor inválido.'
  if (dados.vencimento.trim() && !/^\d{2}\/\d{2}\/\d{4}$/.test(dados.vencimento.trim()))
    e.vencimento = 'Use o formato DD/MM/AAAA.'
  return { ...e, ...camposDoErro(salvar.error.value) }
})
const quantidadeErros = computed(() => Object.keys(erros.value).length)

function revisar() {
  tentou.value = true
  if (!quantidadeErros.value) etapa.value = 'revisao'
}

const hoje = new Date().toLocaleDateString('pt-BR')
const uc = computed(() => (ucs.data.value ?? []).find((u) => String(u.id) === dados.uc))
const energia = computed(() => (dados.energia.trim() ? numero(dados.energia) : null))
const moeda = (v: number | null) =>
  v === null ? '—' : v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const REVISAO = computed(() => [
  { rotulo: 'UC', valor: uc.value ? `${uc.value.numero} · ${uc.value.associadoNome}` : '—' },
  { rotulo: 'Competência', valor: dados.competencia },
  { rotulo: 'Valor da conta', valor: moeda(numero(dados.valor)) },
  {
    rotulo: 'Consumo',
    valor: dados.consumo.trim() ? `${numero(dados.consumo)} kWh` : 'Não identificado',
  },
  {
    rotulo: 'Energia compensada',
    valor:
      energia.value === null
        ? 'Não identificado — não será considerado zero'
        : `${energia.value} kWh`,
  },
  { rotulo: 'Origem', valor: `Inserção manual · ${sessao.value?.nome ?? 'você'} · ${hoje}` },
])

const salvar = useMutation({
  mutationFn: () =>
    inserirManual(http, {
      ucId: Number(dados.uc),
      competencia: dados.competencia.trim(),
      valor: numero(dados.valor)!,
      vencimento: dados.vencimento.trim()
        ? dados.vencimento.trim().split('/').reverse().join('-')
        : null,
      consumo: dados.consumo.trim() ? numero(dados.consumo) : null,
      energiaCompensada: energia.value,
    }),
  onSuccess: (nova) => {
    aberta.value = false
    emit('salva', nova.id, nova.pendente)
  },
  onError: () => {
    if (Object.keys(camposDoErro(salvar.error.value)).length) etapa.value = 'formulario'
  },
})
const erroSalvar = computed(() => {
  const erro = salvar.error.value
  if (!erro || Object.keys(camposDoErro(erro)).length) return ''
  return codigoDoErro(erro) === 'FATURA_JA_REGISTRADA'
    ? 'Já existe fatura desta UC nesta competência. A segunda via entra pela importação do arquivo.'
    : describeApiError(erro)
})
</script>

<template>
  <JanelaFigma
    :aberta="aberta"
    :titulo="etapa === 'formulario' ? 'Inserir dados manualmente' : 'Revisar inserção manual'"
    :largura="700"
    :espaco="12"
    @fechar="aberta = false"
  >
    <template v-if="etapa === 'formulario'">
      <AvisoCaixa v-if="quantidadeErros" tom="erro" suave>
        Corrija {{ quantidadeErros }} {{ quantidadeErros === 1 ? 'campo' : 'campos' }} para
        continuar.
      </AvisoCaixa>
      <div class="par">
        <div class="campo-uc">
          <CampoEntrada
            v-model="buscaUc"
            rotulo="Buscar UC"
            placeholder="Número, titular ou CPF/CNPJ"
            :maximo="100"
          />
          <CampoEscolhaFiltro
            v-model="dados.uc"
            rotulo="UC"
            :opcoes="OPCOES_UC"
            formulario
            obrigatorio
          />
          <p class="ajuda" :class="{ erro: erros.uc }">
            {{ erros.uc ?? 'Somente UCs já cadastradas' }}
          </p>
        </div>
        <CampoEntrada
          v-model="dados.competencia"
          rotulo="Competência"
          obrigatorio
          placeholder="MM/AAAA"
          :maximo="7"
          :erro="erros.competencia"
        />
      </div>
      <div class="par">
        <CampoEntrada
          v-model="dados.valor"
          rotulo="Valor da conta (R$)"
          obrigatorio
          :maximo="12"
          :erro="erros.valor"
        />
        <CampoEntrada
          v-model="dados.vencimento"
          rotulo="Vencimento da conta"
          placeholder="DD/MM/AAAA"
          :maximo="10"
          :erro="erros.vencimento"
        />
      </div>
      <div class="par">
        <CampoEntrada
          v-model="dados.consumo"
          rotulo="Consumo (kWh)"
          :maximo="9"
          :erro="erros.consumo"
        />
        <CampoEntrada
          v-model="dados.energia"
          rotulo="Energia compensada (kWh)"
          ajuda="Deixe em branco se não constar — não será zero"
          :maximo="9"
          :erro="erros.energia"
        />
      </div>
      <AvisoCaixa tom="info" suave>
        Origem registrada como “Inserção manual”, com autoria e data. Não é apresentada como
        extração automática.
      </AvisoCaixa>
    </template>

    <template v-else>
      <dl class="revisao">
        <template v-for="r in REVISAO" :key="r.rotulo">
          <dt>{{ r.rotulo }}</dt>
          <dd>{{ r.valor }}</dd>
        </template>
      </dl>
      <AvisoCaixa v-if="energia === null" tom="alerta" suave>
        Sem energia compensada informada, a fatura fica com conferência pendente e não segue para
        cobrança.
      </AvisoCaixa>
    </template>

    <AvisoCaixa v-if="erroSalvar" tom="erro" suave>{{ erroSalvar }}</AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <template v-if="etapa === 'formulario'">
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="seta19" @click="revisar">Revisar</BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="etapa = 'formulario'">Voltar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="check19"
          :desabilitado="salvar.isPending.value"
          @click="salvar.mutate()"
        >
          Salvar fatura
        </BotaoAcao>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* MN-01: pares de campos lado a lado, 14 px entre eles. */
.par {
  display: flex;
  gap: 14px;
  align-items: flex-start;
}

.par > * {
  flex: 1 0 0;
  min-width: 0;
}

.campo-uc {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ajuda {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.ajuda.erro {
  color: var(--cor-erro-icone);
}

/* Anexar documento: superfície-2, 10 × 14 px, ícone de 19,2 px e texto de 13 px. */
.anexo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 13px;
  line-height: normal;
  cursor: pointer;
}

.anexo img {
  display: block;
  flex-shrink: 0;
}

.revisao {
  display: grid;
  grid-template-columns: 180px 1fr;
  margin: 0;
  font-size: 13px;
  line-height: normal;
}

.revisao dt,
.revisao dd {
  margin: 0;
  padding: 8px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.revisao dt {
  color: var(--cor-texto-2);
}

.revisao dd {
  font-weight: 500;
}

.espaco {
  flex: 1 0 0;
}
</style>
