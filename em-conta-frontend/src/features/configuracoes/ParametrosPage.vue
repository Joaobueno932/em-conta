<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useSessao } from '@/features/auth/auth-api'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import { alterarParametro, listarParametros, type Parametro } from './configuracoes.mock'
import LinhaConfiguracao from './LinhaConfiguracao.vue'

/**
 * Parâmetros do sistema (CF-11 e os modais ST-08/ST-09, lidos pelo MCP figma): só os documentados
 * (RN-CON-06, RN-SAI-01/04), com valor atual, alcance, origem e última alteração. Editar pede o novo
 * valor (inteiro de 1 a 168, demonstrativo) e a justificativa; vale para operações futuras e entra
 * na Auditoria (toast ST-16). Sem endpoint: ilustrativo (configuracoes.mock.ts).
 */
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const parametros = useQuery({
  queryKey: ['configuracoes', 'parametros'],
  queryFn: listarParametros,
})

const editando = ref<Parametro | null>(null)
const novoValor = ref('')
const justificativa = ref('')
function editar(p: Parametro) {
  editando.value = p
  novoValor.value = ''
  justificativa.value = ''
}
const numero = computed(() => Number(novoValor.value))
const erroValor = computed(() =>
  novoValor.value && !(Number.isInteger(numero.value) && numero.value >= 1 && numero.value <= 168)
    ? 'Informe um número inteiro entre 1 e 168.'
    : null,
)
const salvar = useMutation({
  mutationFn: () =>
    alterarParametro(
      editando.value!.id,
      numero.value,
      justificativa.value.trim(),
      sessao.value?.nome ?? 'Você',
    ),
  onSuccess: () => {
    editando.value = null
    void queryClient.invalidateQueries({ queryKey: ['configuracoes'] })
    avisar('Parâmetro atualizado', 'Vale para operações futuras. Registrado na auditoria.')
  },
})
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Somente parâmetros documentados aparecem aqui. Alterações valem para operações futuras e
      exigem justificativa.
    </AvisoConfiguracao>
    <p v-if="parametros.isPending.value" role="status">Carregando…</p>
    <CartaoConfiguracao
      v-for="p in parametros.data.value"
      :key="p.id"
      :titulo="p.titulo"
      :subtitulo="p.subtitulo"
    >
      <template #acoes>
        <BotaoAcao :icone="editar19" @click="editar(p)">Editar</BotaoAcao>
      </template>
      <LinhaConfiguracao rotulo="Valor atual" :valor="`${p.valor} ${p.unidade}`" />
      <LinhaConfiguracao rotulo="Alcance" :valor="p.alcance" />
      <LinhaConfiguracao rotulo="Origem" :valor="p.origem" />
      <LinhaConfiguracao rotulo="Última alteração" :valor="p.ultimaAlteracao" />
    </CartaoConfiguracao>
    <AvisoConfiguracao tom="alerta">
      Juros, multa, vencimento, critérios de elegibilidade e regras de ativação não são parâmetros
      editáveis nesta etapa (pendentes de definição).
    </AvisoConfiguracao>

    <JanelaFigma
      :aberta="!!editando"
      :titulo="editando ? `Editar “${editando.titulo}”` : ''"
      :largura="620"
      :espaco="14"
      @fechar="editando = null"
    >
      <template v-if="editando">
        <div class="lado-a-lado">
          <CampoEntrada
            :model-value="`${editando.valor} ${editando.unidade}`"
            rotulo="Valor atual"
            desabilitado
          />
          <CampoEntrada
            v-model="novoValor"
            :rotulo="`Novo valor (${editando.unidade})`"
            obrigatorio
            ajuda="Número inteiro entre 1 e 168 (demonstrativo)"
            :erro="erroValor"
          />
        </div>
        <CampoEntrada v-model="justificativa" rotulo="Justificativa" obrigatorio :maximo="300" />
        <AvisoCaixa tom="info" suave>{{ editando.nota }}</AvisoCaixa>
      </template>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="editando = null">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :desabilitado="
            !novoValor || !!erroValor || !justificativa.trim() || salvar.isPending.value
          "
          @click="salvar.mutate()"
        >
          Revisar e confirmar
        </BotaoAcao>
      </template>
    </JanelaFigma>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.lado-a-lado {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}

.espaco {
  flex: 1 0 0;
}
</style>
