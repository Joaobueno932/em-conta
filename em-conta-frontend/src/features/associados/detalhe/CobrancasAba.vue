<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { temPermissao, useSessao } from '@/features/auth/auth-api'
import {
  chavesCobrancasGdash,
  FILTRO_VAZIO_GDASH,
  listarCobrancasGdash,
} from '@/features/financeiro/cobrancas/cobrancas-gdash-api'
import JanelaCobrancaGdash from '@/features/financeiro/cobrancas/JanelaCobrancaGdash.vue'
import TabelaCobrancasGdash from '@/features/financeiro/cobrancas/TabelaCobrancasGdash.vue'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import { avisar } from '@/shared/components/use-avisos'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import mais19 from '@/shared/assets/figma/mais-circulo-19-branco.svg'
import pdf18 from '@/shared/assets/figma/pdf-18-texto2.svg'

import type { Associado } from '../associados-api'
import { avisoAtivacao, cobrancasDoAssociado, type CobrancaAssociado } from './financeiro-demo.mock'

/**
 * Aba Cobranças do associado (AD-09, lida pelo MCP figma): cartão "Cobranças Em Conta" com o
 * subtítulo de 13 px, "Baixar PDFs (.zip)" e "Gerar cobrança" (abre OV-D08), a tabela de 12/13 px
 * com o selo de situação (raio de 12 px) e o PDF de 18 px, e o aviso da regra de ativação.
 * Dados demonstrativos (financeiro-demo.mock.ts).
 */
const props = defineProps<{ associado: Associado }>()
defineEmits<{ gerar: [] }>()

const cobrancas = computed(() => cobrancasDoAssociado(props.associado.nome))

// Histórico importado do GDASH (somente leitura), quando o associado veio de lá.
const http = useHttpClient()
const { data: sessao } = useSessao()
const filtroGdash = computed(() => ({
  ...FILTRO_VAZIO_GDASH,
  associado: String(props.associado.id),
  tamanho: 100,
}))
const gdash = useQuery({
  queryKey: computed(() => chavesCobrancasGdash.lista(filtroGdash.value)),
  queryFn: () => listarCobrancasGdash(http, filtroGdash.value),
  enabled: computed(
    () => !!props.associado.comercial.gdash && temPermissao(sessao.value, 'cobrancas:consultar'),
  ),
})
const gdashAberta = ref<number | null>(null)
const SITUACOES: Record<CobrancaAssociado['situacao'], { rotulo: string; classe: string }> = {
  AGUARDANDO: { rotulo: 'Aguardando pagamento', classe: 'aguardando' },
  PAGA: { rotulo: 'Paga', classe: 'paga' },
  SEM_VALOR: { rotulo: 'Sem valor (não ativa)', classe: 'sem-valor' },
}

function baixarPdf(codigo?: string) {
  avisar(
    'Download iniciado',
    codigo
      ? `PDF da cobrança ${codigo} (arquivo demonstrativo).`
      : 'PDFs das cobranças (.zip demonstrativo).',
    undefined,
    'info',
  )
}
</script>

