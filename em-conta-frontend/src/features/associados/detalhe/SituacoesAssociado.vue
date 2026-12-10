<script setup lang="ts">
import { computed } from 'vue'

import SeloEstado from '@/shared/components/SeloEstado.vue'
import alerta15 from '@/shared/assets/figma/alerta-15-alerta.svg'
import assinatura15 from '@/shared/assets/figma/assinatura-15-alerta.svg'
import checkCirculo15 from '@/shared/assets/figma/check-circulo-15-destaque-forte.svg'
import pontoAtivo from '@/shared/assets/figma/ponto-9-destaque.svg'
import pontoAguardando from '@/shared/assets/figma/ponto-9-info.svg'

import { formatarData, ROTULO_SITUACAO_ASSOCIADO, type DadosComerciais } from '../associados-api'
import { ROTULO_SITUACAO, type ComplementoAssociado } from './associado-demo.mock'

/**
 * "Situações (independentes)" do cabeçalho do associado (AD-01, AD-20, lidas pelo MCP figma):
 * quatro cartões de 12 × 16 px de respiro, raio de 12 px, rótulo de 12 px Medium em cinza, o valor
 * e a explicação de 12 px. Situação do cliente com o ponto de 9 px (verde Ativo, azul Aguardando
 * ativação), situação contratual com o selo de assinatura, a contagem de UCs e as pendências com o
 * alerta âmbar (ou "0 · Nenhuma pendência."). A quantidade de UCs vem da API.
 */
const props = defineProps<{
  complemento: ComplementoAssociado
  quantidadeUcs: number
  /** Situação real da API (ciclo do associado); sem ela, a do complemento demonstrativo. */
  comercial?: DadosComerciais
}>()

const situacaoReal = computed(() => {
  const c = props.comercial
  if (!c) return null
  const marcas = [
    c.descadastrar ? 'Descadastrar' : '',
    c.negativacao.length ? 'Negativado' : '',
    c.gdash ? 'Importado do GDASH' : '',
  ].filter(Boolean)
  return {
    ativo: c.situacao === 'ATIVO',
    rotulo: ROTULO_SITUACAO_ASSOCIADO[c.situacao],
    detalhe: [c.situacaoDesde ? `Desde ${formatarData(c.situacaoDesde)}` : '', ...marcas]
      .filter(Boolean)
      .join(' · '),
  }
})

const pendentes = computed(() => props.complemento.pendencias.filter((p) => !p.concluida).length)
const ucs = computed(() => `${props.quantidadeUcs} ${props.quantidadeUcs === 1 ? 'UC' : 'UCs'}`)
const SELOS = {
  ASSINADO: { rotulo: 'Assinado', tom: 'destaque', icone: checkCirculo15 },
  PARCIAL: { rotulo: 'Assinatura parcial', tom: 'alerta', icone: assinatura15 },
  AGUARDANDO: { rotulo: 'Aguardando assinatura', tom: 'alerta', icone: assinatura15 },
} as const
const selo = computed(() =>
  props.complemento.contratual ? SELOS[props.complemento.contratual] : null,
)
</script>

<template>
  <ul class="situacoes" aria-label="Situações do associado">
    <li>
      <span class="rotulo">Situação do cliente</span>
      <template v-if="situacaoReal">
        <span class="situacao-cliente">
          <img :src="situacaoReal.ativo ? pontoAtivo : pontoAguardando" alt="" />
          {{ situacaoReal.rotulo }}
        </span>
        <span v-if="situacaoReal.detalhe" class="detalhe">{{ situacaoReal.detalhe }}</span>
      </template>
      <span v-else-if="complemento.situacao" class="situacao-cliente">
        <img :src="complemento.situacao === 'ATIVO' ? pontoAtivo : pontoAguardando" alt="" />
        {{ ROTULO_SITUACAO[complemento.situacao] }}
      </span>
      <span v-else class="valor">—</span>
      <span v-if="!situacaoReal && complemento.situacaoDetalhe" class="detalhe">
        {{ complemento.situacaoDetalhe }}
      </span>
    </li>
    <li>
      <span class="rotulo">Situação contratual</span>
      <SeloEstado v-if="selo" :rotulo="selo.rotulo" :tom="selo.tom" :icone="selo.icone" />
      <span v-else class="valor">—</span>
      <span v-if="complemento.contratualDetalhe" class="detalhe">
        {{ complemento.contratualDetalhe }}
      </span>
    </li>
    <li>
      <span class="rotulo">Unidades consumidoras</span>
      <span class="valor">{{ ucs }}</span>
      <span v-if="complemento.ucsDetalhe" class="detalhe">{{ complemento.ucsDetalhe }}</span>
    </li>
    <li>
      <span class="rotulo">Pendências cadastrais</span>
      <template v-if="pendentes">
        <span class="pendencia">
          <img :src="alerta15" alt="" />
          {{ pendentes }} {{ pendentes === 1 ? 'documento' : 'documentos' }}
        </span>
        <span class="detalhe">Não alteram a situação do cliente.</span>
      </template>
      <template v-else>
        <span class="valor">0</span>
        <span class="detalhe">Nenhuma pendência.</span>
      </template>
    </li>
  </ul>
</template>

<style scoped>
.situacoes {
  display: flex;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

li {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 6px;
  align-items: flex-start;
  min-width: 0;
  padding: 12px 16px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  line-height: normal;
}

.rotulo {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.valor {
  color: var(--cor-texto);
  font-size: 16px;
  font-weight: 600;
}

.situacao-cliente {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--cor-texto);
  font-size: 14px;
}

.pendencia {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--cor-alerta);
  font-size: 14px;
  font-weight: 500;
}

img {
  display: block;
  flex-shrink: 0;
}

.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
