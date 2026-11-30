<script setup lang="ts">
import definicao14 from '@/shared/assets/figma/informacao-14-texto3.svg'

/**
 * Cartão de número com legenda ("MoneyCard" do protótipo, lido pelo MCP figma em UV-01): borda,
 * raio de 12 px, sombra curta, 16 × 18 px de respiro; rótulo de 13 px Medium com o ícone de
 * definição (a `definicao` vira a dica do ícone), valor de 26 px Bold e legenda de 12 px.
 */
defineProps<{ rotulo: string; valor: string | number; legenda: string; definicao?: string }>()
</script>

<template>
  <div class="cartao-valor">
    <span class="cabeca">
      {{ rotulo }}
      <img :src="definicao14" :alt="definicao ?? ''" :title="definicao" />
    </span>
    <strong>{{ valor }}</strong>
    <span class="legenda">{{ legenda }}</span>
  </div>
</template>

<style scoped>
.cartao-valor {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 16px 16px 16px 18px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-superficie);
  filter: drop-shadow(0 3px 6px rgb(20 64 31 / 5%));
  line-height: normal;
}

.cabeca {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--cor-texto-2);
  font-size: 13px;
  font-weight: 500;
}

.cabeca img {
  display: block;
}

strong {
  color: var(--cor-texto);
  font-size: 26px;
  font-weight: 700;
  white-space: nowrap;
}

.legenda {
  color: var(--cor-texto-2);
  font-size: 12px;
}
</style>