<template>
  <div class="aba-cobrancas">
    <section class="cartao-aba" aria-labelledby="titulo-cobrancas">
      <div class="titulo">
        <h2 id="titulo-cobrancas">Cobranças Em Conta</h2>
        <span class="complemento">Situação financeira independe da situação do cliente</span>
        <span class="espaco" />
        <BotaoAcao :icone="baixar19" :desabilitado="!cobrancas.length" @click="baixarPdf()">
          Baixar PDFs (.zip)
        </BotaoAcao>
        <BotaoAcao variante="primario" :icone="mais19" @click="$emit('gerar')">
          Gerar cobrança
        </BotaoAcao>
      </div>

      <table v-if="cobrancas.length" class="tabela">
        <colgroup>
          <col style="width: 140px" />
          <col style="width: 100px" />
          <col style="width: 130px" />
          <col style="width: 130px" />
          <col style="width: 130px" />
          <col style="width: 170px" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col">ID</th>
            <th scope="col">Mês ref.</th>
            <th scope="col">Valor</th>
            <th scope="col">Valor pago</th>
            <th scope="col">Vencimento</th>
            <th scope="col">Envio</th>
            <th scope="col">Status</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in cobrancas" :key="c.codigo">
            <td class="forte">{{ c.codigo }}</td>
            <td>{{ c.referencia }}</td>
            <td>{{ c.valor }}</td>
            <td>{{ c.pago || '—' }}</td>
            <td>{{ c.vencimento || '—' }}</td>
            <td>{{ c.envio || '—' }}</td>
            <td>
              <span class="situacao">
                <span class="selo" :class="SITUACOES[c.situacao].classe">
                  {{ SITUACOES[c.situacao].rotulo }}
                </span>
                <button
                  type="button"
                  class="pdf"
                  :aria-label="`PDF da cobrança ${c.codigo}`"
                  @click="baixarPdf(c.codigo)"
                >
                  <img :src="pdf18" alt="" />
                </button>
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="vazio">Nenhuma cobrança Em Conta emitida para este associado.</p>
    </section>

    <section v-if="associado.comercial.gdash" class="cartao-aba" aria-labelledby="titulo-gdash">
      <div class="titulo">
        <h2 id="titulo-gdash">Histórico do GDASH</h2>
        <span class="complemento">Importado, somente leitura · não gera comissão</span>
        <span class="espaco" />
        <RouterLink
          v-if="gdash.data.value?.totalItens"
          :to="{ name: 'cobrancas-gdash', query: { associado: String(associado.id) } }"
          class="ver-todas"
          >Ver no Financeiro</RouterLink
        >
      </div>
      <TabelaCobrancasGdash
        v-if="gdash.isPending.value || gdash.data.value?.itens.length"
        :itens="gdash.data.value?.itens ?? []"
        :carregando="gdash.isPending.value"
        sem-associado
        @abrir="gdashAberta = $event.id"
      />
      <p v-else-if="gdash.isError.value" class="vazio">
        Não foi possível carregar o histórico do GDASH.
      </p>
      <p v-else class="vazio">Nenhuma cobrança do GDASH para este associado.</p>
      <JanelaCobrancaGdash :id="gdashAberta" @fechar="gdashAberta = null" />
    </section>

    <AvisoCaixa tom="info" suave class="aviso">{{ avisoAtivacao(cobrancas) }}</AvisoCaixa>
  </div>
</template>

<style scoped>
/* Conteúdo — Cobranças (AD-09): cartão e aviso a 16 px. */
.aba-cobrancas {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.cartao-aba {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-caixa);
}

.titulo {
  display: flex;
  gap: 10px;
  align-items: center;
  line-height: normal;
}

h2 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 17px;
  font-weight: 600;
  line-height: normal;
}

.complemento {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.espaco {
  flex: 1 0 0;
}

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 13px;
  line-height: normal;
}

th {
  padding: 9px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

th:first-child,
td:first-child {
  padding-left: 10px;
}

th:first-child {
  border-radius: 6px 0 0 6px;
}

th:last-child {
  border-radius: 0 6px 6px 0;
}

td {
  padding: 9px 0;
  color: var(--cor-texto);
  white-space: nowrap;
}

tbody tr:not(:last-child) td {
  border-bottom: 1px solid var(--cor-borda);
}

.forte {
  font-weight: 500;
}

.situacao {
  display: flex;
  gap: 11px;
  align-items: center;
}

.selo {
  padding: 3px 10px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}

.aguardando {
  background: var(--cor-info-suave);
  color: var(--cor-info);
}

.paga {
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
}

.sem-valor {
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
}

.pdf {
  display: flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.ver-todas {
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 500;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

/* O aviso desta aba tem texto de 13 px (o "suave" padrão é de 12). */
.aviso :deep(p) {
  font-size: 13px;
}
</style>
