<script setup lang="ts">
import SeloEstado from '@/shared/components/SeloEstado.vue'

import {
  dataTela,
  moeda,
  ROTULO_CANAL,
  ROTULO_COLUNA,
  ROTULO_MARCA,
  type Cartao,
} from './inadimplencia-api'

/** Conteúdo do cartão do caso no quadro (o mesmo no cartão da coluna e no cartão levantado ao arrastar). */
const props = defineProps<{ k: Cartao }>()

const ultimoContato = () =>
  props.k.ultimoContatoEm
    ? `${new Date(props.k.ultimoContatoEm).toLocaleDateString('pt-BR')}${props.k.ultimoContatoCanal ? ` · ${ROTULO_CANAL[props.k.ultimoContatoCanal]}` : ''}`
    : 'sem contato'
</script>

<template>
  <strong class="nome">{{ k.associadoNome }}</strong>
  <span class="linha-valor">
    {{ moeda(k.totalVencido) }} · D+{{ k.dias }} desde {{ dataTela(k.vencimentoReferencia) }}
  </span>
  <span class="detalhe">
    {{ k.responsavel?.nome ?? 'Sem responsável' }} · {{ ultimoContato() }}
  </span>
  <span v-if="k.proximoLembrete" class="detalhe">
    {{ k.proximoLembreteTipo === 'PARCELA' ? 'Parcela' : 'Promessa' }} em
    {{ dataTela(k.proximoLembrete) }}
  </span>
  <span class="selos">
    <SeloEstado
      v-if="k.atrasadoNaRegua"
      tom="erro"
      :rotulo="`Atrasado: ${ROTULO_COLUNA[k.colunaSugerida]}`"
    />
    <SeloEstado v-if="k.contatarHoje" tom="alerta" rotulo="Contatar hoje" />
    <SeloEstado v-if="k.promessaVencida" tom="erro" rotulo="Promessa vencida" />
    <SeloEstado v-if="k.acordoEmAtraso" tom="erro" rotulo="Acordo em atraso" />
    <SeloEstado v-for="m in k.marcas" :key="m" tom="neutro" :rotulo="ROTULO_MARCA[m]" />
  </span>
</template>

<style scoped>
.nome {
  font-size: 14px;
}
.linha-valor {
  font-size: 13px;
}
.detalhe {
  color: var(--cor-texto-2);
  font-size: 12px;
}
.selos {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
</style>
