<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'
import { avisar } from '@/shared/components/use-avisos'
import alerta31 from '@/shared/assets/figma/alerta-31_2-erro.svg'
import atualizar19 from '@/shared/assets/figma/atualizar-19-branco.svg'
import baixar17 from '@/shared/assets/figma/baixar-17-destaque.svg'
import baixar18 from '@/shared/assets/figma/baixar-18-destaque.svg'
import carregando18 from '@/shared/assets/figma/carregando-18-branco.svg'
import carregando34 from '@/shared/assets/figma/carregando-34-destaque.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import planilha19 from '@/shared/assets/figma/planilha-19-texto2.svg'
import pontoAlerta from '@/shared/assets/figma/ponto-8-alerta.svg'
import pontoErro from '@/shared/assets/figma/ponto-8-erro.svg'
import remover17 from '@/shared/assets/figma/remover-17-texto2.svg'
import upload31 from '@/shared/assets/figma/upload-31-destaque.svg'

import {
  arquivoAceito,
  confirmarImportacao,
  contarRegistros,
  validarImportacao,
  type PreviaImportacao,
  type ResultadoImportacao,
} from './importacao.mock'

/**
 * "Importar associados" (OV-A04 a OV-A08, lidos pelo MCP figma): janela de 600 px em três etapas —
 * arquivo (área de envio, ou a recusa de OV-A06), validação com a barra de progresso e a prévia de
 * 640 px com o resumo e as ocorrências — e, ao confirmar, "Importação concluída" em 560 px. Os
 * números vêm de importacao.mock.ts: o backend ainda não importa planilhas.
 */
const aberta = defineModel<boolean>('aberta', { required: true })

type Etapa = 'arquivo' | 'erro' | 'validando' | 'previa' | 'resultado'
const etapa = ref<Etapa>('arquivo')
const arquivo = ref<File | null>(null)
const recusado = ref('')
const linhas = ref(0)
const previa = ref<PreviaImportacao | null>(null)
const resultado = ref<ResultadoImportacao | null>(null)
const confirmando = ref(false)
const seletor = ref<HTMLInputElement | null>(null)
let validacao: AbortController | null = null

const registros = contarRegistros()
const SUBTITULOS: Partial<Record<Etapa, string>> = {
  arquivo: 'Etapa 1 de 3 · Arquivo',
  erro: 'Etapa 1 de 3 · Arquivo',
  validando: 'Etapa 2 de 3 · Validação',
  previa: 'Etapa 3 de 3 · Prévia e validação',
}

function reiniciar() {
  validacao?.abort()
  validacao = null
  etapa.value = 'arquivo'
  arquivo.value = null
  recusado.value = ''
  linhas.value = 0
  previa.value = null
  resultado.value = null
  confirmando.value = false
}

watch(aberta, (valor) => {
  if (valor) reiniciar()
  else validacao?.abort()
})

function escolher(escolhido: File | undefined) {
  if (!escolhido) return
  if (arquivoAceito(escolhido)) {
    arquivo.value = escolhido
    etapa.value = 'arquivo'
  } else {
    arquivo.value = null
    recusado.value = escolhido.name
    etapa.value = 'erro'
  }
}

function aoEscolher(evento: Event) {
  const campo = evento.target as HTMLInputElement
  escolher(campo.files?.[0])
  campo.value = ''
}

function aoSoltar(evento: DragEvent) {
  escolher(evento.dataTransfer?.files[0])
}

async function validar() {
  if (!arquivo.value) return
  etapa.value = 'validando'
  linhas.value = 0
  validacao = new AbortController()
  try {
    previa.value = await validarImportacao((n) => (linhas.value = n), validacao.signal)
    etapa.value = 'previa'
  } catch {
    // Cancelada: a janela fechou ou o arquivo foi removido.
  }
}

function removerArquivo() {
  validacao?.abort()
  reiniciar()
}

async function confirmar() {
  if (!previa.value || confirmando.value) return
  confirmando.value = true
  try {
    resultado.value = await confirmarImportacao(previa.value)
    etapa.value = 'resultado'
  } finally {
    confirmando.value = false
  }
}

function baixar(nome: string) {
  avisar('Download iniciado', `${nome}. Demonstração.`, undefined, 'info')
}

const progresso = computed(() => `${Math.round((linhas.value / registros) * 100)}%`)
</script>

