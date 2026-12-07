<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useHttpClient } from '@/app/injection'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import copiar19 from '@/shared/assets/figma/copiar-19-texto.svg'

import { dataHora } from '../simulacao.mock'
import { copiarLinkDeAssinatura } from './acoes'
import { chavesContratos, obterContrato, type Signatario } from './contratos-api'
import LinhaSignatario from './LinhaSignatario.vue'
import { aguardaAssinatura, SELO_ASSINATURA } from './situacao'

/**
 * Janela "Signatários" (OV-C05, lida pelo MCP figma): 560 px; o selo da assinatura com o resumo do
 * documento, cada signatário com o estado do último retorno do sistema de assinatura e o aviso
 * neutro. No rodapé, "Copiar link de assinatura" enquanto houver link e "Fechar".
 */
const props = defineProps<{ id: number | null }>()
const emit = defineEmits<{ fechar: [] }>()
const http = useHttpClient()

const consulta = useQuery({
  queryKey: computed(() => chavesContratos.detalhe(props.id ?? 0)),
  queryFn: () => obterContrato(http, props.id!),
  enabled: computed(() => props.id !== null),
})
const contrato = computed(() => (props.id === null ? null : (consulta.data.value ?? null)))

// No quadro, o papel cede lugar ao e-mail mascarado quando ele existe.
const papel = (p: Signatario) => (p.contato ? `${p.papel.split(' · ')[0]} · ${p.contato}` : p.papel)

function estadoDe(p: Signatario) {
  if (p.assinadoEm) return { assinou: true, texto: `Assinou em ${dataHora(p.assinadoEm)}` }
  return contrato.value && aguardaAssinatura(contrato.value.situacao)
    ? { assinou: false, texto: 'Aguardando assinatura' }
    : undefined
}
</script>

<template>
  <JanelaFigma
    :aberta="contrato !== null"
    titulo="Signatários"
    :subtitulo="contrato?.documento"
    :largura="560"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="contrato">
      <p class="resumo">
        <SeloEstado
          :rotulo="SELO_ASSINATURA[contrato.situacao].rotulo"
          :tom="SELO_ASSINATURA[contrato.situacao].tom"
          :icone="SELO_ASSINATURA[contrato.situacao].icone"
        />
        {{ contrato.documento }} · {{ contrato.associado }} · {{ contrato.assinaturas }} de
        {{ contrato.signatarios }}
      </p>
      <ul class="signatarios">
        <LinhaSignatario
          v-for="p in contrato.pessoas"
          :key="p.nome"
          :nome="p.nome"
          :papel="papel(p)"
          :estado="estadoDe(p)"
        />
      </ul>
      <AvisoCaixa tom="neutro" suave>
        Situação de cada signatário conforme o último retorno do sistema de assinatura.
      </AvisoCaixa>
    </template>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao
        v-if="contrato?.link"
        :icone="copiar19"
        @click="copiarLinkDeAssinatura(contrato.id, contrato.link)"
      >
        Copiar link de assinatura
      </BotaoAcao>
      <BotaoAcao variante="primario" @click="emit('fechar')">Fechar</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.resumo {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 13px;
  line-height: normal;
  white-space: nowrap;
}

.signatarios {
  display: flex;
  flex-direction: column;
  gap: inherit;
  margin: 0;
  padding: 0;
  list-style: none;
}

.espaco {
  flex: 1 0 0;
}
</style>
