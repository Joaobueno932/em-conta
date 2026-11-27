<script setup lang="ts">
import check17 from '@/shared/assets/figma/check-circulo-17-destaque.svg'
import relogio17 from '@/shared/assets/figma/relogio-17-info.svg'

/**
 * Signatário (componente "Signatário" lido pelo MCP figma em CT-07 e NC-04/NC-07): avatar de 40 px
 * com as iniciais, nome de 15 px, papel de 12 px e, à direita, o estado — verde com o check quando já
 * assinou, azul com o relógio quando aguarda.
 */
defineProps<{ nome: string; papel: string; estado?: { assinou: boolean; texto: string } }>()

const iniciais = (nome: string) =>
  nome
    .split(' ')
    .filter(Boolean)
    .map((p) => p[0])
    .slice(0, 2)
    .join('')
    .toUpperCase()
</script>

<template>
  <li class="linha-signatario">
    <span class="avatar" aria-hidden="true">{{ iniciais(nome) }}</span>
    <span class="textos">
      <span class="nome">{{ nome }}</span>
      <span class="papel">{{ papel }}</span>
    </span>
    <span v-if="estado" class="estado" :class="estado.assinou ? 'assinou' : 'aguarda'">
      <img :src="estado.assinou ? check17 : relogio17" alt="" />
      {{ estado.texto }}
    </span>
  </li>
</template>

<style scoped>
.linha-signatario {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 0;
  border-bottom: 1px solid var(--cor-borda);
  line-height: normal;
}

.avatar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 20px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-size: 13.6px;
  font-weight: 500;
}

.textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.nome {
  font-size: 15px;
  font-weight: 500;
}

.papel {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.estado {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 500;
}

.estado img {
  display: block;
}

.assinou {
  color: var(--cor-destaque);
}

.aguarda {
  color: var(--cor-info);
}
</style>
