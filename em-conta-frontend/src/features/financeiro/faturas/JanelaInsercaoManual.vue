<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'

import { useSessao } from '@/features/auth/auth-api'
import arquivo19 from '@/shared/assets/figma/arquivo-19-texto2.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import seta19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { inserirManual, ucsCadastradas } from './faturas.mock'

/**
 * Inserir dados manualmente (MN-01 a MN-03, lidos pelo MCP figma e pelo PDF da prancha): só UCs já
 * cadastradas; energia compensada em branco fica "Não identificado" (nunca zero) e deixa a fatura com
 * conferência pendente. A revisão mostra a origem "Inserção manual" com autor e data.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ salva: [id: number, pendente: boolean] }>()
const { data: sessao } = useSessao()

const ucs = ucsCadastradas()
const OPCOES_UC = [
  { valor: '', rotulo: 'Escolha a UC' },
  ...ucs.map((u) => ({ valor: u.uc, rotulo: `${u.uc} · ${u.associado}` })),
]
const dados = reactive({
  uc: '',
  competencia: '',
  valor: '',
  vencimento: '',
  consumo: '',
  energia: '',
})
const documento = ref<string | null>(null)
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
  documento.value = null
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
  return e
})
const quantidadeErros = computed(() => Object.keys(erros.value).length)

function revisar() {
  tentou.value = true
  if (!quantidadeErros.value) etapa.value = 'revisao'
}

const hoje = new Date().toLocaleDateString('pt-BR')
const uc = computed(() => ucs.find((u) => u.uc === dados.uc))
const energia = computed(() => (dados.energia.trim() ? numero(dados.energia) : null))
const moeda = (v: number | null) =>
  v === null ? '—' : v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const REVISAO = computed(() => [
  { rotulo: 'UC', valor: uc.value ? `${uc.value.uc} · ${uc.value.associado}` : '—' },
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
  {
    rotulo: 'Documento de origem',
    valor: documento.value ? `${documento.value} (anexado)` : 'Nenhum',
  },
])

function salvar() {
  const nova = inserirManual({
    uc: dados.uc,
    competencia: dados.competencia.trim(),
    valor: numero(dados.valor)!,
    vencimento: dados.vencimento.trim(),
    consumo: dados.consumo.trim() ? numero(dados.consumo) : null,
    energiaCompensada: energia.value,
    documento: documento.value,
  })
  aberta.value = false
  emit('salva', nova.id, nova.conferencia === 'PENDENTE')
}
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
      <label class="anexo">
        <img :src="arquivo19" alt="" width="19.2" height="19.2" />
        {{ documento ?? 'Anexar arquivo' }} · documento de origem (opcional)
        <input
          class="visualmente-oculto"
          type="file"
          accept=".pdf,.xml,image/*"
          aria-label="Documento de origem (opcional)"
          @change="documento = ($event.target as HTMLInputElement).files?.[0]?.name ?? null"
        />
      </label>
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

    <template #rodape>
      <span class="espaco" />
      <template v-if="etapa === 'formulario'">
        <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="seta19" @click="revisar">Revisar</BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="etapa = 'formulario'">Voltar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="check19" @click="salvar">Salvar fatura</BotaoAcao>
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
