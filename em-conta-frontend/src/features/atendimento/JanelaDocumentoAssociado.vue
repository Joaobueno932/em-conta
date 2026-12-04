<script setup lang="ts">
import { computed } from 'vue'

import {
  enderecoConteudo,
  tamanhoLegivel,
  type DocumentoAssociado,
} from '@/features/associados/documentos-api'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/**
 * Modal "Visualizar Documento" (777:64222, lido pelo MCP figma): 760 px, visualizador cinza com o
 * arquivo do cadastro do associado e, no rodapé, "Baixar documento" e "Fechar". PDF aparece no leitor
 * do navegador (que tem a própria paginação, no lugar da "Página 1 de 2" do quadro); imagem, inteira.
 */
const props = defineProps<{
  associadoId: number | null
  documento: DocumentoAssociado | null
  nome: string
}>()
const emit = defineEmits<{ fechar: [] }>()

const endereco = computed(() =>
  props.documento && props.associadoId ? enderecoConteudo(props.associadoId, props.documento) : '',
)
const download = computed(() =>
  props.documento && props.associadoId
    ? enderecoConteudo(props.associadoId, props.documento, true)
    : '',
)
</script>

<template>
  <JanelaFigma
    :aberta="!!documento"
    :titulo="documento ? `${documento.tipoRotulo} — ${nome}` : ''"
    :largura="760"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="documento">
      <div class="visualizador">
        <object
          v-if="documento.formato === 'PDF'"
          :data="endereco"
          type="application/pdf"
          class="pdf"
          :aria-label="documento.nomeArquivo"
        >
          <p class="sem-leitor">O navegador não exibe PDF aqui. Use “Baixar documento”.</p>
        </object>
        <img v-else :src="endereco" :alt="documento.nomeArquivo" class="imagem" />
      </div>
      <p class="arquivo">
        {{ documento.nomeArquivo }} · {{ tamanhoLegivel(documento.tamanho) }}
        <template v-if="documento.descricao"> · {{ documento.descricao }}</template>
      </p>
    </template>
    <template #rodape>
      <a v-if="documento" :href="download" class="secundario com-icone baixar">
        <img :src="baixar19" alt="" />
        Baixar documento
      </a>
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

.pdf {
  width: 680px;
  height: 480px;
  border: 1px solid #e8ece9;
  background: #fff;
}

.imagem {
  max-width: 680px;
  max-height: 480px;
  border: 1px solid #e8ece9;
  background: #fff;
  object-fit: contain;
}

.sem-leitor {
  margin: 24px;
  color: var(--cor-texto-2);
  font-size: 13px;
}

.arquivo {
  margin: -6px 0 0;
  color: var(--cor-texto-3);
  font-size: 12px;
}

.baixar {
  text-decoration: none;
}
</style>
