<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import check20 from '@/shared/assets/figma/check-circulo-20-destaque.svg'
import contrato19 from '@/shared/assets/figma/contrato-19-branco.svg'
import relogio20 from '@/shared/assets/figma/relogio-20-texto2.svg'
import informacao18 from '@/shared/assets/figma/informacao-18-info.svg'
import AvisoCaixa from '@/shared/components/AvisoCaixa.vue'
import BotaoAcao from '@/shared/components/BotaoAcao.vue'
import CampoEntrada from '@/shared/components/CampoEntrada.vue'
import CampoEscolhaFiltro from '@/shared/components/CampoEscolhaFiltro.vue'
import JanelaFigma from '@/shared/components/JanelaFigma.vue'

import { useQuery } from '@tanstack/vue-query'

import { useHttpClient } from '@/app/injection'
import { disponivel, listarModelos } from '@/features/documentos/documentos-api'

import {
  CRITERIOS,
  MOTIVOS_PERDA,
  RESPONSAVEIS_FUNIL,
  rotuloEtapa,
  type Etapa,
  type Oportunidade,
} from './funil.mock'

/**
 * As janelas que mudam a etapa de uma oportunidade (OV-V04 a OV-V08 e OV-V10, pelo PDF com os
 * componentes de janela já lidos): atribuir e iniciar negociação, gerar contrato (pelo modelo
 * publicado em Documentos), marcar como perdido, registrar "Não se encaixa", nova tarefa e a
 * movimentação bloqueada. Uma janela por vez, escolhida por `janela`.
 */
export type JanelaEtapa =
  'atribuir' | 'contrato' | 'perdido' | 'nao-encaixa' | 'tarefa' | 'bloqueio'

const props = defineProps<{
  janela: JanelaEtapa | null
  oportunidade: Oportunidade | null
  destino?: Etapa
  motivo?: string | null
}>()
const emit = defineEmits<{
  fechar: []
  atribuir: [responsavel: string]
  contrato: [modelo: string]
  perdido: [motivo: string, observacao: string]
  naoEncaixa: [criterio: string, motivo: string]
  tarefa: [t: { titulo: string; responsavel: string; prazo: string; descricao: string }]
  gerarContrato: []
}>()

const responsavel = ref('Pedro Costa')
const modelo = ref('')
const motivoPerda = ref(MOTIVOS_PERDA[3]!)
const observacao = ref('')
const criterio = ref(CRITERIOS[0]!)
const justificativa = ref('')
const evidencia = ref<File | null>(null)
const titulo = ref('')
const prazo = ref('20/10/2026')
const descricao = ref('')
const tentou = ref(false)

// Modelos com versão disponível em Documentos (API); sem nenhum, a janela avisa.
const http = useHttpClient()
const disponiveis = useQuery({
  queryKey: ['documentos', 'lista', { disponiveis: true }],
  queryFn: () => listarModelos(http, { busca: '', tipos: [], situacao: 'DISPONIVEL' }),
})
const modelos = computed(() =>
  (disponiveis.data.value ?? []).map((m) => ({
    valor: String(m.id),
    rotulo: `${m.nome} · v${disponivel(m)?.numero ?? ''}`,
  })),
)
watch(
  () => props.janela,
  (j) => {
    if (!j) return
    tentou.value = false
    responsavel.value = props.oportunidade?.responsavel ?? 'Pedro Costa'
    modelo.value = modelos.value[0]?.valor ?? ''
    observacao.value = justificativa.value = titulo.value = descricao.value = ''
    evidencia.value = null
  },
)

const o = computed(() => props.oportunidade)
const checklist = computed(() => [
  { texto: 'Dados cadastrais e contato completos', ok: !!o.value?.cpf && o.value.cpf !== '—' },
  { texto: `Proposta ${o.value?.proposta?.codigo ?? ''} aceita`, ok: !!o.value?.proposta },
  { texto: 'Documentos do checklist PF conferidos', ok: !!o.value?.proposta },
  { texto: `UC ${o.value?.ucs[0]?.uc ?? ''} informada`, ok: !!o.value?.ucs.length },
])
const podeGerar = computed(() => checklist.value.every((c) => c.ok) && !!modelo.value)

function confirmarNaoEncaixa() {
  tentou.value = true
  if (!justificativa.value.trim() || !evidencia.value) return
  emit('naoEncaixa', criterio.value, justificativa.value.trim())
}
function salvarTarefa() {
  tentou.value = true
  if (!titulo.value.trim()) return
  emit('tarefa', {
    titulo: titulo.value.trim(),
    responsavel: responsavel.value,
    prazo: prazo.value,
    descricao: descricao.value.trim(),
  })
}
function escolherEvidencia(e: Event) {
  evidencia.value = (e.target as HTMLInputElement).files?.[0] ?? null
}
const opcoes = (lista: string[]) => lista.map((v) => ({ valor: v, rotulo: v }))
const contexto = computed(() =>
  o.value ? `${o.value.nome} · ${o.value.codigo} · ${rotuloEtapa(o.value.etapa)}` : '',
)
</script>

