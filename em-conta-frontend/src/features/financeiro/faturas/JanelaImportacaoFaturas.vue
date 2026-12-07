<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { useHttpClient } from '@/app/injection'
import { describeApiError } from '@/shared/api/errors'
import atualizar19 from '@/shared/assets/figma/atualizar-19-texto.svg'
import atualizar19Branco from '@/shared/assets/figma/atualizar-19-branco.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import seta19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'
import upload29 from '@/shared/assets/figma/upload-29-destaque-forte.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { buscarUcs, importarLote, ligarUcArquivo, type ArquivoLote } from './faturas-api'
import LinhaArquivo, { type EstadoArquivo } from './LinhaArquivo.vue'

/**
 * Importar faturas (IM-01 a IM-07, lidos pelo MCP figma e pelo PDF da prancha): seleção dos
 * arquivos, envio do lote à API (POST /faturas/lotes) e o resultado com o estado de cada arquivo
 * (decisão provisória de 06/12/2026). A UC é localizada pelo campo "Número da UC"; sem UC única, o
 * arquivo fica pendente e pode ser ligado a uma UC cadastrada. Importado não é fatura registrada:
 * segue para a conferência. Só PDF (o layout comprovado é o DANF3E da Energisa MS).
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ concluida: [importadas: number, comAtencao: number] }>()
const router = useRouter()
const http = useHttpClient()

interface Item {
  nome: string
  meta: string
  arquivo: File
  estado: EstadoArquivo
  mensagem?: string
  resultado?: ArquivoLote
}
type Etapa = 'arquivos' | 'processando' | 'resultado'
const etapa = ref<Etapa>('arquivos')
const itens = ref<Item[]>([])
const entrada = ref<HTMLInputElement | null>(null)
const arrastando = ref(false)
const lote = ref<number | null>(null)
const erroEnvio = ref('')

function tamanho(bytes: number) {
  return bytes >= 1024 * 1024
    ? `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`
    : `${Math.max(1, Math.round(bytes / 1024))} KB`
}
function adicionar(lista: FileList | null) {
  if (!lista) return
  const novos = [...lista].map((f) => ({
    nome: f.name,
    meta: `${(f.name.split('.').pop() ?? '').toUpperCase()} · ${tamanho(f.size)}`,
    arquivo: f,
    estado: 'AGUARDANDO_ENVIO' as EstadoArquivo,
  }))
  itens.value = [...itens.value, ...novos]
}
function soltar(e: DragEvent) {
  arrastando.value = false
  adicionar(e.dataTransfer?.files ?? null)
}

const ESTADO: Record<ArquivoLote['situacao'], EstadoArquivo> = {
  IMPORTADO: 'PROCESSADO',
  REPETIDO: 'DUPLICIDADE',
  JA_REGISTRADO: 'DUPLICIDADE',
  UC_NAO_LOCALIZADA: 'PENDENTE',
  FALHA: 'FALHA',
}
function mensagem(a: ArquivoLote) {
  if (a.situacao === 'IMPORTADO') return 'Importada · aguardando conferência'
  return a.mensagem ?? ''
}
function aplicarResultado(arquivos: ArquivoLote[]) {
  itens.value = itens.value.map((item, n) => {
    const a = arquivos.find((x) => x.ordem === n + 1)
    return a ? { ...item, estado: ESTADO[a.situacao], mensagem: mensagem(a), resultado: a } : item
  })
}

async function importar() {
  erroEnvio.value = ''
  itens.value = itens.value.map((i) => ({ ...i, estado: 'EXTRAINDO', mensagem: undefined }))
  etapa.value = 'processando'
  try {
    const r = await importarLote(
      http,
      itens.value.map((i) => i.arquivo),
    )
    lote.value = r.id
    aplicarResultado(r.arquivos)
    etapa.value = 'resultado'
  } catch (erro) {
    erroEnvio.value = describeApiError(erro)
    itens.value = itens.value.map((i) => ({ ...i, estado: 'AGUARDANDO_ENVIO' }))
    etapa.value = 'arquivos'
  }
}

const processados = computed(
  () => itens.value.filter((i) => !['AGUARDANDO', 'EXTRAINDO'].includes(i.estado)).length,
)
const contar = (e: EstadoArquivo) => itens.value.filter((i) => i.estado === e).length
const RESUMO = computed(() => [
  { rotulo: 'Arquivos', valor: itens.value.length },
  { rotulo: 'Importados', valor: contar('PROCESSADO') },
  { rotulo: 'Pendentes', valor: contar('PENDENTE') },
  { rotulo: 'Duplicidade', valor: contar('DUPLICIDADE') },
  { rotulo: 'Falhas', valor: contar('FALHA') },
])

function reiniciar() {
  etapa.value = 'arquivos'
  itens.value = []
  detalhe.value = null
  lote.value = null
  erroEnvio.value = ''
}
watch(aberta, (v) => {
  if (v) reiniciar()
})
function fechar() {
  aberta.value = false
}

function verFaturas() {
  emit('concluida', contar('PROCESSADO'), contar('PENDENTE') + contar('FALHA'))
  fechar()
}
/** "Tentar novamente as falhas": volta à seleção só com os arquivos que falharam. */
function tentarFalhas() {
  itens.value = itens.value
    .filter((i) => i.estado === 'FALHA')
    .map((i) => ({ ...i, estado: 'AGUARDANDO_ENVIO', mensagem: undefined, resultado: undefined }))
  etapa.value = 'arquivos'
}

