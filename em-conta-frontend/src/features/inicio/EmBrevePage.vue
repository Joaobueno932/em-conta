<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import relogio27 from '@/shared/assets/figma/relogio-27-info.svg'
import CabecalhoPagina from '@/shared/components/CabecalhoPagina.vue'
import EstadoSemResultados from '@/shared/components/EstadoSemResultados.vue'

/**
 * Destino dos itens da lateral cujos módulos ainda não têm telas nem backend (Funil de vendas,
 * O&M, Gestão de Créditos, Documentos, Automações, Integrações, Ajuda e as notificações). Mantém a
 * navegação completa do protótipo sem simular funções que não existem.
 */
const MODULOS: Record<string, string> = {
  funil: 'Funil de vendas',
  financeiro: 'Financeiro',
  cobrancas: 'Cobranças',
  renegociacao: 'Links de renegociação',
  om: 'O&M',
  creditos: 'Gestão de Créditos',
  documentos: 'Documentos',
  automacoes: 'Automações',
  integracoes: 'Integrações',
  ajuda: 'Ajuda',
  notificacoes: 'Notificações',
}
const route = useRoute()
const nome = computed(() => MODULOS[String(route.params.modulo)] ?? 'Módulo')
</script>

<template>
  <main class="pagina-conteudo">
    <CabecalhoPagina variante="modulo" :titulo="nome" subtitulo="Em breve no Em Conta." />
    <section class="cartao" aria-label="Módulo em breve">
      <EstadoSemResultados
        titulo="Em breve"
        :texto="`${nome} ainda não está disponível nesta versão do sistema.`"
        :icone="relogio27"
      />
    </section>
  </main>
</template>

<style scoped>
.cartao {
  display: flex;
  justify-content: center;
  padding: 60px 20px;
  border: 1px solid var(--cor-borda);
  border-radius: 14px;
  background: var(--cor-superficie);
  box-shadow: var(--sombra-cartao);
}
</style>
