<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'

import desligado40 from '@/shared/assets/figma/interruptor-40-desligado.svg'
import ligado40 from '@/shared/assets/figma/interruptor-40-ligado.svg'
import obrigatorio40 from '@/shared/assets/figma/interruptor-40-obrigatorio.svg'
import { avisar } from '@/shared/components/use-avisos'

import AvisoConfiguracao from './AvisoConfiguracao.vue'
import CartaoConfiguracao from './CartaoConfiguracao.vue'
import { alterarPreferencia, listarPreferencias, type Preferencia } from './configuracoes.mock'

/**
 * Preferências de notificações (CF-10, lido pelo MCP figma): por área, cada aviso pessoal com o
 * canal "No sistema" e o interruptor de 40 px (Ligado/Desligado/Obrigatória). Mudar salva na hora e
 * avisa pelo toast ST-15. Afetam só avisos pessoais; os obrigatórios não desligam. Sem endpoint:
 * ficam no navegador (configuracoes.mock.ts).
 */
const queryClient = useQueryClient()
const grupos = useQuery({
  queryKey: ['configuracoes', 'preferencias'],
  queryFn: listarPreferencias,
})

const alternar = useMutation({
  mutationFn: (p: Preferencia) => alterarPreferencia(p.id, !p.ligada),
  onSuccess: () => {
    void queryClient.invalidateQueries({ queryKey: ['configuracoes', 'preferencias'] })
    avisar('Preferências salvas', 'Valem apenas para os seus avisos.')
  },
})
const estado = (p: Preferencia) =>
  p.obrigatoria ? 'Obrigatória' : p.ligada ? 'Ligado' : 'Desligado'
const icone = (p: Preferencia) =>
  p.obrigatoria ? obrigatorio40 : p.ligada ? ligado40 : desligado40
</script>

<template>
  <div class="secao-config">
    <AvisoConfiguracao tom="info">
      Canal disponível nesta etapa: notificações dentro do sistema. E-mail, WhatsApp e push dependem
      de configuração e não aparecem aqui.
    </AvisoConfiguracao>
    <p v-if="grupos.isPending.value" role="status">Carregando…</p>
    <template v-else>
      <CartaoConfiguracao
        v-for="g in grupos.data.value"
        :key="g.titulo"
        :titulo="g.titulo"
        :subtitulo="g.subtitulo"
      >
        <div v-for="p in g.itens" :key="p.id" class="preferencia">
          <span class="textos">
            <span class="titulo">{{ p.titulo }}</span>
            <span class="descricao">{{ p.descricao }}</span>
          </span>
          <span class="canal">No sistema</span>
          <button
            type="button"
            role="switch"
            class="interruptor"
            :aria-checked="p.ligada"
            :aria-label="p.titulo"
            :disabled="p.obrigatoria || alternar.isPending.value"
            @click="alternar.mutate(p)"
          >
            <img :src="icone(p)" alt="" width="40" height="22" />
          </button>
          <span class="estado" :class="{ desligado: !p.ligada }">{{ estado(p) }}</span>
        </div>
      </CartaoConfiguracao>
    </template>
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