// IM-04 a IM-07: a janela do item clicado no resultado.
const detalhe = ref<Item | null>(null)
const buscaUc = ref('')
const ucs = useQuery({
  queryKey: computed(() => ['faturas', 'ucs', buscaUc.value.trim()]),
  queryFn: () => buscarUcs(http, buscaUc.value),
  enabled: computed(() => !!detalhe.value && buscaUc.value.trim().length >= 2),
})
const ucEscolhida = ref('')
const erroVinculo = ref('')
watch(detalhe, () => {
  buscaUc.value = ''
  ucEscolhida.value = ''
  erroVinculo.value = ''
})
function removerDoLote() {
  const alvo = detalhe.value
  if (alvo) itens.value = itens.value.filter((i) => i !== alvo)
  detalhe.value = null
}
function tentarDeNovo() {
  detalhe.value = null
  tentarFalhas()
}
async function vincularUc() {
  const alvo = detalhe.value
  if (!alvo?.resultado || !lote.value || !ucEscolhida.value) return
  try {
    const r = await ligarUcArquivo(
      http,
      lote.value,
      alvo.resultado.id,
      alvo.resultado.versao,
      Number(ucEscolhida.value),
    )
    aplicarResultado(r.arquivos)
    detalhe.value = null
  } catch (erro) {
    erroVinculo.value = describeApiError(erro)
  }
}
function abrirConferencia() {
  const a = detalhe.value?.resultado
  if (!a?.importacaoId || !a.ucId || !a.associadoId) return
  fechar()
  void router.push({
    name: 'fatura-importacao',
    params: { associadoId: a.associadoId, ucId: a.ucId, importacaoId: a.importacaoId },
  })
}
const titulos: Partial<Record<EstadoArquivo, string>> = {
  PENDENTE: 'UC não localizada',
  DUPLICIDADE: 'Possível duplicidade',
  FALHA: 'Arquivo não processado',
  PROCESSADO: 'Fatura importada',
}
</script>

