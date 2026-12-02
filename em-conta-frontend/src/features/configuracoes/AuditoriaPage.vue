<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { normalizar } from '@/features/associados/simulacao.mock'
import busca19 from '@/shared/assets/figma/busca-19-texto2.svg'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import { listarAuditoria, type RegistroAuditoria } from './configuracoes.mock'

/**
 * Auditoria (CF-12 e o painel ST-10, lidos pelo MCP figma): alterações administrativas e de
 * configuração, somente leitura, com busca por usuário, área ou registro e "Ver detalhes" (autor,
 * origem, justificativa e antes/depois). Separada do Histórico de alterações de Associados. Sem
 * endpoint: ilustrativo (configuracoes.mock.ts), recebe as edições feitas nesta visita.
 */
const auditoria = useQuery({ queryKey: ['configuracoes', 'auditoria'], queryFn: listarAuditoria })
const busca = ref('')
const registros = computed(() => {
  const termo = normalizar(busca.value.trim())
  return (auditoria.data.value ?? []).filter(
    (r) =>
      !termo || [r.autor, r.area, r.acao, r.registro].some((c) => normalizar(c).includes(termo)),
  )
})
const detalhe = ref<RegistroAuditoria | null>(null)
</script>

<template>
  <div class="secao-config">
    <CartaoConfiguracao
      titulo="Auditoria"
      subtitulo="Alterações administrativas e de configuração · somente leitura"
    >
      <label class="busca">
        <img :src="busca19" alt="" width="19" height="19" />
        <span class="visualmente-oculto">Buscar na auditoria</span>
        <input v-model="busca" type="search" placeholder="Buscar por usuário, área ou registro…" />
      </label>
      <table class="tabela-config">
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
            <td>{{ r.quando }}</td>
            <td :class="{ sistema: r.sistema }">{{ r.autor }}</td>
            <td>{{ r.area }}</td>
            <td class="acao">{{ r.acao }}</td>
            <td>{{ r.registro }}</td>
            <td>
              <button type="button" class="ver" @click="detalhe = r">Ver detalhes</button>
            </td>
          </tr>
          <tr v-if="!registros.length">
            <td colspan="6" class="vazio">Nenhum registro encontrado.</td>
          </tr>
        </tbody>
      </table>
    </CartaoConfiguracao>
    <AvisoConfiguracao tom="info">
      O histórico de alterações de cada associado continua em Associados › Histórico de alterações.
    </AvisoConfiguracao>

    <JanelaFigma
      :aberta="!!detalhe"
      :titulo="detalhe?.acao ?? ''"
      :subtitulo="detalhe?.quando"
      lateral
      :largura-lateral="440"
      @fechar="detalhe = null"
    >
      <dl v-if="detalhe" class="detalhes">
        <div>
          <dt>Autor</dt>
          <dd>{{ detalhe.autor }}</dd>
        </div>
        <div>
          <dt>Origem</dt>
          <dd>{{ detalhe.origem }}</dd>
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