<template>
  <JanelaFigma
    :aberta="aberta && etapa !== 'resultado'"
    titulo="Importar associados"
    :subtitulo="SUBTITULOS[etapa]"
    :largura="etapa === 'previa' ? 640 : 600"
    :espaco="14"
    @fechar="aberta = false"
  >
    <input
      ref="seletor"
      type="file"
      accept=".csv,.xlsx"
      class="visualmente-oculto"
      tabindex="-1"
      aria-hidden="true"
      @change="aoEscolher"
    />

    <div v-if="arquivo && etapa !== 'erro'" class="arquivo">
      <img :src="planilha19" alt="" />
      <span class="nome-arquivo">{{ arquivo.name }}</span>
      <span class="registros">{{ registros }} registros</span>
      <button
        type="button"
        class="remover"
        :aria-label="`Remover ${arquivo.name}`"
        @click="removerArquivo"
      >
        <img :src="remover17" alt="" />
      </button>
    </div>
    <label
      v-else
      class="area-envio"
      :class="{ erro: etapa === 'erro' }"
      @dragover.prevent
      @drop.prevent="aoSoltar"
    >
      <input
        type="file"
        accept=".csv,.xlsx"
        class="visualmente-oculto"
        aria-describedby="formatos-importacao"
        @change="aoEscolher"
      />
      <img :src="etapa === 'erro' ? alerta31 : upload31" alt="" />
      <strong>
        {{
          etapa === 'erro'
            ? 'Formato não suportado. Envie um arquivo .csv ou .xlsx.'
            : 'Arraste o arquivo aqui ou clique para selecionar'
        }}
      </strong>
      <span id="formatos-importacao">.csv ou .xlsx — até 5 MB</span>
    </label>

    <template v-if="etapa === 'arquivo' || etapa === 'erro'">
      <AvisoCaixa v-if="etapa === 'erro'" tom="erro" suave>
        Não foi possível ler “{{ recusado }}”. Envie um arquivo .csv ou .xlsx com até 5 MB. Nenhum
        cadastro foi alterado.
      </AvisoCaixa>
      <button type="button" class="link-baixar" @click="baixar('Modelo de importação (.xlsx)')">
        <img :src="baixar18" alt="" />
        Baixar modelo .xlsx
      </button>
      <AvisoCaixa v-if="etapa === 'arquivo'" tom="neutro" suave>
        Use o modelo para garantir as colunas: tipo, nome/razão social, CPF/CNPJ, responsável,
        telefone e e-mail.
      </AvisoCaixa>
    </template>

    <div v-else-if="etapa === 'validando'" class="validando" role="status">
      <img :src="carregando34" alt="" />
      <strong>Validando campos e possíveis duplicidades…</strong>
      <span
        class="barra"
        role="progressbar"
        aria-label="Linhas verificadas"
        :aria-valuenow="linhas"
        aria-valuemin="0"
        :aria-valuemax="registros"
      >
        <span :style="{ width: progresso }" />
      </span>
      <span class="contagem">{{ linhas }} de {{ registros }} linhas verificadas</span>
    </div>

    <template v-else-if="etapa === 'previa' && previa">
      <div class="resumo">
        <div class="cartao-resumo cartao-resumo--validos">
          <strong>{{ previa.validos }}</strong>
          <span>Registros válidos</span>
        </div>
        <div class="cartao-resumo cartao-resumo--erros">
          <strong>{{ previa.erros }}</strong>
          <span>Com erros</span>
        </div>
        <div class="cartao-resumo cartao-resumo--duplicidades">
          <strong>{{ previa.duplicidades }}</strong>
          <span>Possíveis duplicidades</span>
        </div>
      </div>
      <h3 class="titulo-ocorrencias">Ocorrências</h3>
      <ul class="ocorrencias">
        <li v-for="o in previa.ocorrencias" :key="o.linha">
          <img :src="o.tipo === 'ERRO' ? pontoErro : pontoAlerta" alt="" />
          <strong>Linha {{ o.linha }}</strong>
          <span class="descricao">— {{ o.descricao }}</span>
          <span class="tag" :class="o.tipo === 'ERRO' ? 'tag--erro' : 'tag--duplicidade'">
            {{ o.tipo === 'ERRO' ? 'Erro' : 'Possível duplicidade' }}
          </span>
        </li>
      </ul>
      <button
        type="button"
        class="link-baixar link-baixar--pequeno"
        @click="baixar('Relatório de ocorrências (.csv)')"
      >
        <img :src="baixar17" alt="" />
        Baixar relatório de ocorrências (.csv)
      </button>
      <AvisoCaixa tom="neutro" suave>
        Cadastros existentes não serão sobrescritos. Linhas com erro não são importadas e
        duplicidades ficam listadas para revisão manual.
      </AvisoCaixa>
    </template>

    <template #rodape>
      <span v-if="etapa === 'previa' && previa" class="resumo-rodape">
        Serão importados {{ previa.validos }} registros.
      </span>
      <span class="espaco" />
      <BotaoAcao @click="aberta = false">Cancelar</BotaoAcao>
      <BotaoAcao
        v-if="etapa === 'arquivo'"
        variante="primario"
        :icone="check19"
        :desabilitado="!arquivo"
        @click="validar"
      >
        Validar arquivo
      </BotaoAcao>
      <BotaoAcao
        v-else-if="etapa === 'erro'"
        variante="primario"
        :icone="atualizar19"
        @click="seletor?.click()"
      >
        Selecionar outro arquivo
      </BotaoAcao>
      <BotaoAcao
        v-else-if="etapa === 'validando'"
        variante="primario"
        :icone="carregando18"
        aria-disabled="true"
      >
        Validando…
      </BotaoAcao>
      <BotaoAcao v-else variante="primario" :icone="check19" @click="confirmar">
        Confirmar importação
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="aberta && etapa === 'resultado'"
    titulo="Importação concluída"
    :largura="560"
    :espaco="14"
    @fechar="aberta = false"
  >
    <template v-if="resultado">
      <AvisoCaixa tom="sucesso" suave>
        {{ resultado.importados }} associados importados com situação inicial “Em contratação”.
        Resultado demonstrativo.
      </AvisoCaixa>
      <dl class="totais">
        <div>
          <dt>Importados</dt>
          <dd class="total--destaque">{{ resultado.importados }}</dd>
        </div>
        <div>
          <dt>Não importados (erros)</dt>
          <dd class="total--erro">{{ resultado.naoImportados }}</dd>
        </div>
        <div>
          <dt>Duplicidades para revisão manual</dt>
          <dd class="total--duplicidade">{{ resultado.duplicidades }}</dd>
        </div>
      </dl>
      <button
        type="button"
        class="link-baixar link-baixar--pequeno"
        @click="baixar('Relatório da importação')"
      >
        <img :src="baixar17" alt="" />
        Baixar relatório da importação
      </button>
    </template>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao :para="{ name: 'pendencias', query: { categoria: 'duplicidade' } }">
        Revisar duplicidades
      </BotaoAcao>
      <BotaoAcao variante="primario" :icone="check19" @click="aberta = false">Concluir</BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.espaco {
  flex: 1 0 0;
}

