<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useHttpClient } from '@/app/injection'

import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import SeloEstado from '@/shared/components/SeloEstado.vue'
import baixar19 from '@/shared/assets/figma/baixar-19-texto.svg'
import baixar19Indisponivel from '@/shared/assets/figma/baixar-19-texto3.svg'
import plugue26 from '@/shared/assets/figma/plugue-26-destaque.svg'
import setaDireita17 from '@/shared/assets/figma/seta-direita-17-texto2.svg'
import setaEsquerda17 from '@/shared/assets/figma/seta-esquerda-17-texto2.svg'

import { dataCurta } from '../simulacao.mock'
import { avisarDownload } from './acoes'
import { chavesContratos, obterContrato } from './contratos-api'
import { SELO_ASSINATURA } from './situacao'

/**
 * Janela "Visualizar documento" (OV-C06 e OV-C06b, lidas pelo MCP figma e no PDF do protótipo): 760
 * px; a página do documento em 480 px sobre o fundo cinza, com o plugue, o título do modelo e as
 * linhas do texto, e a paginação abaixo. No rodapé, o selo da assinatura, "Baixar documento
 * assinado" (desabilitado até a conclusão) e "Fechar". A página é esquemática; o PDF gerado do
 * contrato abre em "Abrir PDF" e no download (o assinado, quando concluído).
 */
const props = defineProps<{ id: number | null }>()
const emit = defineEmits<{ fechar: [] }>()
const http = useHttpClient()

const PAGINAS = 3
const pagina = ref(1)
watch(
  () => props.id,
  () => (pagina.value = 1),
)

const consulta = useQuery({
  queryKey: computed(() => chavesContratos.detalhe(props.id ?? 0)),
  queryFn: () => obterContrato(http, props.id!),
  enabled: computed(() => props.id !== null),
})
const contrato = computed(() => (props.id === null ? null : (consulta.data.value ?? null)))
const assinado = computed(() => contrato.value?.situacao === 'ASSINADO')

const TITULO_DO_MODELO: Record<string, string> = {
  'Aditivo de UC': 'ADITIVO DE INCLUSÃO DE UC',
  'Termo de Adesão': 'TERMO DE ADESÃO',
  'Termo de Cancelamento': 'TERMO DE CANCELAMENTO',
}

const subtitulo = computed(() => {
  const c = contrato.value
  if (!c) return ''
  if (c.situacao === 'ASSINADO' && c.concluidoEm)
    return `Assinaturas concluídas em ${dataCurta(c.concluidoEm)} · ${c.assinaturas} de ${c.signatarios}`
  return `Versão gerada em ${dataCurta(c.criadoEm)} · ${SELO_ASSINATURA[c.situacao].rotulo.toLowerCase()}`
})

// Larguras das linhas do texto na página 1 do quadro; as páginas seguintes repetem o padrão.
const LINHAS_PAGINA_1 = [400, 400, 400, 260, 400, 400, 400, 260, 400]
const LINHAS_SEGUINTES = [400, 400, 400, 260, 400, 400, 400, 260, 400, 400, 400, 400, 260, 400]
</script>

<template>
  <JanelaFigma
    :aberta="contrato !== null"
    :titulo="contrato ? `${contrato.documento} — ${contrato.associado}` : ''"
    :subtitulo="subtitulo"
    :largura="760"
    :espaco="14"
    @fechar="emit('fechar')"
  >
    <template v-if="contrato">
      <div class="visualizador">
        <article
          class="pagina-documento"
          :aria-label="`Página ${pagina} de ${PAGINAS} (prévia ilustrativa)`"
        >
          <template v-if="pagina === 1">
            <img :src="plugue26" alt="" />
            <h3>{{ TITULO_DO_MODELO[contrato.modelo] ?? contrato.modelo.toUpperCase() }}</h3>
            <p class="modelo">Modelo {{ contrato.modelo }} · versão {{ contrato.versaoModelo }}</p>
            <p class="associado">
              Associado: {{ contrato.associado
              }}<template v-if="contrato.documentoAssociado">
                · {{ contrato.documentoAssociado }}</template
              >
            </p>
          </template>
          <span
            v-for="(largura, i) in pagina === 1 ? LINHAS_PAGINA_1 : LINHAS_SEGUINTES"
            :key="i"
            class="linha"
            :style="{ width: `${largura}px` }"
            aria-hidden="true"
          />
        </article>
      </div>
      <nav class="paginacao" aria-label="Páginas do documento">
        <button
          type="button"
          aria-label="Página anterior"
          :disabled="pagina === 1"
          @click="pagina--"
        >
          <img :src="setaEsquerda17" alt="" />
        </button>
        <span>Página {{ pagina }} de {{ PAGINAS }}</span>
        <button
          type="button"
          aria-label="Próxima página"
          :disabled="pagina === PAGINAS"
          @click="pagina++"
        >
          <img :src="setaDireita17" alt="" />
        </button>
      </nav>
    </template>
    <template #rodape>
      <SeloEstado
        v-if="contrato"
        :rotulo="SELO_ASSINATURA[contrato.situacao].rotulo"
        :tom="SELO_ASSINATURA[contrato.situacao].tom"
        :icone="SELO_ASSINATURA[contrato.situacao].icone"
      />
      <span class="espaco" />
      <BotaoAcao v-if="contrato" :icone="baixar19" @click="avisarDownload(contrato)">
        Abrir PDF
      </BotaoAcao>
      <BotaoAcao
        :icone="assinado ? baixar19 : baixar19Indisponivel"
        :desabilitado="!assinado"
        @click="contrato && avisarDownload(contrato)"
      >
        Baixar documento assinado
      </BotaoAcao>
      <BotaoAcao variante="primario" @click="emit('fechar')">Fechar</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.visualizador {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 24px 0;
  border-radius: 8px;
  background: var(--cor-superficie-2);
}

.pagina-documento {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
  box-sizing: border-box;
  width: 480px;
  max-width: 100%;
  padding: 32px 40px;
  border: 1px solid var(--cor-borda);
  background: #fff;
  color: var(--cor-texto);
  line-height: normal;
}

.pagina-documento img {
  display: block;
}

h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 700;
  line-height: normal;
}

.modelo,
.associado {
  margin: 0;
}

.modelo {
  color: var(--cor-texto-2);
  font-size: 11px;
}

.associado {
  font-size: 12px;
}

.linha {
  display: block;
  max-width: 100%;
  height: 7px;
  border-radius: 3px;
  background: var(--cor-linha-documento);
}

.paginacao {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.paginacao button {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.paginacao button:disabled {
  cursor: default;
}

.paginacao img {
  display: block;
}

.espaco {
  flex: 1 0 0;
}
</style>
