<script setup lang="ts">
import { computed } from 'vue'

import alertaAlerta18 from '@/shared/assets/figma/alerta-18-alerta.svg'
import alertaErro18 from '@/shared/assets/figma/alerta-18-erro-aviso.svg'
import alertaAlerta from '@/shared/assets/figma/alerta-19-alerta.svg'
import alertaErro from '@/shared/assets/figma/alerta-19-erro.svg'
import checkDestaque18 from '@/shared/assets/figma/check-circulo-18-destaque.svg'
import checkDestaque from '@/shared/assets/figma/check-circulo-19-destaque.svg'
import informacaoInfo18 from '@/shared/assets/figma/informacao-18-info.svg'
import informacaoNeutro18 from '@/shared/assets/figma/informacao-18-texto2.svg'
import informacaoInfo from '@/shared/assets/figma/informacao-19-info.svg'

/**
 * Aviso com borda dos assistentes e painéis ("Aviso — info/warn/ok/error", lido pelo MCP figma):
 * fundo suave, borda de 1 px no tom, raio de 8 px, ícone de 19,2 px e texto de 13 px. A ação
 * opcional ("Tentar novamente") fica à direita, sublinhada. `compacto` é a versão dos painéis de
 * revisão: 11 px de respiro vertical e ícone de 18 px. `suave` é o aviso sem borda dos painéis de
 * detalhe e das janelas de exportação (DT, OV-P04, OV-H04): o compacto sem borda, com texto de 12 px.
 * `neutro` é o aviso cinza das janelas de contrato (OV-C05, OV-C08), sempre `suave`. O slot `acao`
 * põe um link à direita do texto ("Ver usina existente" de OV-U08); `icone` troca o ícone do tom
 * (o de 16,8 px do aviso de números de UV-01).
 */
const props = defineProps<{
  tom: 'info' | 'alerta' | 'sucesso' | 'erro' | 'neutro'
  acao?: string
  compacto?: boolean
  suave?: boolean
  icone?: string
}>()
const emit = defineEmits<{ acao: [] }>()

const ICONES = {
  neutro: informacaoNeutro18,
  info: informacaoInfo,
  alerta: alertaAlerta,
  sucesso: checkDestaque,
  erro: alertaErro,
}
const ICONES_COMPACTOS = {
  neutro: informacaoNeutro18,
  info: informacaoInfo18,
  alerta: alertaAlerta18,
  sucesso: checkDestaque18,
  erro: alertaErro18,
}
const imagem = computed(
  () => props.icone ?? (props.compacto || props.suave ? ICONES_COMPACTOS : ICONES)[props.tom],
)
</script>

<template>
  <div
    class="aviso-caixa"
    :class="[`aviso-caixa--${tom}`, { compacto, suave }]"
    :role="tom === 'erro' ? 'alert' : tom === 'sucesso' ? 'status' : undefined"
  >
    <img :src="imagem" alt="" />
    <p><slot /></p>
    <slot name="acao" />
    <button v-if="acao" type="button" class="acao" @click="emit('acao')">{{ acao }}</button>
  </div>
</template>

<style scoped>
.aviso-caixa {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid;
  border-radius: 8px;
  line-height: normal;
}

.aviso-caixa.compacto,
.aviso-caixa.suave {
  padding: 11px 14px;
}

.aviso-caixa.suave {
  border: none;
}

.aviso-caixa.suave p {
  font-size: 12px;
}

.aviso-caixa img {
  display: block;
  flex-shrink: 0;
}

p {
  flex: 1 0 0;
  min-width: 0;
  margin: 0;
  color: var(--cor-texto);
  font-size: 13px;
}

.aviso-caixa--info {
  border-color: var(--cor-info);
  background: var(--cor-info-fundo);
}

.aviso-caixa--neutro {
  border-color: var(--cor-borda);
  background: var(--cor-superficie-2);
}

.aviso-caixa--alerta {
  border-color: var(--cor-alerta);
  background: var(--cor-alerta-suave);
}

.aviso-caixa--sucesso {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque-suave);
}

.aviso-caixa--erro {
  border-color: var(--cor-erro-icone);
  background: var(--cor-erro-fundo);
}

.acao {
  flex-shrink: 0;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-erro-icone);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: underline;
  cursor: pointer;
}
</style>
