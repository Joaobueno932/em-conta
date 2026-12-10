<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import { describeApiError } from '@/shared/api/errors'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import ListaDados from '@/shared/components/ListaDados.vue'
import ModalPainel from '@/shared/components/ModalPainel.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  chavesCobrancasGdash,
  competenciaGdash,
  dataGdash,
  moeda,
  obterCobrancaGdash,
  registrarBaixaManual,
  ROTULOS_SITUACAO_GDASH,
  rotuloEventoGdash,
  TOM_SITUACAO_GDASH,
} from './cobrancas-gdash-api'

/**
 * Detalhe de uma cobrança histórica do GDASH: valores, trilha (importada, atualizada, baixa manual) e, para
 * as em aberto, a baixa manual (permissão `cobrancas-gdash:baixar`). A cobrança não vai à Solução 360.
 */
const props = defineProps<{ id: number | null }>()
const emit = defineEmits<{ fechar: [] }>()

const http = useHttpClient()
const cliente = useQueryClient()
const { data: sessao } = useSessao()
const podeBaixar = computed(() => temPermissao(sessao.value, 'cobrancas-gdash:baixar'))

const detalhe = useQuery({
  queryKey: computed(() => chavesCobrancasGdash.detalhe(props.id ?? 0)),
  queryFn: () => obterCobrancaGdash(http, props.id!),
  enabled: computed(() => props.id !== null),
})
const c = computed(() => detalhe.data.value?.cobranca)

const itens = computed(() => {
  const x = c.value
  if (!x) return []
  return [
    { rotulo: 'Associado', valor: x.associadoNome },
    { rotulo: 'UC', valor: x.ucNumero ?? '—' },
    { rotulo: 'Competência', valor: competenciaGdash(x.competencia) },
    { rotulo: 'Vencimento', valor: dataGdash(x.vencimento) },
    { rotulo: 'Pagamento (GDASH)', valor: dataGdash(x.pagamento) },
    { rotulo: 'Valor total', valor: moeda(x.valorTotal) },
    { rotulo: 'Valor pago (GDASH)', valor: moeda(x.valorPago) },
    { rotulo: 'Multas/juros', valor: moeda(x.multasJuros) },
    { rotulo: 'Desconto', valor: moeda(x.desconto) },
    { rotulo: 'Fatura da concessionária', valor: moeda(x.valorFaturaConcessionaria) },
    { rotulo: 'Outros valores SPE', valor: moeda(x.outrosValoresSpe) },
    {
      rotulo: 'Consumo compensado',
      valor: x.consumoCompensadoKwh == null ? '—' : `${x.consumoCompensadoKwh} kWh`,
    },
    { rotulo: 'Usina', valor: x.usinaNome ?? '—' },
    { rotulo: 'Status no GDASH', valor: x.situacaoGdash ?? '—' },
    { rotulo: 'Id no GDASH', valor: x.gdashId },
  ]
})

const aberta = computed(() => c.value && c.value.situacao !== 'PAGA')
const baixaAberta = ref(false)
const baixa = ref({ data: '', valor: '', observacao: '' })
const erro = ref<string | null>(null)
watch(
  () => props.id,
  () => {
    baixaAberta.value = false
    erro.value = null
  },
)
function abrirBaixa() {
  const x = c.value!
  baixa.value = {
    data: new Date().toISOString().slice(0, 10),
    valor: x.valorTotal == null ? '' : String(x.valorTotal).replace('.', ','),
    observacao: '',
  }
  erro.value = null
  mutacao.reset()
  baixaAberta.value = true
}
const mutacao = useMutation({
  mutationFn: (valor: number) =>
    registrarBaixaManual(http, c.value!, {
      data: baixa.value.data,
      valor,
      observacao: baixa.value.observacao.trim(),
    }),
  onSuccess: (d) => {
    cliente.setQueryData(chavesCobrancasGdash.detalhe(d.cobranca.id), d)
    void cliente.invalidateQueries({ queryKey: chavesCobrancasGdash.todas })
    baixaAberta.value = false
    avisar('Baixa manual registrada', 'A cobrança do GDASH ficou paga.', undefined, 'info')
  },
})
function confirmar() {
  const valor = Number(baixa.value.valor.trim().replace(/\./g, '').replace(',', '.'))
  if (!baixa.value.data) {
    erro.value = 'Informe a data do pagamento.'
  } else if (!Number.isFinite(valor) || valor <= 0) {
    erro.value = 'Informe o valor recebido.'
  } else if (baixa.value.observacao.trim().length < 3) {
    erro.value = 'Descreva como o pagamento foi confirmado (mínimo de 3 caracteres).'
  } else {
    erro.value = null
    mutacao.mutate(valor)
  }
}
</script>

