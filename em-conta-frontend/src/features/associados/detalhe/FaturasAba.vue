<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoIndicadorFiltro from '@/shared/components/CartaoIndicadorFiltro.vue'
import { avisar } from '@/shared/components/use-avisos'
import alerta26 from '@/shared/assets/figma/alerta-26-destaque.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-destaque.svg'
import baixarApagado18 from '@/shared/assets/figma/baixar-18-texto3.svg'
import faturaCheck26 from '@/shared/assets/figma/fatura-check-26-destaque.svg'
import faturaX26 from '@/shared/assets/figma/documento-x-26-destaque.svg'
import pessoa26 from '@/shared/assets/figma/pessoa-26-destaque.svg'
import pontoAlerta from '@/shared/assets/figma/ponto-8-alerta-forte.svg'
import pontoProcessada from '@/shared/assets/figma/ponto-8-destaque.svg'
import robo19 from '@/shared/assets/figma/robo-19-texto.svg'
import solar26 from '@/shared/assets/figma/solar-26-destaque.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'

import type { Associado } from '../associados-api'
import { faturasDoAssociado } from './financeiro-demo.mock'

/**
 * Aba Faturas do associado (AD-08, lida pelo MCP figma): os cinco indicadores de captura do mês
 * (círculo de 56 px, rótulo de 14 px, número de 28 px e o mês em 12 px) e o cartão "Faturas da
 * concessionária" com a tabela por UC (cabeçalho cinza de 12 px, linhas de 9 × 10 px e texto de
 * 13 px), as ações de captura e importação e o link para Financeiro › Faturas. Dados
 * demonstrativos (financeiro-demo.mock.ts).
 */
const props = defineProps<{ associado: Associado }>()
defineEmits<{ captura: [] }>()

const faturas = computed(() => faturasDoAssociado(props.associado.nome))
const processadas = computed(() => faturas.value.filter((f) => f.processada).length)
const indicadores = computed(() => [
  { rotulo: 'Não capturadas', valor: faturas.value.length - processadas.value, icone: faturaX26 },
  { rotulo: 'Processadas', valor: processadas.value, icone: faturaCheck26 },
  { rotulo: 'Com erro', valor: 0, icone: alerta26 },
  { rotulo: 'Aguardando geradora', valor: 0, icone: solar26 },
  { rotulo: 'Aguardando cliente', valor: 0, icone: pessoa26 },
])
const referencia = computed(() => faturas.value[0]?.referencia)

function baixar(uc: string) {
  avisar('Download iniciado', `Fatura de ${uc} (arquivo demonstrativo).`, undefined, 'info')
}
</script>

<template>
  <div class="aba-faturas">
    <ul class="indicadores" aria-label="Captura de faturas do mês">
      <li v-for="i in indicadores" :key="i.rotulo">
        <CartaoIndicadorFiltro
          :rotulo="i.rotulo"
          :valor="i.valor"
          :icone="i.icone"
          tom="destaque"
          :selecionado="false"
          detalhe="outubro/2026"
          circular
        />
      </li>
    </ul>

    <section class="cartao-aba" aria-labelledby="titulo-faturas">
      <div class="titulo">
        <h2 id="titulo-faturas">Faturas da concessionária</h2>
        <span v-if="referencia" class="complemento">
          Referência {{ referencia }} · {{ faturas.length }} UCs com faturamento
        </span>
        <span class="espaco" />
        <BotaoAcao :icone="robo19" @click="$emit('captura')"
          >Configurar captura automática</BotaoAcao
        >
        <BotaoAcao variante="primario" :icone="upload19" :para="{ name: 'faturas' }">
          Importar em Financeiro › Faturas
        </BotaoAcao>
      </div>

      <table v-if="faturas.length" class="tabela">
        <colgroup>
          <col style="width: 210px" />
          <col style="width: 110px" />
          <col style="width: 140px" />
          <col style="width: 110px" />
          <col style="width: 120px" />
          <col style="width: 140px" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col">UC</th>
            <th scope="col">Mês ref.</th>
            <th scope="col">Instalação</th>
            <th scope="col">Economia</th>
            <th scope="col">Valor da conta</th>
            <th scope="col">Geradora</th>
            <th scope="col">Status</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="f in faturas" :key="f.instalacao">
            <td class="forte">{{ f.uc }}</td>
            <td>{{ f.referencia }}</td>
            <td>{{ f.instalacao }}</td>
            <td>{{ f.economia || '—' }}</td>
            <td>{{ f.valor || '—' }}</td>
            <td>{{ f.geradora }}</td>
            <td>
              <span class="situacao">
                <img :src="f.processada ? pontoProcessada : pontoAlerta" alt="" />
                {{ f.processada ? 'Processada' : 'Não capturada' }}
                <button
                  v-if="f.processada"
                  type="button"
                  class="baixar"
                  :aria-label="`Baixar fatura de ${f.uc}`"
                  @click="baixar(f.uc)"
                >
                  <img :src="baixar18" alt="" />
                </button>
                <img v-else :src="baixarApagado18" alt="" class="baixar-apagado" />
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="vazio">Nenhuma fatura da concessionária capturada para este associado.</p>

      <RouterLink :to="{ name: 'faturas' }" class="ver-todas">
        Ver todas em Financeiro › Faturas →
      </RouterLink>
    </section>
  </div>
</template>

<style scoped>
/* Conteúdo — Faturas (AD-08): indicadores a 12 px e 16 px até o cartão. */
.aba-faturas {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.indicadores {
  display: flex;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.indicadores li {
  display: flex;
  flex: 1 0 0;
  min-width: 0;
}

.indicadores li > * {
  flex: 1 0 0;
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
  border-bottom: 1px solid var(--cor-borda);
  color: var(--cor-texto);
  white-space: nowrap;
}

.forte {
  font-weight: 500;
}

.situacao {
  display: flex;
  gap: 6px;
  align-items: center;
}

.situacao img {
  display: block;
}

.baixar {
  display: flex;
  margin-left: 1px;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.baixar-apagado {
  margin-left: 1px;
}

.vazio {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.ver-todas {
  align-self: flex-start;
  color: var(--cor-destaque-forte);
  font-size: 13px;
  font-weight: 600;
  line-height: normal;
  text-underline-position: from-font;
}
</style>
