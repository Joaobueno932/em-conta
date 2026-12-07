<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { camposDoErro } from '@/shared/api/campos'
import { describeApiError } from '@/shared/api/errors'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'
import proibido19 from '@/shared/assets/figma/proibido-19-branco.svg'
import setaDireita19 from '@/shared/assets/figma/seta-direita-19-branco.svg'

import {
  cancelarSolicitacao,
  chavesContratos,
  listarMotivosCancelamento,
  obterContrato,
  temAdesaoAssinada,
} from './contratos-api'

/**
 * Cancelamento da solicitação de assinatura em duas etapas (OV-C07 e OV-C08, lidas pelo MCP
 * figma). Etapa 1, 560 px: o documento, o associado e as assinaturas, o motivo (obrigatório), a
 * observação e o aviso de que só esta solicitação é cancelada. Etapa 2, 500 px: o que acontece, o
 * motivo, a nova situação e "Cancelar solicitação". Ao concluir, o toast de CT-06. Motivos da API
 * (os das pranchas e "Outro", que exige a observação).
 */
const props = defineProps<{ id: number | null }>()
const emit = defineEmits<{ fechar: [] }>()

const queryClient = useQueryClient()
const http = useHttpClient()
const etapa = ref<1 | 2>(1)
const motivo = ref('')
const observacao = ref('')

watch(
  () => props.id,
  () => {
    etapa.value = 1
    motivo.value = ''
    observacao.value = ''
  },
)

const consulta = useQuery({
  queryKey: computed(() => chavesContratos.detalhe(props.id ?? 0)),
  queryFn: () => obterContrato(http, props.id!),
  enabled: computed(() => props.id !== null),
})
const contrato = computed(() => (props.id === null ? null : (consulta.data.value ?? null)))

const motivos = useQuery({
  queryKey: chavesContratos.motivos,
  queryFn: () => listarMotivosCancelamento(http),
  enabled: computed(() => props.id !== null),
})
const opcoesMotivo = computed(() => [
  { valor: '', rotulo: 'Selecione o motivo' },
  ...(motivos.data.value ?? []).map((m) => ({ valor: m, rotulo: m })),
])
const adesao = useQuery({
  queryKey: computed(() => ['contratos', 'adesao', contrato.value?.associadoId ?? 0]),
  queryFn: () => temAdesaoAssinada(http, contrato.value!.associadoId),
  enabled: computed(() => !!contrato.value),
})

const assinaturas = computed(() => {
  const c = contrato.value
  if (!c) return ''
  return `${c.assinaturas} de ${c.signatarios}${c.situacao === 'PARCIAL' ? ' (parcial)' : ''}`
})

// "O Termo de Adesão já assinado continua vigente." quando o documento cancelado é outro.
const adesaoVigente = computed(
  () =>
    !!contrato.value &&
    !contrato.value.documento.startsWith('Termo de Adesão') &&
    !!adesao.data.value,
)

const consequencias = computed(() => {
  const c = contrato.value
  if (!c) return ''
  const partes = [`A solicitação de assinatura do ${c.documento} (${c.associado}) será cancelada.`]
  if (c.assinaturas === 1)
    partes.push('A assinatura já registrada perde efeito para este documento.')
  if (c.assinaturas > 1)
    partes.push('As assinaturas já registradas perdem efeito para este documento.')
  if (adesaoVigente.value) partes.push('O Termo de Adesão já assinado continua vigente.')
  return partes.join(' ')
})

const cancelamento = useMutation({
  mutationFn: () => cancelarSolicitacao(http, contrato.value!, motivo.value, observacao.value),
  onSuccess: async (c) => {
    await queryClient.invalidateQueries({ queryKey: chavesContratos.todos })
    avisar(
      'Solicitação de assinatura cancelada',
      `${c.documento} (${c.associado}).${adesaoVigente.value ? ' O Termo de Adesão já assinado continua vigente.' : ''}`,
    )
    emit('fechar')
  },
})
const erroCancelamento = computed(() => {
  const erro = cancelamento.error.value
  if (!erro) return ''
  return camposDoErro(erro).observacao ?? describeApiError(erro)
})
</script>

<template>
  <JanelaFigma
    :aberta="contrato !== null && etapa === 1"
    titulo="Cancelar solicitação de assinatura"
    subtitulo="Etapa 1 de 2 · Motivo"
    :largura="560"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="contrato">
      <dl class="dados">
        <div>
          <dt>Documento</dt>
          <dd>{{ contrato.documento }}</dd>
        </div>
        <div>
          <dt>Associado</dt>
          <dd>{{ contrato.associado }}</dd>
        </div>
        <div>
          <dt>Assinaturas</dt>
          <dd>{{ assinaturas }}</dd>
        </div>
      </dl>
      <CampoEscolhaFiltro
        v-model="motivo"
        rotulo="Motivo do cancelamento"
        :opcoes="opcoesMotivo"
        formulario
        obrigatorio
      />
      <CampoEntrada
        v-model="observacao"
        rotulo="Observação"
        ajuda="Fica registrada no histórico do documento."
      />
      <AvisoCaixa tom="alerta" suave>
        Cancela somente esta solicitação de assinatura: o link deixa de funcionar. Não encerra
        contratos já assinados nem altera a situação do cliente.
      </AvisoCaixa>
    </template>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Voltar</BotaoAcao>
      <BotaoAcao
        variante="perigo"
        :icone="setaDireita19"
        :desabilitado="!motivo"
        @click="etapa = 2"
      >
        Continuar
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="contrato !== null && etapa === 2"
    titulo="Confirmar cancelamento?"
    subtitulo="Etapa 2 de 2 · Confirmação"
    :largura="500"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="contrato">
      <p class="consequencias">{{ consequencias }}</p>
      <dl class="dados">
        <div>
          <dt>Motivo</dt>
          <dd>{{ motivo }}</dd>
        </div>
        <div>
          <dt>Nova situação</dt>
          <dd>Cancelada</dd>
        </div>
      </dl>
      <AvisoCaixa tom="neutro" suave>
        Para corrigir, gere um novo documento em “Novo contrato”.
      </AvisoCaixa>
      <AvisoCaixa v-if="cancelamento.isError.value" tom="erro" compacto>
        {{ erroCancelamento }}
      </AvisoCaixa>
    </template>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Manter solicitação</BotaoAcao>
      <BotaoAcao
        variante="perigo"
        :icone="proibido19"
        :desabilitado="cancelamento.isPending.value"
        @click="cancelamento.mutate()"
      >
        Cancelar solicitação
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* No quadro, cada linha de dados é um bloco do corpo: 14 px entre elas, borda abaixo (exceto a última). */
.dados {
  display: flex;
  flex-direction: column;
  gap: inherit;
  margin: 0;
}

.dados div {
  display: flex;
  align-items: center;
  padding: 8px 0;
  line-height: normal;
}

.dados div:not(:last-child) {
  border-bottom: 1px solid var(--cor-borda);
}

dt {
  flex-shrink: 0;
  width: 150px;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 400;
}

dd {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
}

.consequencias {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
