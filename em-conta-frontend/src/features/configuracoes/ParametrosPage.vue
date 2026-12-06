<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import { formatarDataHora } from '@/features/associados/associados-api'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { camposDoErro } from '@/shared/api/campos'
import { codigoDoErro, describeApiError } from '@/shared/api/errors'
import editar19 from '@/shared/assets/figma/editar-19-texto.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  alterarParametro,
  chavesConfiguracoes,
  listarParametros,
  ROTULO_UNIDADE,
  valorParametro,
  type Parametro,
} from './configuracoes-api'
import LinhaConfiguracao from './LinhaConfiguracao.vue'

/**
 * Parâmetros do sistema (CF-11 e os modais ST-08/ST-09, lidos pelo MCP figma): os documentados na
 * especificação, com valor atual, alcance, origem e última alteração. Editar pede o novo valor (nos
 * limites do catálogo) e a justificativa (mínimo de 10 caracteres); vale para operações futuras e
 * entra na Auditoria. Parâmetro sem valor no documento aparece como pendente: o administrador
 * precisa preencher.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const { data: sessao } = useSessao()
const parametros = useQuery({
  queryKey: chavesConfiguracoes.parametros,
  queryFn: () => listarParametros(http),
})
const podeEditar = computed(() => temPermissao(sessao.value, 'configuracoes:editar'))
const pendentes = computed(() => (parametros.data.value ?? []).filter((p) => p.valor == null))

const editando = ref<Parametro | null>(null)
const novoValor = ref('')
const justificativa = ref('')
function editar(p: Parametro) {
  editando.value = p
  novoValor.value = p.valor == null ? '' : String(p.valor)
  justificativa.value = ''
  salvar.reset()
}
const numero = computed(() => Number(novoValor.value))
const erroValor = computed(() => {
  const p = editando.value
  if (!p || !novoValor.value) return null
  return Number.isInteger(numero.value) && numero.value >= p.minimo && numero.value <= p.maximo
    ? null
    : `Informe um número inteiro entre ${p.minimo} e ${p.maximo}.`
})
const justificativaCurta = computed(() => justificativa.value.trim().length < 10)
const salvar = useMutation({
  mutationFn: () =>
    alterarParametro(
      http,
      editando.value!.chave,
      numero.value,
      editando.value!.versao,
      justificativa.value.trim(),
    ),
  onSuccess: () => {
    editando.value = null
    void queryClient.invalidateQueries({ queryKey: chavesConfiguracoes.todas })
    avisar('Parâmetro atualizado', 'Vale para operações futuras. Registrado na auditoria.')
  },
})
const erros = computed(() => camposDoErro(salvar.error.value))
const erroGeral = computed(() => {
  if (!salvar.isError.value || Object.keys(erros.value).length) return ''
  return codigoDoErro(salvar.error.value) === 'CONFLITO_CONCORRENTE'
    ? 'O parâmetro foi alterado por outra pessoa. Feche e abra de novo para ver o valor atual.'
    : describeApiError(salvar.error.value)
})
function ultimaAlteracao(p: Parametro) {
  if (!p.atualizadoEm) return '—'
  const quem = p.atualizadoPor?.nome ?? 'Valor inicial da especificação'
  return `${formatarDataHora(p.atualizadoEm)} · ${quem}`
}
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Somente parâmetros documentados aparecem aqui. Alterações valem para operações futuras e
      exigem justificativa.
    </AvisoConfiguracao>
    <AvisoConfiguracao v-if="pendentes.length" tom="alerta">
      {{ pendentes.length === 1 ? 'Um parâmetro está' : `${pendentes.length} parâmetros estão` }}
      sem valor: a especificação não o define. Enquanto não for preenchido, a regra que depende dele
      não é aplicada.
    </AvisoConfiguracao>
    <p v-if="parametros.isPending.value" role="status">Carregando…</p>
    <AvisoCaixa v-else-if="parametros.isError.value" tom="erro" suave>
      {{ describeApiError(parametros.error.value) }}
    </AvisoCaixa>
    <CartaoConfiguracao
      v-for="p in parametros.data.value"
      :key="p.chave"
      :titulo="p.titulo"
      :subtitulo="p.descricao"
    >
      <template v-if="podeEditar" #acoes>
        <BotaoAcao :icone="editar19" @click="editar(p)">
          {{ p.valor == null ? 'Preencher' : 'Editar' }}
        </BotaoAcao>
      </template>
      <LinhaConfiguracao
        rotulo="Valor atual"
        :valor="valorParametro(p)"
        :nota="p.valor == null ? 'Pendente: o administrador precisa preencher' : undefined"
      />
      <LinhaConfiguracao rotulo="Alcance" :valor="p.alcance" />
      <LinhaConfiguracao rotulo="Origem" :valor="`Especificação ${p.origem}`" />
      <LinhaConfiguracao rotulo="Última alteração" :valor="ultimaAlteracao(p)" />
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
        <AvisoCaixa v-if="erroGeral" tom="erro" suave>{{ erroGeral }}</AvisoCaixa>
        <div class="lado-a-lado">
          <CampoEntrada :model-value="valorParametro(editando)" rotulo="Valor atual" desabilitado />
          <CampoEntrada
            v-model="novoValor"
            :rotulo="`Novo valor (${ROTULO_UNIDADE[editando.unidade][1]})`"
            obrigatorio
            :ajuda="`Número inteiro entre ${editando.minimo} e ${editando.maximo}`"
            :erro="erroValor ?? erros.valor"
          />
        </div>
        <CampoEntrada
          v-model="justificativa"
          rotulo="Justificativa"
          obrigatorio
          :maximo="500"
          ajuda="Mínimo de 10 caracteres; fica registrada na auditoria"
          :erro="erros.justificativa"
        />
        <AvisoCaixa tom="info" suave>
          Vale para: {{ editando.alcance }} Autoria e data serão registradas.
        </AvisoCaixa>
      </template>
      <template #rodape>
        <span class="espaco" />
        <BotaoAcao @click="editando = null">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :desabilitado="!novoValor || !!erroValor || justificativaCurta || salvar.isPending.value"
          @click="salvar.mutate()"
        >
          {{ salvar.isPending.value ? 'Salvando…' : 'Revisar e confirmar' }}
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
