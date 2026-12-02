<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import interruptor44 from '@/shared/assets/figma/interruptor-44-desligado.svg'
import link19 from '@/shared/assets/figma/link-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { ASSOCIADOS_COBRANCA } from './cobrancas.mock'
import { criarLink, vencimentoEmDiasUteis, type Link, type MeioLink } from './links.mock'

/**
 * "Criar link de renegociação" (OV-F13, lido pelo MCP figma): a cobrança avulsa por link — nome,
 * associado, descrição, valor, meio de pagamento, prazo e tipo (única). Ligar "Renegociação de
 * débitos" leva ao assistente de renegociação, que preenche o valor com as cobranças vencidas e
 * mantém o vínculo com elas. O link criado é demonstrativo.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ criado: [link: Link] }>()
const router = useRouter()

const associado = ref('Juliana Martins Rocha')
const nome = ref('')
const descricao = ref('')
const valor = ref('')
const meio = ref<MeioLink>('Pix')
const prazo = ref('5')
const tipo = ref('Única')
const tentou = ref(false)

const primeiroNome = (n: string) => n.split(' ')[0]
watch(aberta, (v) => {
  if (!v) return
  tentou.value = false
  nome.value = `Cobrança avulsa — ${primeiroNome(associado.value)}`
  descricao.value = ''
  valor.value = ''
  prazo.value = '5'
})
watch(associado, (a) => (nome.value = `Cobrança avulsa — ${primeiroNome(a)}`))

const numero = computed(() => Number(valor.value.replace(/[^\d,]/g, '').replace(',', '.')))
const erros = computed(() => ({
  nome: nome.value.trim() ? null : 'Informe o nome do link.',
  valor: numero.value > 0 ? null : 'Informe um valor maior que zero.',
  prazo: Number(prazo.value) > 0 ? null : 'Informe o prazo em dias úteis.',
}))

function criar() {
  tentou.value = true
  if (Object.values(erros.value).some(Boolean)) return
  const a = ASSOCIADOS_COBRANCA.find((x) => x.nome === associado.value)
  const link = criarLink({
    associado: associado.value,
    documento: a?.documento ?? '',
    finalidade: 'AVULSA',
    meio: meio.value,
    debitos: [],
    juros: 0,
    avulso: numero.value,
    descricao: descricao.value.trim() || 'Cobrança avulsa',
    vencimento: vencimentoEmDiasUteis(Number(prazo.value)),
  })
  aberta.value = false
  emit('criado', link)
}

function renegociar() {
  aberta.value = false
  void router.push({ name: 'renegociacao', query: { associado: associado.value } })
}
</script>

<template>
  <JanelaFigma
    :aberta
    titulo="Criar link de renegociação"
    :largura="560"
    :espaco="12"
    @fechar="aberta = false"
  >
    <button type="button" role="switch" aria-checked="false" class="alternar" @click="renegociar">
      <span>
        Renegociação de débitos — preenche o valor com as cobranças vencidas do associado
      </span>
      <img :src="interruptor44" alt="" width="44" height="26" />
    </button>
    <div class="dupla">
      <CampoEntrada v-model="nome" rotulo="Nome" obrigatorio :erro="tentou ? erros.nome : null" />
      <CampoEscolhaFiltro
        v-model="associado"
        rotulo="Associado"
        formulario
        :opcoes="ASSOCIADOS_COBRANCA.map((a) => ({ valor: a.nome, rotulo: a.nome }))"
      />
    </div>
    <CampoEntrada v-model="descricao" rotulo="Descrição" placeholder="Segunda via de documento" />
    <div class="dupla">
      <CampoEntrada
        v-model="valor"
        rotulo="Valor"
        obrigatorio
        placeholder="R$ 0,00"
        :erro="tentou ? erros.valor : null"
      />
      <CampoEscolhaFiltro
        v-model="meio"
        rotulo="Meio de pagamento"
        formulario
        :opcoes="[
          { valor: 'Pix', rotulo: 'Pix' },
          { valor: 'Cartão de crédito', rotulo: 'Cartão de crédito' },
        ]"
      />
    </div>
    <div class="dupla">
      <CampoEntrada
        v-model="prazo"
        rotulo="Prazo (dias úteis)"
        obrigatorio
        :erro="tentou ? erros.prazo : null"
      />
      <CampoEscolhaFiltro
        v-model="tipo"
        rotulo="Tipo de cobrança"
        formulario
        :opcoes="[{ valor: 'Única', rotulo: 'Única' }]"
      />
    </div>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      Para débitos vencidos, use “Renegociar débitos” para manter o vínculo com as cobranças de
      origem.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="link19" @click="criar">Criar link</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.alternar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  border: none;
  background: none;
  color: var(--cor-texto);
  font: inherit;
  font-size: 14px;
  line-height: normal;
  text-align: left;
  cursor: pointer;
}

.alternar span {
  flex: 1 0 0;
}

.alternar img {
  display: block;
  flex-shrink: 0;
}

.dupla {
  display: flex;
  gap: 14px;
}

.dupla > * {
  flex: 1 0 0;
  min-width: 0;
}

.espaco {
  flex: 1 0 0;
}
</style>
