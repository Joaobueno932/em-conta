<script setup lang="ts">
import tomada34 from '@/shared/assets/figma/tomada-34-destaque.svg'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { total, type Link } from './links.mock'

/**
 * "Prévia do link de renegociação" (OV-F11, lida pelo MCP figma): janela de 480 px com a página de
 * pagamento esquemática (fundo, borda, raio de 12 px e 20 px de respiro) e a nota de que a página
 * real é gerada pela Solução 360.
 */
defineProps<{ link: Link }>()
const aberta = defineModel<boolean>('aberta', { required: true })
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
</script>

<template>
  <JanelaFigma
    :aberta
    :titulo="`Prévia do link ${link.finalidade === 'RENEGOCIACAO' ? 'de renegociação' : 'de cobrança'}`"
    :largura="480"
    :espaco="12"
    @fechar="aberta = false"
  >
    <div
      class="pagina-pagamento"
      role="img"
      :aria-label="`Prévia da página de pagamento de ${link.nome}`"
    >
      <img :src="tomada34" alt="" width="33.6" height="33.6" />
      <strong>Em Conta — Energia Renovável</strong>
      <span>{{ link.nome }}</span>
      <b>{{ moeda(total(link)) }}</b>
      <span>{{ link.meio }}{{ link.vencimento ? ` · vence em ${link.vencimento}` : '' }}</span>
      <span class="pagar">Pagar com {{ link.meio === 'Pix' ? 'Pix' : 'cartão' }}</span>
    </div>
    <p class="nota">Prévia ilustrativa; a página real é gerada pela Solução 360.</p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao variante="primario" @click="aberta = false">Fechar</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.pagina-pagamento {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 12px;
  background: var(--cor-fundo);
  line-height: normal;
}

.pagina-pagamento img {
  display: block;
}

.pagina-pagamento strong {
  font-size: 14px;
  font-weight: 600;
}

.pagina-pagamento span {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.pagina-pagamento b {
  font-size: 30px;
  font-weight: 700;
}

.pagina-pagamento .pagar {
  padding: 10px 24px;
  border-radius: 8px;
  background: var(--cor-destaque);
  color: var(--cor-texto-sobre-destaque, #fff);
  font-size: 14px;
  font-weight: 600;
}

.nota {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.espaco {
  flex: 1 0 0;
}
</style>
