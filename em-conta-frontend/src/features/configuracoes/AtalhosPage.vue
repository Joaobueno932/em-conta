<script setup lang="ts">
import { RouterLink } from 'vue-router'

import docs26 from '@/shared/assets/figma/docs-26-destaque-forte.svg'
import link26 from '@/shared/assets/figma/link-26-destaque-forte.svg'

import AvisoConfiguracao from './AvisoConfiguracao.vue'

/**
 * Atalhos (CF-13, lido pelo MCP figma): Documentos e Integrações levam às áreas próprias. Integrações
 * ainda não tem página no protótipo (Notas: "atalho ainda sem destino") e cai no "Em breve".
 */
</script>

<template>
  <div class="secao-config">
    <div class="atalhos">
      <RouterLink :to="{ name: 'documentos' }" class="atalho">
        <img :src="docs26" alt="" width="26" height="26" />
        <strong>Documentos</strong>
        <span>Modelos de contratos no editor Docs</span>
        <span class="abrir">Abrir Documentos →</span>
      </RouterLink>
      <RouterLink :to="{ name: 'em-breve', params: { modulo: 'integracoes' } }" class="atalho">
        <img :src="link26" alt="" width="26" height="26" />
        <strong>Integrações</strong>
        <span>Conexões externas (WhatsApp, assinatura, pagamentos)</span>
        <span class="abrir">Abrir Integrações →</span>
      </RouterLink>
    </div>
    <AvisoConfiguracao tom="info">
      Atalhos levam às áreas próprias; essas funções não são duplicadas em Configurações.
    </AvisoConfiguracao>
  </div>
</template>

<style scoped>
.secao-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.atalhos {
  display: flex;
  gap: 16px;
}

.atalho {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  padding: 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  text-decoration: none;
}

.atalho:hover {
  border-color: var(--cor-destaque-borda);
}

.atalho strong {
  font-size: 17px;
  font-weight: 600;
}

.atalho span {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.atalho .abrir {
  color: var(--cor-destaque-forte);
  font-weight: 600;
}
</style>