<template>
  <JanelaFigma
    :aberta="aberta"
    :titulo="
      etapa === 'arquivos'
        ? 'Importar faturas'
        : etapa === 'processando'
          ? 'Importando faturas'
          : 'Resultado da importação'
    "
    :largura="780"
    :espaco="12"
    @fechar="fechar"
  >
    <template v-if="etapa === 'arquivos'">
      <label
        class="area-envio"
        :class="{ arrastando }"
        @dragover.prevent="arrastando = true"
        @dragleave="arrastando = false"
        @drop.prevent="soltar"
      >
        <img :src="upload29" alt="" width="28.8" height="28.8" />
        <span class="chamada">Arraste os arquivos ou <span class="selecione">selecione</span></span>
        <span class="formatos">
          PDF da concessionária (até 20 por envio). Várias UCs no mesmo lote.
        </span>
        <input
          ref="entrada"
          class="visualmente-oculto"
          type="file"
          multiple
          accept=".pdf,application/pdf"
          aria-label="Selecionar arquivos de fatura"
          @change="adicionar(($event.target as HTMLInputElement).files)"
        />
      </label>
      <template v-if="itens.length">
        <p class="contagem">
          {{ itens.length }}
          {{ itens.length === 1 ? 'arquivo selecionado' : 'arquivos selecionados' }}
        </p>
        <LinhaArquivo
          v-for="(i, n) in itens"
          :key="`${i.nome}-${n}`"
          :nome="i.nome"
          :meta="i.meta"
          :estado="i.estado"
          remover
          @remover="itens.splice(n, 1)"
        />
      </template>
      <AvisoCaixa v-if="erroEnvio" tom="erro" suave>{{ erroEnvio }}</AvisoCaixa>
      <AvisoCaixa tom="info" suave>
        A UC, a concessionária e a competência são identificadas em cada arquivo. Nenhum associado
        ou UC é cadastrado automaticamente.
      </AvisoCaixa>
    </template>

    <template v-else-if="etapa === 'processando'">
      <div class="progresso" role="status">
        <span>{{ processados }} de {{ itens.length }} arquivos processados</span>
        <span class="barra"
          ><span :style="{ width: `${(processados / itens.length) * 100}%` }"
        /></span>
      </div>
      <LinhaArquivo
        v-for="(i, n) in itens"
        :key="`${i.nome}-${n}`"
        :nome="i.nome"
        :meta="i.meta"
        :estado="i.estado"
        :mensagem="i.mensagem"
      />
      <AvisoCaixa tom="info" suave>
        Os arquivos estão sendo lidos. O resultado fica em Faturas mesmo se a janela for fechada.
      </AvisoCaixa>
    </template>

    <template v-else>
      <div class="resumo">
        <span v-for="r in RESUMO" :key="r.rotulo" class="total">
          <span>{{ r.rotulo }}</span>
          <strong>{{ r.valor }}</strong>
        </span>
      </div>
      <LinhaArquivo
        v-for="(i, n) in itens"
        :key="`${i.nome}-${n}`"
        :nome="i.nome"
        :meta="i.meta"
        :estado="i.estado"
        :mensagem="i.mensagem"
        abrir
        @abrir="detalhe = i"
      />
      <AvisoCaixa tom="info" suave>
        Importação concluída não significa fatura registrada: os itens importados seguem para a
        conferência em Faturas.
      </AvisoCaixa>
    </template>

    <template #rodape>
      <template v-if="etapa === 'arquivos'">
        <span class="espaco" />
        <BotaoAcao @click="fechar">Cancelar</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="upload19"
          :desabilitado="!itens.length"
          @click="importar"
        >
          Importar {{ itens.length }} {{ itens.length === 1 ? 'arquivo' : 'arquivos' }}
        </BotaoAcao>
      </template>
      <template v-else-if="etapa === 'processando'">
        <span class="espaco" />
        <BotaoAcao @click="fechar">Fechar</BotaoAcao>
      </template>
      <template v-else>
        <BotaoAcao v-if="contar('FALHA')" :icone="atualizar19" @click="tentarFalhas">
          Tentar novamente as falhas ({{ contar('FALHA') }})
        </BotaoAcao>
        <span class="espaco" />
        <BotaoAcao variante="primario" :icone="seta19" @click="verFaturas">
          Ver faturas importadas
        </BotaoAcao>
      </template>
    </template>
  </JanelaFigma>

  <JanelaFigma
    :aberta="!!detalhe"
    :titulo="detalhe ? (titulos[detalhe.estado] ?? 'Arquivo') : ''"
    :largura="detalhe?.estado === 'DUPLICIDADE' ? 660 : detalhe?.estado === 'PENDENTE' ? 640 : 600"
    :espaco="12"
    @fechar="detalhe = null"
  >
    <template v-if="detalhe">
      <LinhaArquivo
        :nome="detalhe.nome"
        :meta="detalhe.meta"
        :estado="detalhe.estado"
        :mensagem="detalhe.mensagem"
      />
      <template v-if="detalhe.estado === 'PENDENTE'">
        <dl class="dados-arquivo">
          <dt>UC no arquivo</dt>
          <dd>{{ detalhe.resultado?.ucDocumento ?? 'Não lida' }}</dd>
        </dl>
        <CampoEntrada
          v-model="buscaUc"
          rotulo="Vincular a uma UC já cadastrada"
          placeholder="Número, titular ou CPF/CNPJ"
          :maximo="100"
        />
        <label class="vincular">
          <span class="visualmente-oculto">UC encontrada</span>
          <select v-model="ucEscolhida">
            <option value="" disabled>
              {{ buscaUc.trim().length >= 2 ? 'Escolha a UC…' : 'Busque a UC acima…' }}
            </option>
            <option v-for="u in ucs.data.value ?? []" :key="u.id" :value="String(u.id)">
              {{ u.numero }} · {{ u.associadoNome }}
            </option>
          </select>
        </label>
        <AvisoCaixa v-if="erroVinculo" tom="erro" suave>{{ erroVinculo }}</AvisoCaixa>
        <AvisoCaixa tom="alerta" suave>
          A UC não é cadastrada automaticamente. Cadastre-a no associado correspondente e vincule
          este arquivo, ou mantenha o item pendente em Faturas.
        </AvisoCaixa>
      </template>
      <template v-else-if="detalhe.estado === 'DUPLICIDADE'">
        <p class="texto">{{ detalhe.mensagem }}</p>
        <AvisoCaixa tom="info" suave>
          Nenhuma fatura existente é sobrescrita. Uma segunda via (arquivo diferente para a mesma UC
          e competência) é registrada na conferência da importação.
        </AvisoCaixa>
      </template>
      <template v-else-if="detalhe.estado === 'FALHA'">
        <AvisoCaixa tom="erro" suave>
          {{ detalhe.mensagem || 'Não foi possível ler o arquivo.' }} Os demais itens do lote não
          foram afetados.
        </AvisoCaixa>
        <p class="ajuda">Envie o PDF original da concessionária e tente novamente.</p>
      </template>
      <template v-else-if="detalhe.estado === 'PROCESSADO'">
        <AvisoCaixa tom="sucesso" suave>
          Importada para a conferência. A fatura é registrada depois que os dados forem conferidos.
        </AvisoCaixa>
      </template>
    </template>
    <template #rodape>
      <template v-if="detalhe?.estado === 'PENDENTE'">
        <span class="espaco" />
        <BotaoAcao variante="texto" @click="detalhe = null">Manter pendente</BotaoAcao>
        <BotaoAcao
          variante="primario"
          :icone="check19"
          :desabilitado="!ucEscolhida"
          @click="vincularUc"
        >
          Vincular à UC
        </BotaoAcao>
      </template>
      <template v-else-if="detalhe?.estado === 'DUPLICIDADE'">
        <span class="espaco" />
        <BotaoAcao @click="detalhe = null">Fechar</BotaoAcao>
      </template>
      <template v-else-if="detalhe?.estado === 'FALHA'">
        <span class="espaco" />
        <BotaoAcao variante="texto" @click="removerDoLote">Remover do lote</BotaoAcao>
        <BotaoAcao variante="primario" :icone="atualizar19Branco" @click="tentarDeNovo">
          Tentar novamente
        </BotaoAcao>
      </template>
      <template v-else>
        <span class="espaco" />
        <BotaoAcao @click="detalhe = null">Fechar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="seta19" @click="abrirConferencia">
          Abrir conferência
        </BotaoAcao>
      </template>
    </template>
  </JanelaFigma>