.area-envio {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 0;
  border: 1.5px dashed var(--cor-destaque-borda);
  border-radius: 10px;
  background: var(--cor-area-envio);
  cursor: pointer;
}

.area-envio:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.area-envio.erro {
  border-color: var(--cor-erro-icone);
  background: var(--cor-erro-fundo);
}

.area-envio img {
  display: block;
}

.area-envio strong {
  color: var(--cor-texto);
  font-size: 15px;
  font-weight: 500;
}

.area-envio.erro strong {
  color: var(--cor-erro-icone);
}

.area-envio span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.arquivo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie-2);
}

.arquivo img {
  display: block;
  flex-shrink: 0;
}

.nome-arquivo {
  flex: 1 0 0;
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.registros {
  color: var(--cor-texto-2);
  font-size: 12px;
  white-space: nowrap;
}

.remover {
  display: inline-flex;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.link-baixar {
  display: inline-flex;
  align-items: center;
  align-self: flex-start;
  gap: 8px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque);
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
  text-decoration: underline;
  cursor: pointer;
}

.link-baixar img {
  display: block;
}

.validando {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 16px 0;
}

.validando img {
  display: block;
}

.validando strong {
  font-size: 14px;
  font-weight: 500;
}

.barra {
  display: flex;
  width: 420px;
  max-width: 100%;
  height: 8px;
  overflow: hidden;
  border-radius: 4px;
  background: var(--cor-superficie-2);
}

.barra span {
  border-radius: 4px;
  background: var(--cor-destaque);
  transition: width 0.08s linear;
}

.contagem {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.resumo {
  display: flex;
  gap: 10px;
}

.cartao-resumo {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  padding: 12px 14px;
  border: 1px solid;
  border-radius: 8px;
  white-space: nowrap;
}

.cartao-resumo strong {
  font-size: 24px;
  font-weight: 700;
}

.cartao-resumo span {
  color: var(--cor-texto);
  font-size: 12px;
}

.cartao-resumo--validos {
  border-color: var(--cor-destaque);
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque);
}

.cartao-resumo--erros {
  border-color: var(--cor-erro-icone);
  background: var(--cor-erro-fundo);
  color: var(--cor-erro-icone);
}

.cartao-resumo--duplicidades {
  border-color: var(--cor-alerta);
  background: var(--cor-alerta-suave);
  color: var(--cor-alerta);
}

.titulo-ocorrencias {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

/* As linhas encostam umas nas outras: o intervalo de 14 px do corpo vem de cada uma. */
.ocorrencias {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.ocorrencias li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 0;
  border-bottom: 1px solid var(--cor-borda);
  font-size: 13px;
}

.ocorrencias li:last-child {
  border-bottom: none;
}

.ocorrencias img {
  display: block;
  flex-shrink: 0;
}

.ocorrencias strong {
  font-weight: 500;
  white-space: nowrap;
}

.descricao {
  flex: 1 0 0;
  min-width: 0;
}

.tag {
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}

.tag--erro {
  color: var(--cor-erro-icone);
}

.tag--duplicidade,
.total--duplicidade {
  color: var(--cor-duplicidade);
}

.resumo-rodape {
  color: var(--cor-texto-2);
  font-size: 13px;
}

.totais {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
}

.totais div {
  display: flex;
  align-items: center;
  padding: 9px 0;
  border-bottom: 1px solid var(--cor-borda);
}

.totais dt {
  flex: 1 0 0;
  font-size: 14px;
}

.totais dd {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
}

.total--destaque {
  color: var(--cor-destaque);
}

.total--erro {
  color: var(--cor-erro-icone);
}
</style>
