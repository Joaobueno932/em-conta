<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { formatarDataHora } from '@/features/associados/associados-api'
import { chavesCadastro, listarEquipe } from '@/features/associados/cadastro/cadastro-api'
import { moeda } from '@/features/financeiro/cobrancas/cobrancas-gdash-api'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import PaginacaoLista from '@/shared/components/PaginacaoLista.vue'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  chavesRevisao,
  listarRevisao,
  periodoDoMes,
  ROTULO_TIPO_REVISAO,
  TAMANHO_REVISAO,
  urlExportacaoRevisao,
  type FiltroRevisao,
} from './revisao-financeira-api'

/**
 * Revisão financeira (auditoria:consultar-financeiro, só o administrador; decisão de 10/12/2026): cancelamentos
 * de cobrança, mudanças de vencimento e baixas manuais do GDASH feitos por pessoas, com autor, data, valor e
 * motivo. Filtra por período, usuário e tipo e exporta o filtro em CSV. Somente leitura.
 */
const http = useHttpClient()
const filtro = ref<FiltroRevisao>({ ...periodoDoMes(), usuario: '', tipo: '', pagina: 0 })
watch(
  () => [filtro.value.de, filtro.value.ate, filtro.value.usuario, filtro.value.tipo],
  () => (filtro.value.pagina = 0),
)
const periodoValido = computed(
  () => !!filtro.value.de && !!filtro.value.ate && filtro.value.de <= filtro.value.ate,
)
const revisao = useQuery({
  queryKey: computed(() => chavesRevisao.lista({ ...filtro.value })),
  queryFn: () => listarRevisao(http, filtro.value),
  enabled: periodoValido,
  placeholderData: keepPreviousData,
})
const registros = computed(() => revisao.data.value?.itens ?? [])
const equipe = useQuery({ queryKey: chavesCadastro.equipe, queryFn: () => listarEquipe(http) })

function exportar() {
  window.location.assign(urlExportacaoRevisao(filtro.value))
}
</script>

<template>
  <div class="secao-config">
    <CartaoConfiguracao
      titulo="Revisão financeira"
      subtitulo="Cancelamentos, mudanças de vencimento e baixas manuais do GDASH · somente leitura"
    >
      <div class="filtros">
        <div class="campo">
          <label for="rf-de">De</label>
          <input id="rf-de" v-model="filtro.de" type="date" />
        </div>
        <div class="campo">
          <label for="rf-ate">Até</label>
          <input id="rf-ate" v-model="filtro.ate" type="date" />
        </div>
        <div class="campo">
          <label for="rf-usuario">Usuário</label>
          <select id="rf-usuario" v-model="filtro.usuario">
            <option value="">Todos</option>
            <option v-for="m in equipe.data.value ?? []" :key="m.id" :value="String(m.id)">
              {{ m.nome }}
            </option>
          </select>
        </div>
        <div class="campo">
          <label for="rf-tipo">Tipo</label>
          <select id="rf-tipo" v-model="filtro.tipo">
            <option value="">Todos</option>
            <option v-for="(rotulo, valor) in ROTULO_TIPO_REVISAO" :key="valor" :value="valor">
              {{ rotulo }}
            </option>
          </select>
        </div>
        <button type="button" class="exportar" :disabled="!periodoValido" @click="exportar">
          Exportar CSV
        </button>
      </div>
      <AvisoCaixa v-if="!periodoValido" tom="alerta" suave>
        Informe um período válido (a data final não pode ser anterior à inicial).
      </AvisoCaixa>
      <AvisoCaixa v-else-if="revisao.isError.value" tom="erro" suave>
        {{ describeApiError(revisao.error.value) }}
      </AvisoCaixa>
      <p v-else-if="revisao.isPending.value" role="status">Carregando…</p>
      <table v-else class="tabela-config">
        <thead>
          <tr>
            <th scope="col">Data e hora</th>
            <th scope="col">Usuário</th>
            <th scope="col">Ação</th>
            <th scope="col">Associado</th>
            <th scope="col">Cobrança</th>
            <th scope="col" class="numero">Valor</th>
            <th scope="col">Motivo</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in registros" :key="`${r.tipo}-${r.referencia}-${r.ocorridoEm}`">
            <td>{{ formatarDataHora(r.ocorridoEm) }}</td>
            <td>{{ r.autor.nome }}</td>
            <td class="acao">{{ ROTULO_TIPO_REVISAO[r.tipo] }}</td>
            <td>{{ r.associadoNome }}</td>
            <td>{{ r.referencia }}</td>
            <td class="numero">{{ moeda(r.valor) }}</td>
            <td>{{ r.motivo ?? '—' }}</td>
          </tr>
          <tr v-if="!registros.length">
            <td colspan="7" class="vazio">Nenhuma ação no período.</td>
          </tr>
        </tbody>
      </table>
      <PaginacaoLista
        v-if="(revisao.data.value?.totalPaginas ?? 0) > 1"
        :pagina="filtro.pagina"
        :total-paginas="revisao.data.value!.totalPaginas"
        :total-itens="revisao.data.value!.totalItens"
        :itens-na-pagina="registros.length"
        :tamanho="TAMANHO_REVISAO"
        rotulo="registros"
        @ir="filtro.pagina = $event"
      />
    </CartaoConfiguracao>
    <AvisoConfiguracao tom="info">
      A mudança de vencimento não pede motivo: a coluna mostra a data anterior e a nova.
    </AvisoConfiguracao>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.filtros {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
  margin-bottom: 12px;
}

.filtros .campo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.filtros input,
.filtros select {
  padding: 8px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  font: inherit;
  font-size: 13px;
}

.exportar {
  margin-left: auto;
  padding: 8px 14px;
  border: 1px solid var(--cor-destaque);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.exportar:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.tabela-config {
  width: 100%;
  border-collapse: collapse;
}

.tabela-config thead th {
  padding: 10px 14px;
  background: var(--cor-superficie-2);
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
  text-align: left;
}

.tabela-config td {
  padding: 12px 14px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.tabela-config .numero {
  text-align: right;
  white-space: nowrap;
}

.tabela-config td.acao {
  font-weight: 500;
}

.vazio {
  color: var(--cor-texto-2);
  text-align: center;
}
</style>