<template>
  <!-- OV-V04 -->
  <JanelaFigma
    :aberta="janela === 'atribuir'"
    titulo="Atribuir e iniciar negociação"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="responsavel"
      rotulo="Responsável comercial"
      formulario
      :opcoes="opcoes(RESPONSAVEIS_FUNIL)"
    />
    <p class="nota">
      Será registrado: autoria (João Lucas), data/hora e mudança para Em negociação.
    </p>
    <AvisoCaixa v-if="o?.conversa" tom="info" suave :icone="informacao18">
      Não altera o responsável nem a situação da {{ o.conversa }} no Atendimento.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="emit('atribuir', responsavel)"
        >Iniciar negociação</BotaoAcao
      >
    </template>
  </JanelaFigma>

  <!-- OV-V05 -->
  <JanelaFigma
    :aberta="janela === 'contrato'"
    titulo="Gerar contrato"
    :subtitulo="o ? `Conferência antes de gerar (${o.nome} · ${o.codigo})` : ''"
    :largura="560"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <ul class="checklist">
      <li v-for="c in checklist" :key="c.texto" :class="{ pendente: !c.ok }">
        <img :src="c.ok ? check20 : relogio20" alt="" width="20.4" height="20.4" />
        <span>{{ c.texto }}</span>
        <strong>{{ c.ok ? 'Concluído' : 'Pendente' }}</strong>
      </li>
    </ul>
    <div class="dupla">
      <CampoEscolhaFiltro
        v-model="modelo"
        rotulo="Modelo"
        formulario
        :opcoes="modelos.length ? modelos : [{ valor: '', rotulo: 'Nenhum modelo publicado' }]"
      />
      <CampoEscolhaFiltro
        :model-value="'signatarios'"
        rotulo="Signatários"
        formulario
        :opcoes="[
          { valor: 'signatarios', rotulo: `${o?.nome.split(' ')[0] ?? ''} + gestão Em Conta` },
        ]"
      />
    </div>
    <RouterLink :to="{ name: 'contrato-novo' }" class="link">
      Abrir fluxo completo de contrato (Novo contrato)
    </RouterLink>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      Gera o documento pelo modelo interno, preserva a versão usada e move para Pendente assinatura.
      Não é necessário cadastro prévio em Associados.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao
        variante="primario"
        :icone="contrato19"
        :desabilitado="!podeGerar"
        @click="emit('contrato', modelos.find((m) => m.valor === modelo)?.rotulo ?? modelo)"
      >
        Gerar documento
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V06 -->
  <JanelaFigma
    :aberta="janela === 'perdido'"
    titulo="Marcar como perdido"
    :subtitulo="contexto"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="motivoPerda"
      rotulo="Motivo"
      formulario
      obrigatorio
      :opcoes="opcoes(MOTIVOS_PERDA)"
    />
    <CampoEntrada
      v-model="observacao"
      rotulo="Observação"
      placeholder="Cliente informou proposta de concorrente."
    />
    <AvisoCaixa tom="alerta" suave>
      Propostas, conversas e histórico são preservados. Se houver solicitação de assinatura
      pendente, ela é cancelada pelo fluxo de contratos (com motivo). Contrato já assinado não pode
      ser tratado como desistência.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="perigo" @click="emit('perdido', motivoPerda, observacao.trim())">
        Confirmar perda
      </BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V07 -->
  <JanelaFigma
    :aberta="janela === 'nao-encaixa'"
    titulo="Registrar “Não se encaixa”"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEscolhaFiltro
      v-model="criterio"
      rotulo="Critério não atendido"
      formulario
      obrigatorio
      :opcoes="opcoes(CRITERIOS)"
    />
    <CampoEntrada
      v-model="justificativa"
      rotulo="Motivo"
      obrigatorio
      placeholder="Consumo médio de 120 kWh/mês nas últimas faturas."
      :erro="tentou && !justificativa.trim() ? 'Descreva o motivo.' : null"
    />
    <div class="evidencia">
      <span class="rotulo">Evidência *</span>
      <span v-if="evidencia" class="arquivo">
        <span>{{ evidencia.name }}</span>
        <small>{{ Math.max(1, Math.round(evidencia.size / 1024)) }} KB</small>
        <button type="button" class="link" @click="evidencia = null">Remover</button>
      </span>
      <label v-else class="escolher" :class="{ erro: tentou }">
        Anexar fatura ou documento
        <input type="file" class="visualmente-oculto" @change="escolherEvidencia" />
      </label>
    </div>
    <AvisoCaixa tom="info" suave :icone="informacao18">
      O contato e o histórico são preservados. Informação ausente não deve ser registrada como
      reprovação.
    </AvisoCaixa>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="confirmarNaoEncaixa">Confirmar</BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V08 -->
  <JanelaFigma
    :aberta="janela === 'tarefa'"
    titulo="Nova tarefa"
    :subtitulo="o ? `${o.nome} · ${o.codigo}` : ''"
    :largura="520"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <CampoEntrada
      v-model="titulo"
      rotulo="Título"
      obrigatorio
      placeholder="Confirmar data preferencial de vencimento"
      :erro="tentou && !titulo.trim() ? 'Informe o título da tarefa.' : null"
    />
    <div class="dupla">
      <CampoEscolhaFiltro
        v-model="responsavel"
        rotulo="Responsável"
        formulario
        :opcoes="opcoes(RESPONSAVEIS_FUNIL)"
      />
      <CampoEscolhaFiltro
        v-model="prazo"
        rotulo="Prazo"
        formulario
        :opcoes="opcoes(['20/10/2026', '21/10/2026', '22/10/2026', '23/10/2026', '26/10/2026'])"
      />
    </div>
    <CampoEntrada v-model="descricao" rotulo="Descrição" />
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Cancelar</BotaoAcao>
      <BotaoAcao variante="primario" @click="salvarTarefa">Salvar tarefa</BotaoAcao>
    </template>
  </JanelaFigma>

  <!-- OV-V10 -->
  <JanelaFigma
    :aberta="janela === 'bloqueio'"
    :titulo="`Não é possível mover para ${destino ? rotuloEtapa(destino) : ''}`"
    :largura="480"
    :espaco="12"
    @fechar="emit('fechar')"
  >
    <template v-if="destino === 'ASSOCIADO' && o">
      <p class="texto">
        {{ o.nome }} ainda não tem contrato assinado. A conversão em associado acontece
        automaticamente quando todas as assinaturas exigidas são concluídas — não por arraste.
      </p>
      <ul class="checklist">
        <li :class="{ pendente: !o.contrato }">
          <img :src="o.contrato ? check20 : relogio20" alt="" width="20.4" height="20.4" />
          <span>Contrato criado</span>
          <strong>{{ o.contrato ? 'Concluído' : 'Pendente' }}</strong>
        </li>
        <li class="pendente">
          <img :src="relogio20" alt="" width="20.4" height="20.4" />
          <span>
            Assinaturas concluídas ({{ o.contrato?.assinaturas ?? 0 }} de
            {{ o.contrato?.exigidas ?? 2 }})
          </span>
          <strong>Pendente</strong>
        </li>
      </ul>
    </template>
    <p v-else class="texto">{{ motivo }}</p>
    <template #rodape>
      <span class="espaco" />
      <BotaoAcao @click="emit('fechar')">Fechar</BotaoAcao>
      <BotaoAcao
        v-if="destino === 'ASSOCIADO' && o && !o.contrato && o.etapa === 'NEGOCIACAO'"
        variante="primario"
        :icone="contrato19"
        @click="emit('gerarContrato')"
      >
        Gerar contrato
      </BotaoAcao>
    </template>
  </JanelaFigma>
