<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import TrilhaNavegacao from '@/shared/components/TrilhaNavegacao.vue'
import { avisar } from '@/shared/components/use-avisos'

import {
  buscarUcs,
  chavesFaturas,
  ligarUcArquivo,
  obterLote,
  type ArquivoLote,
} from './faturas-api'

/**
 * Lote de faturas com o estado de cada arquivo (decisão provisória de 06/12/2026). Os importados abrem
 * a conferência; os de UC não localizada podem ser ligados a uma UC cadastrada ou localizados de novo
 * pelo número lido (depois de cadastrar a UC). Nenhuma UC é cadastrada aqui.
 */
const route = useRoute()
const http = useHttpClient()
const queryClient = useQueryClient()
const id = computed(() => Number(route.params.id))
const consulta = useQuery({
  queryKey: computed(() => chavesFaturas.lote(id.value)),
  queryFn: () => obterLote(http, id.value),
})

const SITUACAO: Record<ArquivoLote['situacao'], string> = {
  IMPORTADO: 'Importado · aguardando conferência',
  REPETIDO: 'Já em conferência',
  JA_REGISTRADO: 'Já registrado como fatura',
  UC_NAO_LOCALIZADA: 'UC não localizada',
  FALHA: 'Falha na leitura',
}

const aberto = ref<number | null>(null)
const busca = ref('')
const escolhida = ref('')
const ucs = useQuery({
  queryKey: computed(() => ['faturas', 'ucs', busca.value.trim()]),
  queryFn: () => buscarUcs(http, busca.value),
  enabled: computed(() => aberto.value !== null && busca.value.trim().length >= 2),
})
function abrir(a: ArquivoLote) {
  aberto.value = aberto.value === a.id ? null : a.id
  busca.value = ''
  escolhida.value = ''
  ligar.reset()
}
const ligar = useMutation({
  mutationFn: (dados: { arquivo: ArquivoLote; ucId?: number }) =>
    ligarUcArquivo(http, id.value, dados.arquivo.id, dados.arquivo.versao, dados.ucId),
  onSuccess: (lote) => {
    queryClient.setQueryData(chavesFaturas.lote(id.value), lote)
    void queryClient.invalidateQueries({ queryKey: chavesFaturas.todas })
    aberto.value = null
    avisar('Arquivo importado', 'Segue para a conferência.')
  },
})
</script>

<template>
  <main class="pagina-lote">
    <TrilhaNavegacao
      separador="›"
      :itens="[
        { rotulo: 'Financeiro', para: { name: 'faturas' } },
        { rotulo: 'Faturas', para: { name: 'faturas' } },
        { rotulo: `Lote ${id}` },
      ]"
    />
    <h1>Importação em lote</h1>
    <p v-if="consulta.isPending.value" role="status">Carregando lote…</p>
    <AvisoCaixa v-else-if="consulta.isError.value" tom="erro" suave>
      {{ describeApiError(consulta.error.value) }}
    </AvisoCaixa>
    <section v-else-if="consulta.data.value" class="cartao" aria-label="Arquivos do lote">
      <p class="ajuda">
        Enviado por {{ consulta.data.value.criadoPor.nome }} ·
        {{ consulta.data.value.arquivos.length }} arquivos
      </p>
      <ul class="arquivos">
        <li v-for="a in consulta.data.value.arquivos" :key="a.id" :class="`arquivo--${a.situacao}`">
          <div class="linha">
            <strong>{{ a.nomeArquivo }}</strong>
            <span class="situacao">{{ SITUACAO[a.situacao] }}</span>
            <span class="espaco" />
            <RouterLink
              v-if="a.importacaoId && a.ucId && a.associadoId"
              :to="{
                name: 'fatura-importacao',
                params: { associadoId: a.associadoId, ucId: a.ucId, importacaoId: a.importacaoId },
              }"
            >
              Abrir conferência
            </RouterLink>
            <button
              v-else-if="a.situacao === 'UC_NAO_LOCALIZADA'"
              type="button"
              class="link"
              :aria-expanded="aberto === a.id"
              @click="abrir(a)"
            >
              Vincular à UC
            </button>
          </div>
          <p v-if="a.mensagem" class="ajuda">{{ a.mensagem }}</p>
          <p v-if="a.ucDocumento" class="ajuda">UC no arquivo: {{ a.ucDocumento }}</p>
          <div v-if="aberto === a.id" class="vincular">
            <CampoEntrada
              v-model="busca"
              rotulo="Buscar UC cadastrada"
              placeholder="Número, titular ou CPF/CNPJ"
              :maximo="100"
            />
            <label>
              <span class="visualmente-oculto">UC encontrada</span>
              <select v-model="escolhida">
                <option value="" disabled>Escolha a UC…</option>
                <option v-for="u in ucs.data.value ?? []" :key="u.id" :value="String(u.id)">
                  {{ u.numero }} · {{ u.associadoNome }}
                </option>
              </select>
            </label>
            <BotaoAcao
              variante="primario"
              :desabilitado="!escolhida || ligar.isPending.value"
              @click="ligar.mutate({ arquivo: a, ucId: Number(escolhida) })"
            >
              Vincular
            </BotaoAcao>
            <BotaoAcao
              v-if="a.ucDocumento"
              :desabilitado="ligar.isPending.value"
              @click="ligar.mutate({ arquivo: a })"
            >
              Localizar de novo
            </BotaoAcao>
            <AvisoCaixa v-if="ligar.isError.value" tom="erro" suave>
              {{ describeApiError(ligar.error.value) }}
            </AvisoCaixa>
          </div>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.pagina-lote {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 32px 18px;
}

h1 {
  margin: 0;
  font-size: 22px;
}

.cartao {
  padding: 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
}

.arquivos {
  margin: 0;
  padding: 0;
  list-style: none;
}

.arquivos li {
  padding: 10px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.linha,
.vincular {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.vincular {
  align-items: flex-end;
  margin-top: 8px;
}

.situacao,
.ajuda {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.ajuda {
  margin: 4px 0 0;
}

.espaco {
  flex: 1 0 0;
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font-weight: 600;
  cursor: pointer;
}
</style>
