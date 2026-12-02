<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import atualizar19 from '@/shared/assets/figma/atualizar-19-texto.svg'
import atualizar19Branco from '@/shared/assets/figma/atualizar-19-branco.svg'
import check19 from '@/shared/assets/figma/check-19-branco.svg'
import olho19 from '@/shared/assets/figma/olho-19-texto.svg'
import seta19 from '@/shared/assets/figma/seta-direita-19-branco.svg'
import upload19 from '@/shared/assets/figma/upload-19-branco.svg'
import upload29 from '@/shared/assets/figma/upload-29-destaque-forte.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { concluirImportacaoDemo, ucsCadastradas } from './faturas.mock'
import LinhaArquivo, { type EstadoArquivo } from './LinhaArquivo.vue'

/**
 * Importar faturas (IM-01 a IM-07, lidos pelo MCP figma e pelo PDF da prancha): seleção dos
 * arquivos, processamento, resultado do lote e a janela de cada item (UC não localizada, possível
 * duplicidade, arquivo ilegível, fatura importada). Não há backend: o navegador só confere o tipo
 * do arquivo (PDF ou XML); a extração e o resultado seguem o lote do protótipo, na ordem dos arquivos,
 * e "Ver faturas importadas" acrescenta as faturas de 10/2026 do protótipo (FA-06).
 */
const aberta = defineModel<boolean>('aberta', { required: true })
const emit = defineEmits<{ concluida: [ids: number[], pendentes: number] }>()
const router = useRouter()

interface Item {
  nome: string
  meta: string
  estado: EstadoArquivo
  mensagem?: string
  /** Mensagem durante o processamento (IM-02) e a final do lote (IM-03). */
  processando?: string
  final?: string
  resultado?: EstadoArquivo
}
type Etapa = 'arquivos' | 'processando' | 'resultado'
const etapa = ref<Etapa>('arquivos')
const itens = ref<Item[]>([])
const entrada = ref<HTMLInputElement | null>(null)
const arrastando = ref(false)
let relogio: ReturnType<typeof setInterval> | undefined

/** O lote do protótipo (IM-02 e IM-03), na ordem dos arquivos aceitos. */
const CENARIO: Pick<Item, 'processando' | 'final' | 'resultado'>[] = [
  {
    processando: 'UC 6***1510 · Energisa MS · 10/2026',
    final: 'Importada · conferida automaticamente',
    resultado: 'PROCESSADO',
  },
  {
    processando: 'UC 6***7342 · Energisa MS · 10/2026',
    final: 'Importada · conferida automaticamente',
    resultado: 'PROCESSADO',
  },
  {
    processando: 'UC 6***2210 · 10/2026 · compensação não identificada',
    final: 'Importada · compensação não identificada (conferir)',
    resultado: 'PROCESSADO',
  },
  { final: 'UC 6***9930 não localizada no cadastro', resultado: 'PENDENTE' },
  { final: 'Mesmo conteúdo da FAT-2609-0471 · não sobrescrito', resultado: 'DUPLICIDADE' },
]
const aceito = (nome: string) => /\.(pdf|xml)$/i.test(nome)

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
    estado: 'AGUARDANDO_ENVIO' as EstadoArquivo,
  }))
  itens.value = [...itens.value, ...novos]
}
function soltar(e: DragEvent) {
  arrastando.value = false
  adicionar(e.dataTransfer?.files ?? null)
}

function importar() {
  let aceitos = 0
  itens.value = itens.value.map((i) => {
    if (!aceito(i.nome))
      return {
        ...i,
        estado: 'AGUARDANDO',
        resultado: 'FALHA',
        final: 'Arquivo ilegível ou formato inválido',
      }
    const c = CENARIO[aceitos++ % CENARIO.length]!
    return { ...i, estado: 'AGUARDANDO', ...c }
  })
  etapa.value = 'processando'
  let atual = 0
  relogio = setInterval(() => {
    const item = itens.value[atual]
    if (!item) {
      clearInterval(relogio)
      etapa.value = 'resultado'
      itens.value = itens.value.map((i) => ({ ...i, estado: i.resultado!, mensagem: i.final }))
      return
    }
    if (item.estado === 'AGUARDANDO') {
      item.estado = 'EXTRAINDO'
    } else {
      item.estado = item.resultado === 'PROCESSADO' ? 'PROCESSADO' : item.resultado!
      item.mensagem = item.processando ?? item.final
      atual++
    }
  }, 350)
}
onBeforeUnmount(() => clearInterval(relogio))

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
  clearInterval(relogio)
  etapa.value = 'arquivos'
  itens.value = []
  detalhe.value = null
}
watch(aberta, (v) => {
  if (v) reiniciar()
})
function fechar() {
  aberta.value = false
}

function verFaturas() {
  const novas = concluirImportacaoDemo()
  emit(
    'concluida',
    novas.map((f) => f.id),
    novas.filter((f) => f.conferencia === 'PENDENTE').length + contar('PENDENTE'),
  )
  fechar()
}
function tentarFalhas() {
  itens.value = itens.value.map((i) =>
    i.estado === 'FALHA' ? { ...i, estado: 'AGUARDANDO_ENVIO', mensagem: undefined } : i,
  )
  itens.value = itens.value.filter((i) => i.estado !== 'AGUARDANDO_ENVIO' || aceito(i.nome))
  etapa.value = 'arquivos'
}

