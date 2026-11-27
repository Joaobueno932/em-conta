<script setup lang="ts">
import { computed } from 'vue'

import alertaAlerta from '@/shared/assets/figma/alerta-19-alerta.svg'
import alertaErro from '@/shared/assets/figma/alerta-19-erro.svg'
import checkDestaque from '@/shared/assets/figma/check-circulo-19-destaque.svg'
import informacaoInfo from '@/shared/assets/figma/informacao-19-info.svg'

/**
 * Aviso com borda dos assistentes e painéis ("Aviso — info/warn/ok/error", lido pelo MCP figma):
 * fundo suave, borda de 1 px no tom, raio de 8 px, ícone de 19,2 px e texto de 13 px. A ação
 * opcional ("Tentar novamente") fica à direita, sublinhada.
 */
const props = defineProps<{ tom: 'info' | 'alerta' | 'sucesso' | 'erro'; acao?: string }>()
const emit = defineEmits<{ acao: [] }>()

const ICONES = {
  info: informacaoInfo,
  alerta: alertaAlerta,
  sucesso: checkDestaque,
  erro: alertaErro,
}
const icone = computed(() => ICONES[props.tom])
</script>

<template>
  <div
    class="aviso-caixa"
    :class="`aviso-caixa--${tom}`"
    :role="tom === 'erro' ? 'alert' : tom === 'sucesso' ? 'status' : undefined"
  >
    <img :src="icone" alt="" />
    <p><slot /></p>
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