</template>

<style scoped>
/* Área de envio (IM-01): verde-clara, borda tracejada, 22 px acima e abaixo, 6 px entre as linhas. */
.area-envio {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 22px 0;
  border: 1px dashed var(--cor-destaque-borda);
  border-radius: 12px;
  background: var(--cor-destaque-suave);
  cursor: pointer;
}

.area-envio.arrastando {
  border-color: var(--cor-destaque);
}

.area-envio img {
  display: block;
}

.chamada {
  color: var(--cor-texto-2);
  font-size: 14px;
}

.selecione {
  color: var(--cor-destaque-forte);
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
}

.formatos {
  color: var(--cor-texto-3);
  font-size: 12px;
}

.contagem {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.progresso {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 12px;
  font-weight: 600;
}

.progresso .barra {
  display: block;
  height: 6px;
  overflow: hidden;
  border-radius: 3px;
  background: var(--cor-superficie-2);
}

.progresso .barra span {
  display: block;
  height: 100%;
  background: var(--cor-destaque);
  transition: width 0.3s;
}

/* Resumo (IM-03): cinco totais em superfície-2, 10 × 12 px, rótulo de 12 px e número de 20 px Bold. */
.resumo {
  display: flex;
  gap: 10px;
}

.total {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--cor-superficie-2);
}

.total span {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.total strong {
  font-size: 20px;
  font-weight: 700;
}

.espaco {
  flex: 1 0 0;
}

.dados-arquivo {
  display: grid;
  grid-template-columns: 140px 1fr;
  gap: 6px 12px;
  margin: 0;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--cor-superficie-2);
  font-size: 12px;
}

.dados-arquivo dt {
  color: var(--cor-texto-2);
}

.dados-arquivo dd {
  margin: 0;
}

.vincular select {
  box-sizing: border-box;
  width: 100%;
  padding: 10px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 13px;
}

.texto,
.ajuda {
  margin: 0;
  font-size: 13px;
}

.ajuda {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.opcao {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  cursor: pointer;
}

.opcao.marcada {
  border-color: var(--cor-destaque-borda);
  background: var(--cor-destaque-suave);
}

.opcao input {
  margin: 2px 0 0;
  accent-color: var(--cor-destaque);
}

.opcao > span {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.opcao strong {
  font-size: 13px;
  font-weight: 500;
}

.opcao.marcada strong {
  color: var(--cor-destaque-forte);
}

.opcao > span > span {
  color: var(--cor-texto-2);
  font-size: 11px;
}
</style>
