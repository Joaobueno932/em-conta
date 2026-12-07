<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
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

import { useHttpClient } from '@/app/injection'
import { listarAssociados } from '@/features/associados/associados-api'

import { criarLink, vencimentoEmDiasUteis, type Link } from './links-api'

/**
 * "Criar link de renegociação" (OV-F13, lido pelo MCP figma): a cobrança avulsa por link — nome,
 * associado, descrição, valor, meio de pagamento, prazo e tipo (única). Ligar "Renegociação de
 * débitos" leva ao assistente de renegociação, que preenche o valor com as cobranças vencidas e
 * mantém o vínculo com elas. O link Pix é criado na Solução 360; cartão está fora do escopo atual.
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ criado: [link: Link] }>()
const router = useRouter()
const http = useHttpClient()

const associados = useQuery({
  queryKey: ['links', 'associados'],
  queryFn: () =>
    listarAssociados(http, { busca: '', pagina: 0, tamanho: 100, ordenacao: 'NOME' } as never),
  enabled: aberta,
})
const opcoesAssociado = computed(() =>
  (associados.data.value?.itens ?? []).map((a) => ({ valor: String(a.id), rotulo: a.nome })),
)
const associado = ref('')
const nomeAssociado = computed(
  () => opcoesAssociado.value.find((o) => o.valor === associado.value)?.rotulo ?? '',
)
const falha = ref<string | null>(null)
const enviando = ref(false)
const nome = ref('')
const descricao = ref('')
const valor = ref('')
const meio = ref('Pix')
const prazo = ref('5')
const tipo = ref('Única')
const tentou = ref(false)

const primeiroNome = (n: string) => n.split(' ')[0]
watch(aberta, (v) => {
  if (!v) return
  tentou.value = false
  nome.value = `Cobrança avulsa — ${primeiroNome(nomeAssociado.value)}`
  falha.value = null
  descricao.value = ''
  valor.value = ''
  prazo.value = '5'
})
watch(nomeAssociado, (a) => (nome.value = `Cobrança avulsa — ${primeiroNome(a)}`))

const numero = computed(() => Number(valor.value.replace(/[^\d,]/g, '').replace(',', '.')))
const erros = computed(() => ({
  nome: nome.value.trim() ? null : 'Informe o nome do link.',
  valor: numero.value > 0 ? null : 'Informe um valor maior que zero.',
  prazo: Number(prazo.value) > 0 ? null : 'Informe o prazo em dias úteis.',
  associado: associado.value ? null : 'Escolha o associado.',
}))

async function criar() {
  tentou.value = true
  if (Object.values(erros.value).some(Boolean) || enviando.value) return
  enviando.value = true
  falha.value = null
  try {
    const link = await criarLink(http, {
      associadoId: Number(associado.value),
      finalidade: 'AVULSA',
      valor: Math.round(numero.value * 100) / 100,
      descricao: descricao.value.trim() || nome.value.trim(),
      validoAte: vencimentoEmDiasUteis(Number(prazo.value)),
    })
    aberta.value = false
    emit('criado', link)
  } catch (e) {
    const detalhe = (e as { problem?: { detail?: string } }).problem?.detail
    falha.value = detalhe ?? 'Não foi possível criar o link. Tente de novo.'
  } finally {
    enviando.value = false
  }
}

function renegociar() {
  aberta.value = false
  void router.push({
    name: 'renegociacao',
    query: associado.value ? { associado: associado.value } : {},
  })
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
        :opcoes="[{ valor: '', rotulo: 'Selecione' }, ...opcoesAssociado]"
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
        :opcoes="[{ valor: 'Pix', rotulo: 'Pix (cartão de crédito: fora do escopo atual)' }]"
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
    <AvisoCaixa v-if="falha" tom="erro" compacto>{{ falha }}</AvisoCaixa>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      Para débitos vencidos, use “Renegociar débitos” para manter o vínculo com as cobranças de
      origem.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="link19" :desabilitado="enviando" @click="criar">
        Criar link
      </BotaoAcao>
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
