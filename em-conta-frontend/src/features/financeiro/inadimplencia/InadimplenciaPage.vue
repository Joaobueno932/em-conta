<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useHttpClient } from '@/app/injection'
import AlertaMensagem from '@/shared/components/AlertaMensagem.vue'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import { describeApiError } from '@/shared/api/errors'

import {
  chavesInadimplencia,
  dataTela,
  moeda,
  obterQuadro,
  ordemColuna,
  ROTULO_COLUNA,
} from './inadimplencia-api'
import JanelaCasoInadimplencia from './JanelaCasoInadimplencia.vue'

/**
 * Financeiro — Inadimplência: casos abertos na ordem da régua, com o modal do caso. Versão em lista (etapa 3);
 * o quadro em colunas, os filtros, os totais e a exportação vêm na etapa 4.
 */
const http = useHttpClient()
const quadro = useQuery({
  queryKey: chavesInadimplencia.quadro({}),
  queryFn: () => obterQuadro(http),
})
const cartoes = computed(() =>
  [...(quadro.data.value?.cartoes ?? [])].sort(
    (a, b) => ordemColuna(a.coluna) - ordemColuna(b.coluna) || b.dias - a.dias,
  ),
)
const aberto = ref<number | null>(null)
</script>

<template>
  <main class="pagina-inadimplencia">
    <CabecalhoPagina
      titulo="Inadimplência"
      subtitulo="Um caso por associado com cobrança vencida, na coluna da régua (D+n em dias corridos desde o vencimento mais antigo)."
    />
    <section class="cartao" aria-label="Casos de inadimplência">
      <p v-if="quadro.isPending.value" role="status">Carregando…</p>
      <AlertaMensagem v-else-if="quadro.isError.value" tipo="erro">{{
        describeApiError(quadro.error.value)
      }}</AlertaMensagem>
      <p v-else-if="!cartoes.length">Nenhum caso de inadimplência aberto.</p>
      <table v-else class="tabela">
        <thead>
          <tr>
            <th>Associado</th>
            <th>Coluna</th>
            <th>Vencimento mais antigo</th>
            <th>Total vencido</th>
            <th>Responsável</th>
            <th>Alertas</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="k in cartoes" :key="k.id">
            <td>
              <button type="button" class="link" @click="aberto = k.id">
                {{ k.associadoNome }}
              </button>
            </td>
            <td>{{ ordemColuna(k.coluna) }}. {{ ROTULO_COLUNA[k.coluna] }}</td>
            <td>{{ dataTela(k.vencimentoReferencia) }} (D+{{ k.dias }})</td>
            <td>{{ moeda(k.totalVencido) }}</td>
            <td>{{ k.responsavel?.nome ?? 'Sem responsável' }}</td>
            <td class="selos">
              <SeloEstado v-if="k.atrasadoNaRegua" tom="erro" rotulo="Atrasado na régua" />
              <SeloEstado v-if="k.contatarHoje" tom="alerta" rotulo="Contatar hoje" />
              <SeloEstado v-if="k.promessaVencida" tom="erro" rotulo="Promessa vencida" />
              <SeloEstado v-if="k.acordoEmAtraso" tom="erro" rotulo="Acordo em atraso" />
            </td>
          </tr>
        </tbody>
      </table>
    </section>
    <JanelaCasoInadimplencia :id="aberto" @fechar="aberto = null" />
  </main>
</template>

<style scoped>
.pagina-inadimplencia {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 20px;
}
.cartao {
  padding: 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}
.tabela {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}
.tabela th,
.tabela td {
  padding: 8px;
  border-bottom: 1px solid var(--cor-borda);
  text-align: left;
}
.selos {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.link {
  padding: 0;
  border: 0;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  text-decoration: underline;
  cursor: pointer;
}
</style>