</template>

<style scoped>
.dupla {
  display: flex;
  gap: 14px;
}

.dupla > * {
  flex: 1 0 0;
  min-width: 0;
}

.nota,
.texto {
  margin: 0;
  font-size: 13px;
  line-height: normal;
}

.nota {
  color: var(--cor-texto-2);
  font-size: 12px;
}

.texto {
  font-size: 14px;
}

.checklist {
  margin: 0;
  padding: 0;
  list-style: none;
}

.checklist li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  font-size: 14px;
}

.checklist img {
  display: block;
  flex-shrink: 0;
}

.checklist span {
  flex: 1 0 0;
}

.checklist strong {
  color: var(--cor-destaque);
  font-size: 12px;
  font-weight: 500;
}

.checklist .pendente span,
.checklist .pendente strong {
  color: var(--cor-texto-2);
}

.link {
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-position: from-font;
  cursor: pointer;
}

.evidencia {
  display: flex;
  flex-direction: column;
  gap: 6px;
  line-height: normal;
}

.rotulo {
  font-size: 14px;
  font-weight: 500;
}

.arquivo,
.escolher {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  font-size: 13px;
}

.arquivo span {
  flex: 1 0 0;
}

.arquivo small {
  color: var(--cor-texto-2);
}

.escolher {
  border-style: dashed;
  color: var(--cor-destaque-forte);
  cursor: pointer;
}

.escolher.erro {
  border-color: var(--cor-erro);
}

.escolher:focus-within {
  outline: 2px solid var(--cor-foco);
  outline-offset: 2px;
}

.espaco {
  flex: 1 0 0;
}
</style>
