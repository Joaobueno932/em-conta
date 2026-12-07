<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import desligado40 from '@/shared/assets/figma/interruptor-40-desligado.svg'
import ligado40 from '@/shared/assets/figma/interruptor-40-ligado.svg'
import obrigatorio40 from '@/shared/assets/figma/interruptor-40-obrigatorio.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import {
  AREA_NOTIFICACAO,
  chavesConfiguracoes,
  definirPreferenciaNotificacao,
  listarPreferenciasNotificacao,
  type PreferenciaNotificacao,
} from './configuracoes-api'

/**
 * Preferências de notificações (CF-10, lido pelo MCP figma): por área, cada tipo de aviso com o
 * canal "No sistema" e o interruptor de 40 px (Ligado/Desligado/Obrigatória). Os tipos e os
 * obrigatórios (menção e atribuição) vêm da API (decisão provisória de 06/12/2026). Mudar salva na
 * hora e avisa pelo toast ST-15.
 */
const http = useHttpClient()
const queryClient = useQueryClient()
const preferencias = useQuery({
  queryKey: chavesConfiguracoes.notificacoes,
  queryFn: () => listarPreferenciasNotificacao(http),
})
const grupos = computed(() => {
  const porArea = new Map<string, PreferenciaNotificacao[]>()
  for (const p of preferencias.data.value ?? []) {
    const area = AREA_NOTIFICACAO[p.tipo]
    porArea.set(area, [...(porArea.get(area) ?? []), p])
  }
  return [...porArea].map(([titulo, itens]) => ({ titulo, itens }))
})

const alternar = useMutation({
  mutationFn: (p: PreferenciaNotificacao) => definirPreferenciaNotificacao(http, p.tipo, !p.ativa),
  onSuccess: (lista) => {
    queryClient.setQueryData(chavesConfiguracoes.notificacoes, lista)
    avisar('Preferências salvas', 'Valem apenas para os seus avisos.')
  },
})
const estado = (p: PreferenciaNotificacao) =>
  p.obrigatoria ? 'Obrigatória' : p.ativa ? 'Ligado' : 'Desligado'
const icone = (p: PreferenciaNotificacao) =>
  p.obrigatoria ? obrigatorio40 : p.ativa ? ligado40 : desligado40
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Canal disponível nesta etapa: notificações dentro do sistema. E-mail, WhatsApp e push dependem
      de configuração e não aparecem aqui.
    </AvisoConfiguracao>
    <AvisoCaixa v-if="preferencias.isError.value" tom="erro" suave>
      {{ describeApiError(preferencias.error.value) }}
    </AvisoCaixa>
    <p v-else-if="preferencias.isPending.value" role="status">Carregando…</p>
    <template v-else>
      <CartaoConfiguracao
        v-for="g in grupos"
        :key="g.titulo"
        :titulo="g.titulo"
        subtitulo="Avisos pessoais"
      >
        <div v-for="p in g.itens" :key="p.tipo" class="preferencia">
          <span class="textos">
            <span class="titulo">{{ p.rotulo }}</span>
            <span class="descricao">
              {{
                p.obrigatoria
                  ? 'Aviso pessoal · não pode ser desligado'
                  : 'Aviso pessoal no sistema'
              }}
            </span>
          </span>
          <span class="canal">No sistema</span>
          <button
            type="button"
            role="switch"
            class="interruptor"
            :aria-checked="p.ativa"
            :aria-label="p.rotulo"
            :disabled="p.obrigatoria || alternar.isPending.value"
            @click="alternar.mutate(p)"
          >
            <img :src="icone(p)" alt="" width="40" height="22" />
          </button>
          <span class="estado" :class="{ desligado: !p.ativa }">{{ estado(p) }}</span>
        </div>
      </CartaoConfiguracao>
    </template>
    <AvisoCaixa v-if="alternar.isError.value" tom="erro" suave>
      {{ describeApiError(alternar.error.value) }}
    </AvisoCaixa>
    <AvisoConfiguracao tom="alerta">
      Estas preferências afetam apenas avisos para você. Comunicações enviadas a clientes
      (cobranças, lembretes de assinatura) seguem as rotinas do negócio e não são alteradas aqui.
    </AvisoConfiguracao>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.preferencia {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 4px;
  border-bottom: 1px solid var(--cor-borda);
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.titulo {
  font-size: 14px;
  font-weight: 500;
}

.descricao,
.canal {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.interruptor {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
}

.interruptor:disabled {
  cursor: not-allowed;
}

.estado {
  width: 62px;
  color: var(--cor-destaque-forte);
  font-size: 11px;
  font-weight: 500;
}

.estado.desligado {
  color: var(--cor-texto-3);
}
</style>
