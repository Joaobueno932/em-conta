<script setup lang="ts">
import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'
import { formatarDataHora } from '@/features/associados/associados-api'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import PaginacaoLista from '@/shared/components/PaginacaoLista.vue'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  chavesConfiguracoes,
  listarAuditoria,
  ROTULO_AREA,
  ROTULO_CAMPO_EMPRESA,
  type AreaAuditoria,
  type RegistroAuditoria,
} from './configuracoes-api'

/**
 * Auditoria (CF-12 e o painel ST-10, lidos pelo MCP figma): alterações de configuração (empresa e
 * parâmetros), somente leitura, paginadas no servidor, com filtro por área e "Ver detalhes" (autor,
 * justificativa e antes/depois). Autor ausente é o sistema (valor inicial da especificação).
 * Separada do Histórico de alterações de Associados.
 */
const http = useHttpClient()
const TAMANHO = 20
const area = ref<AreaAuditoria | ''>('')
const pagina = ref(0)
watch(area, () => (pagina.value = 0))
const auditoria = useQuery({
  queryKey: computed(() => chavesConfiguracoes.auditoria(area.value, pagina.value)),
  queryFn: () =>
    listarAuditoria(http, { area: area.value, pagina: pagina.value, tamanho: TAMANHO }),
  placeholderData: keepPreviousData,
})
const registros = computed(() => auditoria.data.value?.itens ?? [])
const detalhe = ref<RegistroAuditoria | null>(null)

function acao(r: RegistroAuditoria) {
  if (r.acao === 'VALOR_INICIAL') return 'Definiu o valor inicial'
  if (r.area === 'PARAMETROS') return `Alterou ${r.referenciaRotulo?.toLowerCase() ?? 'parâmetro'}`
  return `Alterou ${(ROTULO_CAMPO_EMPRESA[r.campo ?? ''] ?? r.campo ?? 'dado').toLowerCase()}`
}
function registro(r: RegistroAuditoria) {
  return r.area === 'PARAMETROS' ? (r.referenciaRotulo ?? r.referencia) : 'Dados da empresa'
}
</script>

<template>
  <div class="secao-config">
    <CartaoConfiguracao
      titulo="Auditoria"
      subtitulo="Alterações administrativas e de configuração · somente leitura"
    >
      <label class="busca">
        <span class="visualmente-oculto">Área</span>
        <select v-model="area">
          <option value="">Todas as áreas</option>
          <option v-for="(rotulo, valor) in ROTULO_AREA" :key="valor" :value="valor">
            {{ rotulo }}
          </option>
        </select>
      </label>
      <AvisoCaixa v-if="auditoria.isError.value" tom="erro" suave>
        {{ describeApiError(auditoria.error.value) }}
      </AvisoCaixa>
      <p v-else-if="auditoria.isPending.value" role="status">Carregando…</p>
      <table v-else class="tabela-config">
        <thead>
          <tr>
            <th scope="col">Data e hora</th>
            <th scope="col">Usuário ou sistema</th>
            <th scope="col">Área</th>
            <th scope="col">Ação</th>
            <th scope="col">Registro relacionado</th>
            <th scope="col"><span class="visualmente-oculto">Detalhes</span></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in registros" :key="r.id">
            <td>{{ formatarDataHora(r.ocorridoEm) }}</td>
            <td :class="{ sistema: !r.autor }">{{ r.autor?.nome ?? 'Sistema' }}</td>
            <td>{{ ROTULO_AREA[r.area] }}</td>
            <td class="acao">{{ acao(r) }}</td>
            <td>{{ registro(r) }}</td>
            <td>
              <button type="button" class="ver" @click="detalhe = r">Ver detalhes</button>
            </td>
          </tr>
          <tr v-if="!registros.length">
            <td colspan="6" class="vazio">Nenhum registro encontrado.</td>
          </tr>
        </tbody>
      </table>
      <PaginacaoLista
        v-if="(auditoria.data.value?.totalPaginas ?? 0) > 1"
        :pagina="pagina"
        :total-paginas="auditoria.data.value!.totalPaginas"
        :total-itens="auditoria.data.value!.totalItens"
        :itens-na-pagina="registros.length"
        :tamanho="TAMANHO"
        rotulo="registros"
        @ir="pagina = $event"
      />
    </CartaoConfiguracao>
    <AvisoConfiguracao tom="info">
      O histórico de alterações de cada associado continua em Associados › Histórico de alterações.
    </AvisoConfiguracao>

    <JanelaFigma
      :aberta="!!detalhe"
      :titulo="detalhe ? acao(detalhe) : ''"
      :subtitulo="detalhe ? formatarDataHora(detalhe.ocorridoEm) : ''"
      lateral
      :largura-lateral="440"
      @fechar="detalhe = null"
    >
      <dl v-if="detalhe" class="detalhes">
        <div>
          <dt>Autor</dt>
          <dd>{{ detalhe.autor?.nome ?? 'Sistema' }}</dd>
        </div>
        <div>
          <dt>Origem</dt>
          <dd>
            {{
              detalhe.area === 'PARAMETROS'
                ? 'Configurações › Parâmetros do sistema'
                : 'Configurações › Empresa'
            }}
          </dd>
        </div>
        <div>
          <dt>Justificativa</dt>
          <dd>{{ detalhe.justificativa }}</dd>
        </div>
      </dl>
      <div v-if="detalhe?.antes || detalhe?.depois" class="antes-depois">
        <div>
          <span>Antes</span>
          <strong>{{ detalhe.antes ?? '—' }}</strong>
        </div>
        <div>
          <span>Depois</span>
          <strong>{{ detalhe.depois ?? '—' }}</strong>
        </div>
      </div>
      <p class="somente-leitura">Registro somente leitura.</p>
    </JanelaFigma>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.busca {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 420px;
  max-width: 100%;
  margin-bottom: 10px;
  padding: 0 14px 0 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
}

.busca select,
.busca input {
  flex: 1 0 0;
  padding: 10px 0;
  border: none;
  background: none;
  font-size: 14px;
  outline: none;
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

.tabela-config thead th:first-child {
  border-radius: 6px 0 0 6px;
}

.tabela-config thead th:last-child {
  border-radius: 0 6px 6px 0;
}

.tabela-config td {
  padding: 12px 14px;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.tabela-config td.acao {
  font-weight: 500;
}

.tabela-config td.sistema {
  color: var(--cor-info);
}

.ver {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.vazio {
  color: var(--cor-texto-2);
  text-align: center;
}

.detalhes {
  margin: 0;
}

.detalhes div {
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr);
  padding: 14px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.detalhes dt {
  color: var(--cor-texto-2);
}

.detalhes dd {
  margin: 0;
}

.antes-depois {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.antes-depois div {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 12px;
}

.antes-depois strong {
  font-size: 14px;
  font-weight: 500;
  overflow-wrap: anywhere;
}

.somente-leitura {
  margin: 0;
  color: var(--cor-texto-3);
  font-size: 12px;
  text-align: center;
}
</style>
