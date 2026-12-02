<script setup lang="ts">
import { ref, useId, watch } from 'vue'

import baixar19 from '@/shared/assets/figma/baixar-19-branco.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CartaoOpcao from '@/shared/components/CartaoOpcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

/**
 * "Modal — Exportar visão geral" (997:72463) e "Exportação pronta" (997:72477), lidos pelo MCP figma:
 * 520 px, 14 px entre blocos; formatos .pdf, .xlsx e .csv empilhados (.pdf marcado) e os registros
 * "Dados gerais" ou "Resultados dos filtros atuais" (apagado sem filtro). Exportar troca para a
 * janela de 480 px com o nome do arquivo. Download demonstrativo: nenhum arquivo é gerado.
 */
const props = defineProps<{ titulo: string; arquivo: string; registros: number; filtros: string }>()
const aberta = defineModel<boolean>('aberta', { required: true })

const idFormato = useId()
const idRegistros = useId()
const formato = ref('pdf')
const escopo = ref('gerais')
const pronta = ref('')

watch(aberta, (valor) => {
  if (!valor) return
  formato.value = 'pdf'
  escopo.value = 'gerais'
  pronta.value = ''
})

function exportar() {
  pronta.value =
    `Arquivo “${props.arquivo}-19-10-2026.${formato.value}” gerado com ${props.registros} ` +
    'registros. Download demonstrativo — nenhum arquivo real é baixado no protótipo.'
}
</script>

<template>
  <JanelaFigma
    :aberta="aberta && !pronta"
    :titulo
    :largura="520"
    :espaco="14"
    @fechar="aberta = false"
  >
    <span :id="idFormato" class="rotulo">Formato</span>
    <div class="empilhado" role="radiogroup" :aria-labelledby="idFormato">
      <CartaoOpcao
        v-model="formato"
        valor="pdf"
        nome="formato-dashboard"
        titulo=".pdf"
        descricao="Formato de documento padrão"
      />
      <CartaoOpcao
        v-model="formato"
        valor="xlsx"
        nome="formato-dashboard"
        titulo=".xlsx"
        descricao="Planilha do Excel"
      />
      <CartaoOpcao
        v-model="formato"
        valor="csv"
        nome="formato-dashboard"
        titulo=".csv"
        descricao="Texto separado por vírgulas"
      />
    </div>
    <span :id="idRegistros" class="rotulo">Registros</span>
    <div class="empilhado" role="radiogroup" :aria-labelledby="idRegistros">
      <CartaoOpcao
        v-model="escopo"
        valor="gerais"
        nome="registros-dashboard"
        titulo="Dados gerais"
        descricao="Todos os dados da Dashboard atual"
      />
      <CartaoOpcao
        v-model="escopo"
        valor="filtros"
        nome="registros-dashboard"
        titulo="Resultados dos filtros atuais"
        :descricao="filtros || 'Sem filtro aplicado'"
        :desabilitado="!filtros"
      />
    </div>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" :icone="baixar19" @click="exportar">Exportar</BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta && !!pronta"
    titulo="Exportação pronta"
    :largura="480"
    :espaco="12"
    @fechar="aberta = false"
  >
    <AvisoCaixa tom="sucesso" suave>{{ pronta }}</AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao variante="primario" :icone="check19" @click="aberta = false">Concluir</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.rotulo {
  color: var(--cor-texto-2);
  font-size: 12px;
  font-weight: 500;
}

.empilhado {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.espaco {
  flex: 1 0 0;
}
</style>
