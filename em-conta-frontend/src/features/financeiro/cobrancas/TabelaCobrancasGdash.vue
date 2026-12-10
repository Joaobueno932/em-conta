<script setup lang="ts">
import SeloEstado from '@/shared/components/SeloEstado.vue'

import {
  competenciaGdash,
  dataGdash,
  moeda,
  ROTULOS_SITUACAO_GDASH,
  TOM_SITUACAO_GDASH,
  type CobrancaGdash,
} from './cobrancas-gdash-api'

/**
 * Tabela das cobranças históricas do GDASH, usada no Financeiro e na aba Cobranças do associado. Somente
 * leitura: a linha abre o detalhe (com a baixa manual, se for o caso).
 */
defineProps<{
  itens: CobrancaGdash[]
  carregando?: boolean
  /** Na aba do associado o nome do associado é redundante. */
  semAssociado?: boolean
}>()
defineEmits<{ abrir: [cobranca: CobrancaGdash] }>()
</script>

<template>
  <div class="tabela-rolavel">
    <table class="tabela-gdash">
      <thead>
        <tr>
          <th scope="col">Id no GDASH</th>
          <th v-if="!semAssociado" scope="col">Associado</th>
          <th scope="col">Competência</th>
          <th scope="col">Vencimento</th>
          <th scope="col">Pagamento</th>
          <th scope="col">Valor</th>
          <th scope="col">Pago</th>
          <th scope="col">Situação</th>
        </tr>
      </thead>
      <tbody v-if="carregando" aria-hidden="true">
        <tr v-for="n in 5" :key="n" class="esqueleto-linha">
          <td :colspan="semAssociado ? 7 : 8"><span /></td>
        </tr>
      </tbody>
      <tbody v-else>
        <tr
          v-for="c in itens"
          :key="c.id"
          tabindex="0"
          @click="$emit('abrir', c)"
          @keydown.enter="$emit('abrir', c)"
        >
          <td class="codigo">{{ c.gdashId }}</td>
          <td v-if="!semAssociado">
            <span class="associado">
              <strong>{{ c.associadoNome }}</strong>
              <span>UC {{ c.ucNumero ?? '—' }}</span>
            </span>
          </td>
          <td>{{ competenciaGdash(c.competencia) }}</td>
          <td>{{ dataGdash(c.vencimento) }}</td>
          <td>
            {{ c.baixaManual ? dataGdash(c.baixaManual.data) : dataGdash(c.pagamento) }}
            <small v-if="c.baixaManual" class="baixa">baixa manual</small>
          </td>
          <td class="medio">{{ moeda(c.valorTotal) }}</td>
          <td>{{ moeda(c.baixaManual ? c.baixaManual.valor : c.valorPago) }}</td>
          <td>
            <SeloEstado
              :tom="TOM_SITUACAO_GDASH[c.situacao]"
              :rotulo="ROTULOS_SITUACAO_GDASH[c.situacao]"
            />
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.tabela-rolavel {
  overflow-x: auto;
}
.tabela-gdash {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.tabela-gdash th {
  text-align: left;
  font-weight: 500;
  color: var(--cor-texto-2);
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  white-space: nowrap;
}
.tabela-gdash td {
  padding: 10px 12px;
  border-bottom: 1px solid var(--cor-borda);
  vertical-align: middle;
}
.tabela-gdash tbody tr {
  cursor: pointer;
}
.tabela-gdash tbody tr:hover,
.tabela-gdash tbody tr:focus-visible {
  background: var(--cor-superficie-2);
}
.codigo {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.associado {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.associado span,
.baixa {
  color: var(--cor-texto-2);
  font-size: 12px;
}
.baixa {
  display: block;
}
.medio {
  font-weight: 500;
}
.esqueleto-linha span {
  display: block;
  height: 12px;
  border-radius: 4px;
  background: var(--cor-superficie-2);
}
</style>
