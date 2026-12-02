<script setup lang="ts">
import { ref, watch } from 'vue'

import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import setaDireita17 from '@/shared/assets/figma/seta-direita-17-texto2.svg'
import setaEsquerda17 from '@/shared/assets/figma/seta-esquerda-17-texto2.svg'
import usuario80 from '@/shared/assets/figma/usuario-80-texto.svg'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import type { DocumentoAssociado } from './documentos-associado.mock'

/**
 * Modal "Visualizar Documento" (777:64222, lido pelo MCP figma): 760 px, visualizador cinza com a
 * página branca, paginação "Página 1 de 2" e, no rodapé, "Baixar documento" e "Fechar". Sem arquivo
 * no backend, a página é a ilustração do quadro e o download fica desativado.
 */
const props = defineProps<{ documento: DocumentoAssociado | null; nome: string }>()
const emit = defineEmits<{ fechar: [] }>()

const pagina = ref(1)
watch(
  () => props.documento,
  () => (pagina.value = 1),
)
</script>

<template>
  <JanelaFigma
    :aberta="!!documento"
    :titulo="documento ? `${documento.titulo} — ${nome}` : ''"
    :largura="760"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="documento">
      <div class="visualizador">
        <div class="pagina-doc">
          <p class="forte">REPÚBLICA FEDERATIVA DO BRASIL</p>
          <div class="linha-doc">
            <span class="foto"><img :src="usuario80" alt="" width="80" height="80" /></span>
            <div class="campos">
              <p class="forte">
                {{ documento.id === 'identificacao' ? 'Carteira de Identidade' : documento.titulo }}
              </p>
              <div class="nome">
                <span>Nome:</span>
                <span>{{ nome }}</span>
              </div>
              <div v-for="n in 3" :key="n" class="tracos" aria-hidden="true">
                <span></span>
                <span></span>
              </div>
            </div>
          </div>
        </div>
      </div>
      <p class="dados-ilustrativos">Dados ilustrativos</p>
      <nav class="paginacao" aria-label="Páginas do documento">
        <button
          type="button"
          aria-label="Página anterior"
          :disabled="pagina === 1"
          @click="pagina--"
        >
          <img :src="setaEsquerda17" alt="" />
        </button>
        <span>Página {{ pagina }} de {{ documento.paginas }}</span>
        <button
          type="button"
          aria-label="Próxima página"
          :disabled="pagina === documento.paginas"
          @click="pagina++"
        >
          <img :src="setaDireita17" alt="" />
        </button>
      </nav>
    </template>
    <template #rodape>
      <button
        type="button"
        class="secundario com-icone"
        disabled
        title="Sem arquivo do documento no sistema"
      >
        <img :src="baixar19" alt="" />
        Baixar documento
      </button>
      <button type="button" @click="emit('fechar')">Fechar</button>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.visualizador {
  display: flex;
  justify-content: center;
  padding: 24px 0;
  border-radius: 8px;
  background: var(--cor-superficie-2);
}

.pagina-doc {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 24px;
  border: 1px solid #e8ece9;
  background: #fff;
  color: #1e2420;
}

.pagina-doc p {
  margin: 0;
}

.forte {
  font-size: 14px;
  font-weight: 700;
}

.linha-doc {
  display: flex;
  align-items: center;
  gap: 10px;
}

.foto {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 98px;
  height: 116px;
  box-sizing: border-box;
  border: 2px solid #000;
}

.campos {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 311px;
}

.nome {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.tracos {
  display: flex;
  gap: 10px;
}

.tracos span {
  flex: 1;
  height: 7px;
  border-radius: 3px;
  background: #e3e6e3;
}

.dados-ilustrativos {
  margin: -6px 0 0;
  color: var(--cor-texto-3);
  font-size: 12px;
}

.paginacao {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--cor-texto-2);
  font-size: 12px;
}

.paginacao button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
}

.paginacao button:disabled {
  opacity: 0.4;
}
</style>
