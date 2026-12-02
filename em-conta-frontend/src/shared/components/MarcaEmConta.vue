<script setup lang="ts">
import logoMarca from '@/shared/assets/figma/logo-marca-87.png'

/**
 * Logo/Lockup do protótipo (MCP figma, nó 2:153): símbolo de plugue e folha num recorte de 72 × 50
 * da imagem (87 px, deslocada 5 px à esquerda e 22 px acima), "Em Conta" em 30 px Bold e "Gestão de
 * energia" em 14 px, a 10 px do símbolo. Usado na lateral e no cartão das telas de sessão.
 */
</script>

<template>
  <span class="marca-em-conta">
    <span class="simbolo"><img :src="logoMarca" alt="" width="87" height="87" /></span>
    <span class="textos">
      <strong>Em Conta</strong>
      <span>Gestão de energia</span>
    </span>
  </span>
</template>

<style scoped>
.marca-em-conta {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  line-height: normal;
}

.simbolo {
  position: relative;
  flex-shrink: 0;
  width: 72px;
  height: 50px;
  overflow: hidden;
}

.simbolo img {
  position: absolute;
  top: -22px;
  left: -5px;
  display: block;
}

.textos {
  display: flex;
  flex-direction: column;
  white-space: nowrap;
}

.textos strong {
  color: var(--cor-destaque-forte);
  font-size: 30px;
  font-weight: 700;
}

.textos span {
  color: var(--cor-texto-3);
  font-size: 14px;
}
</style>