// IM-04 a IM-07: a janela do item clicado no resultado.
const detalhe = ref<Item | null>(null)
const opcaoDuplicidade = ref<'descartar' | 'segunda-via'>('descartar')
const ucEscolhida = ref('')
const ucs = ucsCadastradas()
function resolver(mudancas: Partial<Item>) {
  const alvo = detalhe.value
  if (alvo) Object.assign(alvo, mudancas)
  detalhe.value = null
}
function removerDoLote() {
  const alvo = detalhe.value
  if (alvo) itens.value = itens.value.filter((i) => i !== alvo)
  detalhe.value = null
}
function tentarDeNovo() {
  detalhe.value = null
  tentarFalhas()
}
function verFatura() {
  detalhe.value = null
  verFaturas()
}
function confirmarDuplicidade() {
  if (opcaoDuplicidade.value === 'descartar')
    resolver({ estado: 'DUPLICIDADE', mensagem: 'Descartado · mesmo conteúdo já importado' })
  else resolver({ estado: 'PROCESSADO', mensagem: 'Registrada como segunda via (v2)' })
}
function vincularUc() {
  const uc = ucs.find((u) => u.uc === ucEscolhida.value)
  if (uc) resolver({ estado: 'PROCESSADO', mensagem: `Vinculada à UC ${uc.uc} · ${uc.associado}` })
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
          Formatos de referência: PDF ou XML da concessionária (sujeito à confirmação do suporte).
          Várias UCs no mesmo lote.
        </span>
        <input
          ref="entrada"
          class="visualmente-oculto"
          type="file"
          multiple
          accept=".pdf,.xml,application/pdf,text/xml"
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
        Você pode fechar esta janela: o processamento continua e o resultado fica em Faturas.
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
        Importação concluída não significa cobrança emitida. Os itens válidos já estão em Faturas.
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
          <dd>6***9930</dd>
          <dt>Concessionária</dt>
          <dd>Energisa MS</dd>
          <dt>Competência</dt>
          <dd>10/2026</dd>
          <dt>Titular no arquivo</dt>
          <dd>Nome mascarado (não usado para cadastro)</dd>
        </dl>
        <label class="vincular">
          <span class="visualmente-oculto">Vincular a uma UC já cadastrada</span>
          <select v-model="ucEscolhida" @change="vincularUc">
            <option value="" disabled>Vincular a uma UC já cadastrada…</option>
            <option v-for="u in ucs" :key="u.uc" :value="u.uc">
              {{ u.uc }} · {{ u.associado }}
            </option>
          </select>
        </label>
        <AvisoCaixa tom="alerta" suave>
          A UC não é cadastrada automaticamente. Cadastre-a no associado correspondente e
          reprocesse, ou mantenha o item pendente.
        </AvisoCaixa>
      </template>
      <template v-else-if="detalhe.estado === 'DUPLICIDADE'">
        <p class="texto">
          Já existe fatura para a UC 6***4471 na competência 09/2026 (FAT-2609-0471 · v1), usada na
          cobrança COB-10514.
        </p>
        <label class="opcao" :class="{ marcada: opcaoDuplicidade === 'descartar' }">
          <input v-model="opcaoDuplicidade" type="radio" value="descartar" />
          <span>
            <strong>Descartar este arquivo</strong>
            <span>O conteúdo é idêntico ao já importado (mesmo arquivo).</span>
          </span>
        </label>
        <label class="opcao" :class="{ marcada: opcaoDuplicidade === 'segunda-via' }">
          <input v-model="opcaoDuplicidade" type="radio" value="segunda-via" />
          <span>
            <strong>Registrar como segunda via (nova versão)</strong>
            <span>
              Use quando a concessionária emitiu uma revisão. A v1 é preservada e a cobrança emitida
              não muda.
            </span>
          </span>
        </label>
        <AvisoCaixa tom="info" suave>Nenhuma fatura existente é sobrescrita.</AvisoCaixa>
      </template>
      <template v-else-if="detalhe.estado === 'FALHA'">
        <AvisoCaixa tom="erro" suave>
          Não foi possível ler o arquivo. Os demais itens do lote não foram afetados.
        </AvisoCaixa>
        <p class="ajuda">Envie o PDF ou XML original da concessionária e tente novamente.</p>
      </template>
      <template v-else-if="detalhe.estado === 'PROCESSADO'">
        <AvisoCaixa tom="sucesso" suave>
          FAT-2610-0151 importada e conferida. A cobrança Em Conta ainda não foi gerada.
        </AvisoCaixa>
      </template>
    </template>
    <template #rodape>
      <template v-if="detalhe?.estado === 'PENDENTE'">
        <BotaoAcao :icone="olho19" @click="detalhe = null">Ver arquivo</BotaoAcao>
        <span class="espaco" />
        <BotaoAcao variante="texto" @click="detalhe = null">Manter pendente</BotaoAcao>
        <BotaoAcao variante="primario" @click="router.push({ name: 'associados' })">
          Abrir Associados
        </BotaoAcao>
      </template>
      <template v-else-if="detalhe?.estado === 'DUPLICIDADE'">
        <span class="espaco" />
        <BotaoAcao @click="detalhe = null">Cancelar</BotaoAcao>
        <BotaoAcao variante="primario" :icone="check19" @click="confirmarDuplicidade">
          Confirmar
        </BotaoAcao>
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
        <BotaoAcao variante="primario" :icone="seta19" @click="verFatura">Ver fatura</BotaoAcao>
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
