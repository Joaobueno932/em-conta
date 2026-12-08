<script setup lang="ts">
import ItemMenu from '@/shared/components/ItemMenu.vue'
import PainelFlutuante from '@/shared/components/PainelFlutuante.vue'
import { avisar } from '@/shared/components/use-avisos'
import conversa18 from '@/shared/assets/figma/conversa-18-texto.svg'
import copiar18 from '@/shared/assets/figma/copiar-18-texto.svg'
import enviar18 from '@/shared/assets/figma/enviar-18-texto.svg'
import reticencias24 from '@/shared/assets/figma/reticencias-vertical-24-texto.svg'

/**
 * "Mais ações" do cabeçalho do associado (OV-D01, lido pelo MCP figma): o botão de 44 px com a
 * reticência vertical abre o menu de 277 px com Copiar link (toast OV-D11), Enviar proposta (abre
 * OV-D10) e Abrir conversa no Atendimento.
 */
const props = defineProps<{ nome: string; acessoApp?: boolean }>()
const emit = defineEmits<{ 'enviar-proposta': []; 'acesso-app': [] }>()
const aberto = defineModel<boolean>('aberto', { default: false })

async function copiarLink() {
  aberto.value = false
  try {
    await navigator.clipboard?.writeText(window.location.href.split('?')[0] ?? '')
  } catch {
    // Sem permissão de área de transferência o link continua na barra de endereço.
  }
  avisar('Link copiado', `Link da página de ${props.nome} copiado.`)
}

function enviarProposta() {
  aberto.value = false
  emit('enviar-proposta')
}

function abrirAcessoApp() {
  aberto.value = false
  emit('acesso-app')
}
</script>

<template>
  <PainelFlutuante
    v-model:aberto="aberto"
    rotulo="Mais ações do associado"
    tipo="menu"
    :largura="277"
    :espaco="0"
  >
    <template #gatilho>
      <button
        type="button"
        class="mais-acoes"
        aria-haspopup="menu"
        :aria-expanded="aberto"
        aria-label="Mais ações"
        @click.stop="aberto = !aberto"
      >
        <img :src="reticencias24" alt="" />
      </button>
    </template>
    <ItemMenu :icone="copiar18" @click="copiarLink">Copiar link</ItemMenu>
    <ItemMenu :icone="enviar18" @click="enviarProposta">Enviar proposta</ItemMenu>
    <ItemMenu :icone="conversa18" :para="{ name: 'atendimento' }">
      Abrir conversa no Atendimento
    </ItemMenu>
    <ItemMenu v-if="acessoApp" :icone="enviar18" @click="abrirAcessoApp">Acesso ao app</ItemMenu>
  </PainelFlutuante>
</template>

<style scoped>
.mais-acoes {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  cursor: pointer;
}

.mais-acoes:hover {
  border-color: var(--cor-destaque-borda);
}

.mais-acoes img {
  display: block;
}
</style>