<template>
  <ModalPainel
    :aberto="id !== null"
    titulo="Cobrança do GDASH"
    subtitulo="Histórico importado, somente leitura. Não vai à Solução 360 e não gera comissão."
    :largura="620"
    @fechar="emit('fechar')"
  >
    <p v-if="detalhe.isPending.value" role="status">Carregando…</p>
    <AlertaMensagem v-else-if="detalhe.isError.value" tipo="erro">{{
      describeApiError(detalhe.error.value)
    }}</AlertaMensagem>
    <div v-else-if="c" class="conteudo">
      <div class="topo">
        <SeloEstado
          :tom="TOM_SITUACAO_GDASH[c.situacao]"
          :rotulo="ROTULOS_SITUACAO_GDASH[c.situacao]"
        />
        <a v-if="c.url" :href="c.url" target="_blank" rel="noopener noreferrer">Abrir no GDASH</a>
      </div>
      <AlertaMensagem v-if="c.baixaManual" tipo="info">
        Baixa manual em {{ dataGdash(c.baixaManual.data) }}, {{ moeda(c.baixaManual.valor) }}
        <template v-if="c.baixaManual.autor"> por {{ c.baixaManual.autor.nome }}</template
        >:
        {{ c.baixaManual.observacao }}
      </AlertaMensagem>
      <ListaDados :itens :largura="200" />

      <section v-if="baixaAberta" class="baixa" aria-label="Baixa manual">
        <CampoEntrada v-model="baixa.data" tipo="date" rotulo="Data do pagamento" obrigatorio />
        <CampoEntrada v-model="baixa.valor" rotulo="Valor recebido (R$)" obrigatorio />
        <CampoEntrada
          v-model="baixa.observacao"
          rotulo="Como o pagamento foi confirmado"
          :linhas="3"
          :maximo="300"
          obrigatorio
        />
        <AlertaMensagem v-if="erro" tipo="erro">{{ erro }}</AlertaMensagem>
        <AlertaMensagem v-else-if="mutacao.isError.value" tipo="erro">{{
          describeApiError(mutacao.error.value)
        }}</AlertaMensagem>
      </section>

      <section v-if="detalhe.data.value?.eventos.length" class="eventos" aria-label="Trilha">
        <h3>Trilha</h3>
        <ol>
          <li v-for="(e, i) in detalhe.data.value.eventos" :key="i">
            <strong>{{ rotuloEventoGdash(e.tipo) }}</strong>
            <span>
              {{ new Date(e.ocorridoEm).toLocaleString('pt-BR') }} · {{ e.autor?.nome ?? 'sistema'
              }}<template v-if="e.detalhe"> · {{ e.detalhe }}</template>
            </span>
          </li>
        </ol>
      </section>
    </div>
    <template #rodape>
      <template v-if="baixaAberta">
        <BotaoAcao @click="baixaAberta = false">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :desabilitado="mutacao.isPending.value" @click="confirmar">
          Registrar baixa
        </BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao @click="emit('fechar')">Fechar</BotaoAcao>
        <BotaoAcao v-if="aberta && podeBaixar" variante="primario" @click="abrirBaixa">
          Baixa manual
        </BotaoAcao>
      </template>
    </template>
  </ModalPainel>
</template>

<style scoped>
.conteudo {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.topo {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}
.baixa {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-top: 8px;
  border-top: 1px solid var(--cor-borda);
}
.eventos h3 {
  margin: 0 0 8px;
  font-size: 14px;
}
.eventos ol {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
}
.eventos li span {
  display: block;
  color: var(--cor-texto-2);
}
</style>
