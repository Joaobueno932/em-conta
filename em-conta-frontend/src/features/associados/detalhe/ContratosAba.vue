<script setup lang="ts">
import { RouterLink, useRouter } from 'vue-router'

import SeloEstado from '@/shared/components/SeloEstado.vue'
import arquivo20 from '@/shared/assets/figma/arquivo-20-texto2.svg'
import reticencias20 from '@/shared/assets/figma/reticencias-20-texto2.svg'
import setaAbaixo14 from '@/shared/assets/figma/seta-abaixo-14-texto2.svg'

import type { Associado } from '../associados-api'
import type { ContratoResumo } from '../contratos/contratos.mock'
import { SELO_ASSINATURA } from '../contratos/situacao'
import { dataCurta } from '../simulacao.mock'

/**
 * Aba Contratos do associado (AD-03, lida pelo MCP figma): cartão "Contratos do associado" com o
 * título de 18 px, a contagem de documentos e "Ver em Contratos", e a tabela de contratos de CT-01
 * (cabeçalho de 13 px, linhas de 12 px de respiro e 14 px de texto). Os contratos são os do módulo
 * Contratos (contratos.mock.ts), filtrados pelo nome do associado; a linha abre o contrato.
 */
const props = defineProps<{ associado: Associado; contratos: ContratoResumo[] }>()
const router = useRouter()

function abrir(id: number) {
  void router.push({ name: 'contrato', params: { id } })
}
</script>

<template>
  <section class="cartao-aba" aria-labelledby="titulo-contratos">
    <div class="titulo">
      <h2 id="titulo-contratos">Contratos do associado</h2>
      <span class="complemento">
        {{ contratos.length }} {{ contratos.length === 1 ? 'documento' : 'documentos' }}
      </span>
      <span class="espaco" />
      <RouterLink :to="{ name: 'contratos', query: { busca: props.associado.nome } }" class="link">
        Ver em Contratos
      </RouterLink>
    </div>

    <table v-if="contratos.length" class="tabela">
      <colgroup>
        <col style="width: 272px" />
        <col style="width: 240px" />
        <col style="width: 230px" />
        <col style="width: 110px" />
        <col style="width: 140px" />
        <col style="width: 150px" />
        <col />
      </colgroup>
      <thead>
        <tr>
          <th scope="col">Documento</th>
          <th scope="col">Associado</th>
          <th scope="col">Situação da assinatura</th>
          <th scope="col">Signatários</th>
          <th scope="col">
            <span class="ordenar">Criado em <img :src="setaAbaixo14" alt="" /></span>
          </th>
          <th scope="col">
            <span class="ordenar">Concluído em <img :src="setaAbaixo14" alt="" /></span>
          </th>
          <th scope="col" class="col-acoes">Ações</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="c in contratos" :key="c.id" @click="abrir(c.id)">
          <td>
            <span class="documento">
              <img :src="arquivo20" alt="" />
              <RouterLink :to="{ name: 'contrato', params: { id: c.id } }" @click.stop>
                {{ c.documento }}
              </RouterLink>
            </span>
          </td>
          <td class="cortado">{{ c.associado }}</td>
          <td>
            <SeloEstado
              :rotulo="SELO_ASSINATURA[c.situacao].rotulo"
              :tom="SELO_ASSINATURA[c.situacao].tom"
              :icone="SELO_ASSINATURA[c.situacao].icone"
            />
          </td>
          <td>{{ c.assinaturas }} / {{ c.signatarios }}</td>
          <td>{{ dataCurta(c.criadoEm) }}</td>
          <td>{{ c.concluidoEm ? dataCurta(c.concluidoEm) : '—' }}</td>
          <td class="col-acoes">
            <RouterLink
              :to="{ name: 'contrato', params: { id: c.id } }"
              class="acoes"
              :aria-label="`Ações de ${c.documento}`"
              @click.stop
            >
              <img :src="reticencias20" alt="" />
            </RouterLink>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="vazio">Nenhum contrato gerado para este associado.</p>
  </section>
</template>

<style scoped>
/* Card — Contratos do associado (AD-03): 18 / 16 / 20 px de respiro, 16 px entre os blocos. */
.cartao-aba {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px 20px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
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
  font-size: 18px;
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

.link {
  color: var(--cor-destaque);
  font-size: 14px;
  font-weight: 500;
  text-underline-position: from-font;
}

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  table-layout: fixed;
  font-size: 14px;
  line-height: normal;
}

th {
  padding: 11px 0;
  background: var(--cor-superficie-2);
  color: var(--cor-texto);
  font-size: 13px;
  font-weight: 500;
  text-align: left;
  white-space: nowrap;
}

th:first-child {
  padding-left: 12px;
  border-radius: 6px 0 0 6px;
}

th:last-child {
  padding-right: 12px;
  border-radius: 0 6px 6px 0;
}

.ordenar {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}

.ordenar img,
.documento img,
.acoes img {
  display: block;
  flex-shrink: 0;
}

td {
  padding: 12px 0;
  white-space: nowrap;
  vertical-align: middle;
}

tbody tr:not(:last-child) td {
  border-bottom: 1px solid var(--cor-borda);
}

td:first-child {
  padding-left: 12px;
}

td:last-child {
  padding-right: 16px;
}

tbody tr {
  cursor: pointer;
}

tbody tr:hover td {
  background: var(--cor-fundo);
}

.documento {
  display: flex;
  gap: 12px;
  align-items: center;
}

.documento a {
  color: inherit;
  font-weight: 400;
  text-decoration: none;
}

.cortado {
  overflow: hidden;
  text-overflow: ellipsis;
}

.col-acoes {
  text-align: right;
}

.acoes {
  display: inline-flex;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}
</style>
